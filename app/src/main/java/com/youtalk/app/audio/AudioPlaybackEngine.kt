package com.youtalk.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.youtalk.app.core.audio.Rms
import com.youtalk.app.core.audio.RmsSmoother
import com.youtalk.app.core.config.GeminiConfig
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 24 kHz mono PCM16 streaming playback.
 *
 * v1.0.2: a lean buffer and a 4-chunk queue (≈ 80 ms of look-ahead) keep playback close to the
 * microphone timeline, which is what the hardware echo canceller needs; the old oversized
 * buffer let audio drift hundreds of ms behind the mic and came back as echo. Barge-in / mute /
 * end now flush the track immediately.
 */
class AudioPlaybackEngine {

    private companion object {
        const val LIMIT_CEILING = 26_000
    }

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    /** Bounded queue: ~2 s of 24 kHz PCM16, drained by the playback thread only. */
    private val queue = LinkedBlockingQueue<ByteArray>(64)
    private val primed = AtomicBoolean(false)
    private var primedBytes = 0

    /** 400 ms of 24 kHz mono PCM16 (~19 KB): the jitter buffer that stops the cutting out. */
    private val prebufferBytes = 24_000 / 1000 * 400 * 2

    /** Software output gain, 1.0x..2.5x, default 1.25x. */
    private val gain = java.util.concurrent.atomic.AtomicReference(1.25f)

    fun setGain(value: Float) {
        gain.set(value.coerceIn(1.0f, 2.5f))
    }

    fun currentGain(): Float = gain.get()

    /** Diagnostics: how much audio is waiting, and how often the track starved. */
    fun bufferedMs(): Int = (queue.size * 40).coerceAtLeast(0)

    fun underruns(): Int = runCatching { track?.underrunCount ?: 0 }.getOrDefault(0)

    /** Gentle software ceiling so the model voice stays level instead of pumping. */
    private fun limit(pcm: ByteArray): ByteArray {
        var peak = 0
        var i = 0
        while (i + 1 < pcm.size) {
            val v = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
            val a = if (v == Short.MIN_VALUE.toInt()) 32767 else kotlin.math.abs(v)
            if (a > peak) peak = a
            i += 2
        }
        if (peak <= LIMIT_CEILING) return pcm
        val gain = LIMIT_CEILING.toFloat() / peak
        val out = ByteArray(pcm.size)
        i = 0
        while (i + 1 < pcm.size) {
            val v = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
            val scaled = (v * gain).toInt().coerceIn(-32768, 32767).toShort()
            out[i] = (scaled.toInt() and 0xFF).toByte()
            out[i + 1] = ((scaled.toInt() shr 8) and 0xFF).toByte()
            i += 2
        }
        return out
    }
    /** Applies the user's output gain with a hard clamp, then the limiter shapes the peaks. */
    private fun applyGain(pcm: ByteArray): ByteArray {
        val g = gain.get()
        if (g == 1.0f) return pcm
        val out = ByteArray(pcm.size)
        var i = 0
        while (i + 1 < pcm.size) {
            val v = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
            val scaled = (v * g).toInt().coerceIn(-32768, 32767).toShort()
            out[i] = (scaled.toInt() and 0xFF).toByte()
            out[i + 1] = ((scaled.toInt() shr 8) and 0xFF).toByte()
            i += 2
        }
        return out
    }

    private val running = AtomicBoolean(false)
    private val smoother = RmsSmoother()
    private var track: AudioTrack? = null
    private var thread: Thread? = null

    fun start(): Boolean {
        if (running.get()) return true
        val minBuffer = AudioTrack.getMinBufferSize(
            GeminiConfig.OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return false
        // ~1 s ring buffer: large enough that a scheduling hiccup never starves the track.
        val bufferSize = maxOf(minBuffer * 4, 48_000)
        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(GeminiConfig.OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (t: Throwable) {
            return false
        }
        if (audioTrack.state != AudioTrack.STATE_INITIALIZED) {
            audioTrack.release()
            return false
        }
        track = audioTrack
        running.set(true)
        primed.set(false)
        primedBytes = 0
        // play() happens once ~120 ms is buffered, so the first word is never clipped
        thread = Thread({ loop(audioTrack) }, "youtalk-playback").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        return true
    }

    private fun loop(audioTrack: AudioTrack) {
        val pending = ArrayList<ByteArray>()
        while (running.get()) {
            val chunk = try {
                queue.take()
            } catch (ie: InterruptedException) {
                break
            }
            if (chunk.isEmpty()) continue
            if (!primed.get()) {
                // Hold the priming chunks instead of dropping them: the first word must survive.
                pending.add(chunk)
                primedBytes += chunk.size
                if (primedBytes < prebufferBytes) continue
                primed.set(true)
                runCatching { audioTrack.play() }
                for (held in pending) {
                    val shaped = limit(applyGain(held))
                    runCatching { audioTrack.write(shaped, 0, shaped.size, AudioTrack.WRITE_BLOCKING) }
                }
                _level.value = smoother.next(Rms.dbfsLevelFromPcm16(pending.last()))
                pending.clear()
                continue
            }
            val shaped = limit(applyGain(chunk))
            runCatching { audioTrack.write(shaped, 0, shaped.size, AudioTrack.WRITE_BLOCKING) }
            // the level comes from the samples actually handed to the track, so the bars
            // move in step with what the speaker is playing
            _level.value = smoother.next(Rms.dbfsLevelFromPcm16(shaped))
        }
    }

    fun enqueue(pcm: ByteArray) {
        if (pcm.isEmpty()) return
        if (queue.remainingCapacity() == 0) queue.poll()
        queue.offer(pcm)
    }

    /** Barge-in / mute / end: drop queued audio and flush what is already in the track. */
    fun interrupt() {
        queue.clear()
        primed.set(false)
        primedBytes = 0
        track?.let { audioTrack ->
            runCatching { audioTrack.pause() }
            runCatching { audioTrack.flush() }
            runCatching { audioTrack.play() }
        }
        smoother.reset()
        _level.value = 0f
    }

    fun clearQueue() = interrupt()

    fun stop() {
        running.set(false)
        queue.clear()
        thread?.interrupt()
        thread?.join(300)
        thread = null
        track?.let { audioTrack ->
            runCatching { audioTrack.pause() }
            runCatching { audioTrack.flush() }
            runCatching { audioTrack.stop() }
            runCatching { audioTrack.release() }
        }
        track = null
        smoother.reset()
        _level.value = 0f
    }
}
