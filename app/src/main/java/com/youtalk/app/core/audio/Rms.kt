package com.youtalk.app.core.audio

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Microphone/playback level maths.
 *
 * v1.0.2: raw speech RMS sits around 0.01–0.12, which looked frozen on screen. The visual
 * pipeline now applies a noise-floor gate plus a perceptual gain curve (documented in
 * youtalk_prototype_v2.html) so quiet speech moves the orb and loud speech never clips.
 */
object Rms {

    const val NOISE_FLOOR = 0.008f
    const val SPEECH_GAIN = 6.5f
    const val CURVE = 0.72f

    /** Root-mean-square of 16-bit little-endian PCM, normalised to 0f..1f. */
    fun fromPcm16(pcm: ByteArray, length: Int = pcm.size): Float {
        if (length < 2) return 0f
        var sum = 0.0
        var i = 0
        val end = length - 1
        while (i < end) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val normalised = sample / 32768.0
            sum += normalised * normalised
            i += 2
        }
        val count = (length / 2).coerceAtLeast(1)
        return sqrt(sum / count).toFloat().coerceIn(0f, 1f)
    }

    /** Noise gate + perceptual boost, clamped to 0f..1f. */
    fun toVisual(raw: Float): Float {
        val gated = (raw.coerceIn(0f, 1f) - NOISE_FLOOR).coerceAtLeast(0f)
        return (gated * SPEECH_GAIN).pow(CURVE).coerceIn(0f, 1f)
    }

    /**
     * dBFS mapping used by v1.0.6: -52 dB reads as silence, -10 dB as a full bar.
     * Silence maps to exactly 0 so the thread rests at its minimum height.
     */
    const val DB_FLOOR = -52f
    const val DB_CEIL = -10f

    fun toDbfs(raw: Float): Float {
        val rms = raw.coerceIn(0f, 1f)
        return 20f * kotlin.math.log10(rms.coerceAtLeast(1e-5f))
    }

    fun fromDbfs(db: Float): Float {
        if (db <= DB_FLOOR) return 0f
        if (db >= DB_CEIL) return 1f
        return (db - DB_FLOOR) / (DB_CEIL - DB_FLOOR)
    }

    /** Raw PCM16 straight to a 0f..1f bar level through the dBFS curve. */
    fun dbfsLevelFromPcm16(pcm: ByteArray, length: Int = pcm.size, muted: Boolean = false): Float =
        if (muted) 0f else fromDbfs(toDbfs(fromPcm16(pcm, length)))

    /** Convenience for engines: raw PCM straight to a visual level. */
    fun visualFromPcm16(pcm: ByteArray, length: Int = pcm.size, muted: Boolean = false): Float =
        if (muted) 0f else toVisual(fromPcm16(pcm, length))
}

/**
 * Asymmetric smoothing: fast attack so words snap, gentle decay so rings settle.
 */
class RmsSmoother(
    private val attack: Float = 0.65f,
    private val release: Float = 0.18f
) {
    var value: Float = 0f
        private set

    fun next(sample: Float): Float {
        val target = sample.coerceIn(0f, 1f)
        val coeff = if (target > value) attack else release
        value = (value + (target - value) * coeff).coerceIn(0f, 1f)
        return value
    }

    fun reset() {
        value = 0f
    }
}
