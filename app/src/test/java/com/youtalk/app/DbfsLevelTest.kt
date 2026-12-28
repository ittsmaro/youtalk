package com.youtalk.app

import com.youtalk.app.core.audio.Rms
import com.youtalk.app.core.audio.RmsSmoother
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The visualizer must follow real speech: silence reads exactly zero, the dBFS window maps
 * linearly between -52 and -10 dB, and a normal speaking voice lands in the 0.4..1.0 band.
 */
class DbfsLevelTest {

    private fun pcm16(samples: IntArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        samples.forEachIndexed { i, v ->
            out[i * 2] = (v and 0xFF).toByte()
            out[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }

    @Test
    fun digitalSilenceMapsToZero() {
        assertEquals(0f, Rms.dbfsLevelFromPcm16(pcm16(IntArray(480))), 0.0001f)
    }

    @Test
    fun mutedAlwaysReadsZero() {
        val loud = pcm16(IntArray(480) { 20000 })
        assertEquals(0f, Rms.dbfsLevelFromPcm16(loud, muted = true), 0.0001f)
    }

    @Test
    fun floorAndCeilingMapToTheEndsOfTheRange() {
        assertEquals(0f, Rms.fromDbfs(-60f), 0.0001f)
        assertEquals(0f, Rms.fromDbfs(-52f), 0.0001f)
        assertEquals(1f, Rms.fromDbfs(-10f), 0.0001f)
        assertEquals(1f, Rms.fromDbfs(0f), 0.0001f)
    }

    @Test
    fun theWindowIsLinearInDb() {
        val mid = Rms.fromDbfs((-52f + -10f) / 2f)
        assertTrue("midpoint should be half scale, was $mid", abs(mid - 0.5f) < 0.01f)
    }

    @Test
    fun speechLandsInTheVisibleBand() {
        // ~ -26 dBFS square wave: a normal speaking level for this pipeline
        val speech = pcm16(IntArray(480) { i -> if (i % 2 == 0) 1650 else -1650 })
        val level = Rms.dbfsLevelFromPcm16(speech)
        assertTrue("speech should move the bars, got $level", level > 0.4f)
        assertTrue("speech must not pin at full scale, got $level", level <= 1f)
    }

    @Test
    fun quietRoomNoiseStaysNearZero() {
        val hiss = pcm16(IntArray(480) { i -> if (i % 2 == 0) 40 else -40 })
        val level = Rms.dbfsLevelFromPcm16(hiss)
        assertTrue("room noise must not animate the bars, got $level", level < 0.05f)
    }

    @Test
    fun smootherAttacksFasterThanItReleases() {
        val s = RmsSmoother()
        val afterStep = s.next(1f)
        assertTrue("attack should jump quickly, got $afterStep", afterStep > 0.5f)
        val released = s.next(0f)
        assertTrue("release should be gentle, got $released", released > 0.5f)
    }
}
