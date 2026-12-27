package com.youtalk.app

import com.youtalk.app.core.audio.Rms
import com.youtalk.app.core.audio.RmsSmoother
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RmsTest {

    @Test
    fun `silence is zero`() {
        val pcm = ByteArray(1280)
        assertEquals(0f, Rms.fromPcm16(pcm), 0.0001f)
    }

    @Test
    fun `full scale square wave approaches one and never exceeds it`() {
        val pcm = ByteArray(1280)
        for (i in 0 until pcm.size step 2) {
            pcm[i] = 0xFF.toByte()
            pcm[i + 1] = 0x7F.toByte()
        }
        val value = Rms.fromPcm16(pcm)
        assertTrue(value > 0.9f)
        assertTrue(value <= 1f)
    }

    @Test
    fun `quiet speech is lifted by the gain curve`() {
        val quiet = Rms.toVisual(0.05f)
        assertTrue("quiet speech should be clearly visible, was $quiet", quiet > 0.30f)
        assertTrue(quiet <= 1f)
    }

    @Test
    fun `noise floor gates background hiss to zero`() {
        assertEquals(0f, Rms.toVisual(0.004f), 0.0001f)
        assertEquals(0f, Rms.toVisual(0f), 0.0001f)
    }

    @Test
    fun `muted capture reports zero level`() {
        val pcm = ByteArray(1280) { 0x40 }
        assertEquals(0f, Rms.visualFromPcm16(pcm, muted = true), 0.0001f)
        assertTrue(Rms.visualFromPcm16(pcm, muted = false) > 0f)
    }

    @Test
    fun `visual curve stays inside zero one`() {
        assertEquals(0f, Rms.toVisual(-1f), 0.0001f)
        assertEquals(1f, Rms.toVisual(4f), 0.0001f)
        assertTrue(Rms.toVisual(0.25f) > 0.25f)
    }

    @Test
    fun `smoother attacks faster than it releases`() {
        val smoother = RmsSmoother(attack = 0.8f, release = 0.1f)
        val afterAttack = smoother.next(1f)
        val afterRelease = smoother.next(0f)
        assertTrue(afterAttack > 0.5f)
        assertTrue(afterRelease < afterAttack)
        assertTrue(afterRelease >= 0f)
    }

    @Test
    fun `smoother clamps out of range input`() {
        val smoother = RmsSmoother(attack = 1f, release = 1f)
        assertEquals(1f, smoother.next(9f), 0.0001f)
        assertEquals(0f, smoother.next(-9f), 0.0001f)
    }

    @Test
    fun `smoother stays inside the unit range while easing`() {
        val smoother = RmsSmoother()
        repeat(20) {
            val value = smoother.next(4f)
            assertTrue(value in 0f..1f)
        }
        assertTrue(smoother.value > 0.9f)
    }
}
