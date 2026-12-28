package com.youtalk.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import com.youtalk.app.core.audio.Rms
import com.youtalk.app.core.audio.RmsSmoother
import com.youtalk.app.core.config.GeminiConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 16 kHz mono PCM16 capture with echo cancellation and noise suppression when the device
 * supports them. Frames are handed to [onChunk] (40 ms each) unless the mic is muted.
 */
class AudioCaptureEngine(
    private val onChunk: (ByteArray) -> Unit
) {

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val running = AtomicBoolean(false)
    private val smoother = RmsSmoother()
    private var record: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var agc: AutomaticGainControl? = null
    private var ns: NoiseSuppressor? = null
    private var thread: Thread? = null

    @Volatile
    var muted: Boolean = false

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running.get()) return true
        val minBuffer = AudioRecord.getMinBufferSize(
            GeminiConfig.INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return false
        val bufferSize = maxOf(minBuffer * 2, GeminiConfig.INPUT_CHUNK_BYTES * 4)
        val audioRecord = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                GeminiConfig.INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (t: Throwable) {
            return false
        }
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            return false
        }
        record = audioRecord
        attachEffects(audioRecord.audioSessionId)
        running.set(true)
        audioRecord.startRecording()
        thread = Thread({ loop(audioRecord) }, "youtalk-capture").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        return true
    }

    private fun attachEffects(sessionId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                }
            }
            runCatching {
                if (AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(sessionId)?.apply { enabled = false }
                    android.util.Log.i("YouTalkAudio", "AGC available; kept disabled for stable gain")
                }
            }
            runCatching {
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }
            }
        }
    }

    private fun loop(audioRecord: AudioRecord) {
        val buffer = ByteArray(GeminiConfig.INPUT_CHUNK_BYTES)
        while (running.get()) {
            val read = try {
                audioRecord.read(buffer, 0, buffer.size)
            } catch (t: Throwable) {
                break
            }
            if (read <= 0) continue
            val frame = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)
            val visual = Rms.dbfsLevelFromPcm16(frame, muted = muted)
            _level.value = smoother.next(visual)
            if (!muted) onChunk(frame)
        }
    }

    fun stop() {
        running.set(false)
        thread?.join(300)
        thread = null
        record?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        record = null
        agc?.let { runCatching { it.release() } }
        aec?.let { runCatching { it.release() } }
        ns?.let { runCatching { it.release() } }
        aec = null
        ns = null
        smoother.reset()
        _level.value = 0f
    }
}
