package com.youtalk.app

import com.youtalk.app.network.EvalHttp
import com.youtalk.app.network.EvalPolicy
import com.youtalk.app.network.EvalRunner
import com.youtalk.app.network.EvalStage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The v1.0.5 failure in one place: a 503 must stop at "Waiting for response", each attempt must
 * stay separate in the diagnostic text, and 404 must not be retried.
 */
class EvalPipelineTest {

    private val busy = """{"error":{"code":503,"status":"UNAVAILABLE","message":"high demand"}}"""

    @Test
    fun a503StopsAtWaitingForResponseAndNeverParses() = runBlocking {
        val runner = EvalRunner(
            post = { _, _ -> EvalHttp(503, busy) },
            sleep = { }
        )
        val result = runner.run("{}", "transcript-only", fallbackModel = null)
        assertTrue(result.failed)
        assertEquals(EvalStage.WAITING, result.stage)
        assertFalse(
            "a 503 must never be reported as parsing",
            result.attempts.any { it.stage == EvalStage.PARSING }
        )
    }

    @Test
    fun a404FailsImmediatelyWithoutRetrying() = runBlocking {
        var calls = 0
        val runner = EvalRunner(
            post = { _, _ -> calls++; EvalHttp(404, """{"error":{"code":404}}""") },
            sleep = { }
        )
        val result = runner.run("{}", "transcript-only", fallbackModel = "gemini-x")
        assertTrue(result.failed)
        assertEquals("404 must not be retried", 1, calls)
        assertEquals(1, result.attempts.size)
        assertEquals(404, result.attempts.first().httpCode)
    }

    @Test
    fun twoDifferentAttemptsStaySeparateInTheDiagnostic() = runBlocking {
        var calls = 0
        val runner = EvalRunner(
            post = { _, _ ->
                calls++
                if (calls == 1) EvalHttp(503, busy)
                else throw java.net.SocketTimeoutException("timeout")
            },
            sleep = { }
        )
        val result = runner.run("{}", "audio+transcript", fallbackModel = null)
        assertTrue(result.failed)
        // one 503 plus two retries that each timed out: three attempts, none merged
        assertEquals(3, result.attempts.size)
        val text = result.diagnosticText("1.0.6", 29, null)
        assertTrue(text.contains("Attempt #1"))
        assertTrue(text.contains("Attempt #2"))
        assertTrue(text.contains("Attempt #3"))
        assertTrue(text.contains("http: 503"))
        assertTrue(text.contains("SocketTimeoutException"))
        assertTrue("the diagnostic must print the literal eval model", text.contains("gemini-3.8-flash"))
        assertTrue("the diagnostic must print the literal live model", text.contains("gemini-4-live"))
    }

    @Test
    fun aSuccessfulCallParsesOnlyAfterA200() = runBlocking {
        val runner = EvalRunner(post = { _, _ -> EvalHttp(200, """{"candidates":[]}""") }, sleep = { })
        val result = runner.run("{}", "transcript-only")
        assertFalse(result.failed)
        assertEquals(EvalStage.PARSING, result.stage)
        assertEquals(200, result.attempts.last().httpCode)
    }

    @Test
    fun theFallbackModelIsTriedOnceAfterThePrimaryStaysBusy() = runBlocking {
        val models = ArrayList<String>()
        val runner = EvalRunner(
            post = { model, _ ->
                models += model
                if (model == "gemini-3.8-flash") EvalHttp(503, busy) else EvalHttp(200, "{}")
            },
            sleep = { }
        )
        val result = runner.run("{}", "transcript-only", fallbackModel = "gemini-fallback")
        assertFalse(result.failed)
        assertEquals("gemini-fallback", result.modelUsed)
        assertEquals(4, models.size)
        assertEquals(3, models.count { it == "gemini-3.8-flash" })
        assertEquals(1, models.count { it == "gemini-fallback" })
    }

    @Test
    fun backoffHonoursRetryAfterThenFallsBackToTwoThenFiveSeconds() {
        assertEquals(7_000L, EvalPolicy.backoffMs(1, 7))
        assertEquals(2_000L, EvalPolicy.backoffMs(1, null))
        assertEquals(5_000L, EvalPolicy.backoffMs(2, null))
        assertTrue(EvalPolicy.isRetryable(503))
        assertTrue(EvalPolicy.isRetryable(429))
        assertFalse(EvalPolicy.isRetryable(400))
        assertFalse(EvalPolicy.isRetryable(401))
        assertFalse(EvalPolicy.isRetryable(404))
    }

    @Test
    fun retryNoticesNameTheStatusAndTheWait() = runBlocking {
        val notices = ArrayList<String>()
        val runner = EvalRunner(
            post = { _, _ -> EvalHttp(503, busy) },
            onRetryNotice = { notices += it },
            sleep = { }
        )
        runner.run("{}", "transcript-only", fallbackModel = null)
        assertTrue(notices.first().contains("HTTP 503"))
        assertTrue(notices.first().contains("retrying in 2s"))
    }
}
