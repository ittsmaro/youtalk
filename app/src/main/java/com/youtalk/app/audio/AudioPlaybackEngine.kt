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

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val queue = LinkedBlockingQueue<ByteArray>(4)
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
        // Lean buffer: 2x the minimum keeps underruns away without multi-second latency.
        val bufferSize = minBuffer * 2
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
        audioTrack.play()
        thread = Thread({ loop(audioTrack) }, "youtalk-playback").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        return true
    }

    private fun loop(audioTrack: AudioTrack) {
        while (running.get()) {
            val chunk = try {
                queue.take()
            } catch (ie: InterruptedException) {
                break
            }
            if (chunk.isEmpty()) continue
            runCatching { audioTrack.write(chunk, 0, chunk.size) }
            _level.value = smoother.next(Rms.visualFromPcm16(chunk))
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
