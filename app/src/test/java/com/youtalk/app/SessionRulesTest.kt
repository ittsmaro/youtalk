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
        assertEquals(20_000L, SessionRules.EVAL_TIMEOUT_MS)
        assertEquals(3_000L, SessionRules.RECORDER_TIMEOUT_MS)
    }
}
