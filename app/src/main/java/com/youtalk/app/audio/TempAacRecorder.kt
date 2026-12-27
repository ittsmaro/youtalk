package com.youtalk.app.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.youtalk.app.core.config.GeminiConfig
import java.io.File

/**
 * Compressed temporary mic recording: mono AAC (28 kbps, 16 kHz) muxed into an M4A inside
 * cacheDir. Keeps a 10 minute session near 2 MB instead of ~19 MB of raw PCM, and is deleted
 * by the caller as soon as the Debrief call finishes.
 */
class TempAacRecorder(private val cacheDir: File) {

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var outputFile: File? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var presentationUs = 0L
    private val lock = Any()
    private var paused = false
    private var failed = false
    private val bufferInfo = MediaCodec.BufferInfo()

    var bytesWritten: Long = 0L
        private set

    var framesQueued: Int = 0
        private set

    fun start(): Boolean = synchronized(lock) {
        if (codec != null) return true
        failed = false
        bytesWritten = 0L
        presentationUs = 0L
        trackIndex = -1
        muxerStarted = false
        return try {
            val format = MediaFormat.createAudioFormat(
                GeminiConfig.RECORDING_MIME,
                GeminiConfig.INPUT_SAMPLE_RATE,
                1
            ).apply {
                setInteger(
                    MediaFormat.KEY_AAC_PROFILE,
                    MediaCodecInfo.CodecProfileLevel.AACObjectLC
                )
                setInteger(MediaFormat.KEY_BIT_RATE, GeminiConfig.RECORDING_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, GeminiConfig.INPUT_CHUNK_BYTES * 8)
            }
            val mediaCodec = MediaCodec.createEncoderByType(GeminiConfig.RECORDING_MIME)
            mediaCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            mediaCodec.start()
            val file = File.createTempFile("youtalk_", ".m4a", cacheDir)
            val mediaMuxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            codec = mediaCodec
            muxer = mediaMuxer
            outputFile = file
            true
        } catch (t: Throwable) {
            cleanup()
            false
        }
    }

    fun pause() {
        paused = true
    }

    fun resume() {
        paused = false
    }

    fun feed(pcm: ByteArray) {
        if (paused || failed) return
        val mediaCodec = codec ?: return
        if (bytesWritten >= GeminiConfig.RECORDING_MAX_BYTES) return
        synchronized(lock) {
            try {
                val inputIndex = mediaCodec.dequeueInputBuffer(10_000L)
                if (inputIndex >= 0) {
                    val inputBuffer = mediaCodec.getInputBuffer(inputIndex) ?: return
                    inputBuffer.clear()
                    val size = minOf(inputBuffer.remaining(), pcm.size)
                    inputBuffer.put(pcm, 0, size)
                    mediaCodec.queueInputBuffer(inputIndex, 0, size, presentationUs, 0)
                    presentationUs += (size / 2) * 1_000_000L / GeminiConfig.INPUT_SAMPLE_RATE
                    bytesWritten += size
                    framesQueued += 1
                }
                drain(mediaCodec, endOfStream = false)
            } catch (t: Throwable) {
                failed = true
            }
        }
    }

    private fun drain(mediaCodec: MediaCodec, endOfStream: Boolean) {
        val mux = muxer ?: return
        var guard = 0
        while (guard < 64) {
            guard += 1
            val index = mediaCodec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = mux.addTrack(mediaCodec.outputFormat)
                        mux.start()
                        muxerStarted = true
                    }
                }
                index >= 0 -> {
                    val outputBuffer = mediaCodec.getOutputBuffer(index)
                    if (outputBuffer != null && bufferInfo.size > 0 && muxerStarted) {
                        outputBuffer.position(bufferInfo.offset)
                        outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            runCatching { mux.writeSampleData(trackIndex, outputBuffer, bufferInfo) }
                        }
                    }
                    mediaCodec.releaseOutputBuffer(index, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
                else -> return
            }
        }
    }

    /**
     * Finalises the file and returns it, or null when nothing usable was recorded.
     * Never throws and never blocks on a stuck codec: an unusable recording simply yields null so
     * the caller falls back to transcripts.
     */
    fun finish(): File? {
        val mediaCodec = codec
        val file = outputFile
        if (mediaCodec == null || framesQueued == 0) {
            cleanup()
            file?.delete()
            return null
        }
        try {
            synchronized(lock) {
                runCatching {
                    val index = mediaCodec.dequeueInputBuffer(20_000L)
                    if (index >= 0) {
                        mediaCodec.queueInputBuffer(
                            index, 0, 0, presentationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                    }
                    drain(mediaCodec, endOfStream = true)
                }.onFailure { failed = true }
            }
        } catch (t: Throwable) {
            failed = true
        }
        cleanup()
        return if (!failed && file != null && file.exists() && file.length() > 2_048L) file else {
            file?.delete()
            null
        }
    }

    fun abort() {
        val file = outputFile
        cleanup()
        file?.delete()
    }

    private fun cleanup() {
        // MediaCodec.stop() can block on Android 10 when EOS was never drained; it runs on a
        // worker thread inside a 3 s timeout at the call site and never throws here.
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        if (muxerStarted) runCatching { muxer?.stop() }
        runCatching { muxer?.release() }
        muxer = null
        muxerStarted = false
        trackIndex = -1
    }
}
