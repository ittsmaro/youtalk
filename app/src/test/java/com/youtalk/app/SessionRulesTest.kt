package com.youtalk.app

import com.youtalk.app.core.session.SessionRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRulesTest {

    @Test
    fun `a very short silent session is skipped`() {
        assertTrue(SessionRules.isTooShort(2, ""))
        assertTrue(SessionRules.isTooShort(0, "   "))
    }

    @Test
    fun `short but spoken sessions are still debriefed`() {
        assertFalse(SessionRules.isTooShort(4, "Learner: hello there"))
        assertFalse(SessionRules.isTooShort(120, ""))
    }

    @Test
    fun `timeouts are bounded`() {
        assertEquals(45_000L, SessionRules.EVAL_TIMEOUT_MS)
        assertEquals(3_000L, SessionRules.RECORDER_TIMEOUT_MS)
    }
}

class ShortSessionGuardTest {
    @Test
    fun `under five seconds is too short`() {
        assertTrue(SessionRules.isTooShortToDebrief(0, 0, false))
        assertTrue(SessionRules.isTooShortToDebrief(4, 120, true))
    }

    @Test
    fun `nothing captured at all is too short`() {
        assertTrue(SessionRules.isTooShortToDebrief(30, 0, false))
    }

    @Test
    fun `a real session is debriefed`() {
        assertFalse(SessionRules.isTooShortToDebrief(6, 0, true))
        assertFalse(SessionRules.isTooShortToDebrief(12, 40, false))
    }
}
