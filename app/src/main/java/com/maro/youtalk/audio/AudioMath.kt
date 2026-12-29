package com.maro.youtalk.audio

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class RmsReading(
    val normalized: Float,
    val dbFs: Double
)

object AudioMath {
    const val MIN_DB = -52.0
    const val MAX_DB = -10.0
    const val ATTACK_ALPHA = 0.65f
    const val RELEASE_ALPHA = 0.18f

    fun computePcm16Rms(pcmBytes: ByteArray, length: Int = pcmBytes.size): RmsReading {
        val sampleCount = length / 2
        if (sampleCount <= 0) return RmsReading(0f, -100.0)
        var sumSq = 0.0
        var i = 0
        while (i + 1 < length) {
            val lo = pcmBytes[i].toInt() and 0xFF
            val hi = pcmBytes[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val s = sample.toDouble()
            sumSq += s * s
            i += 2
        }
        val rms = sqrt(sumSq / sampleCount) / 32768.0
        val db = 20.0 * log10(max(rms, 1e-5))
        val norm = dbToNormalized(db)
        return RmsReading(normalized = norm, dbFs = db)
    }

    fun dbToNormalized(dbFs: Double): Float {
        if (dbFs.isNaN() || dbFs <= MIN_DB) return 0f
        if (dbFs >= MAX_DB) return 1f
        return ((dbFs - MIN_DB) / (MAX_DB - MIN_DB)).toFloat().coerceIn(0f, 1f)
    }

    fun smoothLevel(previous: Float, target: Float): Float {
        val alpha = if (target > previous) ATTACK_ALPHA else RELEASE_ALPHA
        return (previous + (target - previous) * alpha).coerceIn(0f, 1f)
    }

    fun applyGainClamped(pcmBytes: ByteArray, gain: Float): ByteArray {
        if (gain == 1.0f) return pcmBytes
        val out = ByteArray(pcmBytes.size)
        var i = 0
        while (i + 1 < pcmBytes.size) {
            val lo = pcmBytes[i].toInt() and 0xFF
            val hi = pcmBytes[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toInt()
            val scaled = (sample * gain).toInt().coerceIn(-32768, 32767)
            out[i] = (scaled and 0xFF).toByte()
            out[i + 1] = ((scaled shr 8) and 0xFF).toByte()
            i += 2
        }
        return out
    }
}
