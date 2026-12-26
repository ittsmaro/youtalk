package com.youtalk.app

import com.youtalk.app.core.drill.DrillRound
import com.youtalk.app.core.drill.DrillTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrillTimerTest {

    @Test
    fun `starts at four minutes`() {
        val timer = DrillTimer()
        timer.start()
        assertEquals(DrillRound.FOUR, timer.state.round)
        assertEquals(240_000L, timer.state.remainingMs)
        assertTrue(timer.state.running)
    }

    @Test
    fun `moves 4 to 3 to 2 then done`() {
        val timer = DrillTimer(listOf(1_000L, 1_000L, 1_000L))
        timer.start()
        timer.tick(1_000L)
        assertEquals(DrillRound.THREE, timer.state.round)
        assertTrue(timer.roundChanged)
        timer.tick(1_000L)
        assertEquals(DrillRound.TWO, timer.state.round)
        timer.tick(1_000L)
        assertEquals(DrillRound.DONE, timer.state.round)
        assertTrue(timer.isFinished)
        assertFalse(timer.state.running)
    }

    @Test
    fun `pause freezes the clock and resume continues it`() {
        val timer = DrillTimer(listOf(10_000L, 10_000L, 10_000L))
        timer.start()
        timer.tick(2_000L)
        val afterTick = timer.state.remainingMs
        timer.pause()
        timer.tick(5_000L)
        assertEquals(afterTick, timer.state.remainingMs)
        timer.resume()
        timer.tick(1_000L)
        assertEquals(afterTick - 1_000L, timer.state.remainingMs)
    }

    @Test
    fun `large tick crosses multiple rounds`() {
        val timer = DrillTimer(listOf(1_000L, 1_000L, 1_000L))
        timer.start()
        timer.tick(2_500L)
        assertEquals(DrillRound.TWO, timer.state.round)
        assertEquals(500L, timer.state.remainingMs)
    }

    @Test
    fun `formats countdown with tabular friendly padding`() {
        assertEquals("4:00", DrillTimer.format(240_000L))
        assertEquals("0:07", DrillTimer.format(6_200L))
        assertEquals("0:00", DrillTimer.format(-50L))
    }
}
