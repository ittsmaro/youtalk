package com.youtalk.app

import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.core.session.SessionOpeners
import com.youtalk.app.core.session.SessionRules
import com.youtalk.app.network.LiveStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionOpenersTest {

    private val modes = listOf("FREE_TALK", "DRILL", "DEEP_TOPIC", "PLACEMENT")

    @Test
    fun `every mode has a non blank opening trigger`() {
        modes.forEach { mode ->
            val opener = SessionOpeners.forMode(mode, "A trip that did not go to plan", "B2")
            assertTrue("$mode opener was blank", opener.isNotBlank())
            assertTrue(
                "$mode opener should tell the model to speak first",
                opener.contains("Session started") || opener.contains("Round 1")
            )
        }
    }

    @Test
    fun `each mode carries its own instruction`() {
        assertTrue(SessionOpeners.forMode("FREE_TALK", "Cooking", "B2").contains("open, inviting question"))
        assertTrue(SessionOpeners.forMode("DRILL", "Cooking", "B2").contains("Round 1 (4 minutes)"))
        assertTrue(SessionOpeners.forMode("DEEP_TOPIC", "Cooking", "C1").contains("ideasDepth='C1'"))
        assertEquals(SessionOpeners.PLACEMENT, SessionOpeners.forMode("PLACEMENT", "", "B2"))
    }

    @Test
    fun `an empty topic is resolved to a curated one`() {
        val resolved = SessionOpeners.resolveTopic("FREE_TALK", "   ")
        assertTrue(resolved.isNotBlank())
        assertTrue(Prompts.CURATED_TOPICS["FREE_TALK"].orEmpty().contains(resolved))
    }

    @Test
    fun `a provided topic is kept verbatim`() {
        assertEquals("My own topic", SessionOpeners.resolveTopic("DRILL", "  My own topic  "))
    }

    @Test
    fun `opening turn is only allowed once the session is live`() {
        assertFalse(SessionRules.shouldSendOpening(LiveStage.WS_HANDSHAKE, false))
        assertFalse(SessionRules.shouldSendOpening(LiveStage.SENDING_SETUP, false))
        assertFalse(SessionRules.shouldSendOpening(LiveStage.WAITING_SETUP_COMPLETE, false))
        assertFalse(SessionRules.shouldSendOpening(LiveStage.LIVE, true))
        assertTrue(SessionRules.shouldSendOpening(LiveStage.LIVE, false))
    }

    @Test
    fun `debrief budget is forty five seconds with a thirty second transcript retry`() {
        assertEquals(45_000L, SessionRules.EVAL_TIMEOUT_MS)
        assertEquals(30_000L, SessionRules.TRANSCRIPT_TIMEOUT_MS)
    }
}
