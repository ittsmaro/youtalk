package com.youtalk.app.core.audio

/**
 * Microphone/playback level maths. Pure functions so they can be unit-tested.
 */
object Rms {

    /** Root-mean-square of 16-bit little-endian PCM, normalised to 0f..1f. */
    fun fromPcm16(pcm: ByteArray, length: Int = pcm.size): Float {
        if (length < 2) return 0f
        var sum = 0.0
        var i = 0
        val end = length - 1
        while (i < end) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val normalised = sample / 32768.0
            sum += normalised * normalised
            i += 2
        }
        val count = (length / 2).coerceAtLeast(1)
        return Math.sqrt(sum / count).toFloat().coerceIn(0f, 1f)
    }

    /** dBFS-style curve that makes quiet speech visible without clipping loud speech. */
    fun toVisual(rms: Float): Float {
        val clamped = rms.coerceIn(0f, 1f)
        return Math.pow(clamped.toDouble(), 0.55).toFloat().coerceIn(0f, 1f)
    }
}

/**
 * One-pole smoothing so the orb reacts quickly on attack and settles gently on release.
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
