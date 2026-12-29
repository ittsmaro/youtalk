package com.maro.youtalk

import com.maro.youtalk.audio.AudioMath
import com.maro.youtalk.audio.AudioRoutePriority
import com.maro.youtalk.audio.ConnectedRoute
import com.maro.youtalk.data.AudioRouteMode
import com.maro.youtalk.network.EvalOutcome
import com.maro.youtalk.network.EvaluationPipeline
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

class YouTalkUnitTests {

    @Test
    fun http503StopsAtWaitingForResponseNeverParsingJson() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            repeat(3) {
                server.enqueue(MockResponse().setResponseCode(503).setBody("{\"error\":{\"message\":\"high demand\"}}"))
            }
            val pipeline = EvaluationPipeline(
                baseUrl = server.url("/v1beta").toString().trimEnd('/'),
                backoffDelaysMs = listOf(10L, 10L)
            )
            val result = pipeline.executeWithRetry(
                apiKey = "AIzaSyTest1234",
                prompt = "hello",
                primaryModelId = "gemini-3.8-flash",
                fallbackModelId = "",
                includeAudio = false,
                onStageUpdate = {}
            )
            assertTrue(result is EvalOutcome.Failure)
            val failure = (result as EvalOutcome.Failure).failure
            assertEquals(503, failure.httpCode)
            assertTrue("Stage must stop at Waiting for response", failure.stage.startsWith("Waiting for response"))
            assertFalse("Stage must NEVER transition to Parsing JSON on HTTP 503", failure.stage.contains("Parsing JSON"))
            assertEquals(3, failure.attempts.size)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun attempt1AndAttempt2StaySeparateInDiagnosticText() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(503).setBody("busy"))
            server.enqueue(MockResponse().setResponseCode(404).setBody("not found"))
            val pipeline = EvaluationPipeline(
                baseUrl = server.url("/v1beta").toString().trimEnd('/'),
                backoffDelaysMs = listOf(10L, 10L)
            )
            val result = pipeline.executeWithRetry(
                apiKey = "AIzaSyTestKey9876",
                prompt = "hello",
                primaryModelId = "gemini-3.8-flash",
                fallbackModelId = "",
                includeAudio = false,
                onStageUpdate = {}
            )
            val failure = (result as EvalOutcome.Failure).failure
            val report = failure.toDiagnosticReport()
            assertEquals(2, failure.attempts.size)
            assertTrue(report.contains("Attempt #1:"))
            assertTrue(report.contains("http=503"))
            assertTrue(report.contains("Attempt #2:"))
            assertTrue(report.contains("http=404"))
            assertTrue(report.contains("••••9876"))
            assertFalse("Raw key must never leak", report.contains("AIzaSyTestKey9876"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun fallbackModelRunsAfter503While404FailsImmediatelyWithoutRetry() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            // Case A: 404 fails immediately on attempt 1 (no retry, no fallback)
            server.enqueue(MockResponse().setResponseCode(404).setBody("missing"))
            val pipeline = EvaluationPipeline(
                baseUrl = server.url("/v1beta").toString().trimEnd('/'),
                backoffDelaysMs = listOf(10L, 10L)
            )
            val fail404 = pipeline.executeWithRetry(
                apiKey = "AIzaSyKey1",
                prompt = "p",
                primaryModelId = "bad-model",
                fallbackModelId = "fallback-model",
                includeAudio = false,
                onStageUpdate = {}
            ) as EvalOutcome.Failure
            assertEquals(1, fail404.failure.attempts.size)
            assertEquals(404, fail404.failure.httpCode)

            // Case B: 503 retries primary then succeeds on fallback
            server.enqueue(MockResponse().setResponseCode(503).setBody("busy1"))
            server.enqueue(MockResponse().setResponseCode(503).setBody("busy2"))
            server.enqueue(MockResponse().setResponseCode(503).setBody("busy3"))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"ok\\\":true}\"}]}}]}")
            )
            val okFallback = pipeline.executeWithRetry(
                apiKey = "AIzaSyKey2",
                prompt = "p",
                primaryModelId = "primary-busy",
                fallbackModelId = "fallback-ok",
                includeAudio = false,
                onStageUpdate = {}
            ) as EvalOutcome.Success
            assertEquals("fallback-ok", okFallback.modelUsed)
            assertEquals(4, okFallback.attempts)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun jsonSanitizerStripsMarkdownFencesAndExtractsOutermostObject() {
        val raw = "Sure! Here is your JSON:\n```json\n{\"speakingLevel\": \"B1\", \"ideasDepth\": \"B2+\"}\n```\nHope it helps."
        val clean = EvaluationPipeline.sanitizeJson(raw)
        assertEquals("{\"speakingLevel\": \"B1\", \"ideasDepth\": \"B2+\"}", clean)
    }

    @Test
    fun rmsToDbfsMapsSilenceToZeroAndSpeechToMidHigh() {
        val silence = ByteArray(640)
        assertEquals(0f, AudioMath.computePcm16Rms(silence).normalized, 0.001f)

        val buf = ByteBuffer.allocate(640).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 320) {
            val sample = (kotlin.math.sin(i * 0.25) * 9000.0).toInt().toShort()
            buf.putShort(sample)
        }
        val speechReading = AudioMath.computePcm16Rms(buf.array())
        assertTrue("Speech RMS should be in 0.4..1.0, was ${speechReading.normalized}", speechReading.normalized in 0.4f..1.0f)
    }

    @Test
    fun audioRoutingPriorityWiredOverBtOverSpeaker() {
        val wired = AudioRoutePriority.decide(
            hasWiredOrUsb = true,
            hasBluetooth = true,
            routeMode = AudioRouteMode.CALL_SCO
        )
        assertEquals(ConnectedRoute.WIRED_OR_USB, wired.route)
        assertFalse(wired.shouldEnableSpeakerphone)
        assertFalse(wired.shouldStartSco)

        val btSco = AudioRoutePriority.decide(
            hasWiredOrUsb = false,
            hasBluetooth = true,
            routeMode = AudioRouteMode.CALL_SCO,
            scoTimedOutOrFailed = false
        )
        assertEquals(ConnectedRoute.BLUETOOTH, btSco.route)
        assertFalse(btSco.shouldEnableSpeakerphone)
        assertTrue(btSco.shouldStartSco)

        val btFallback = AudioRoutePriority.decide(
            hasWiredOrUsb = false,
            hasBluetooth = true,
            routeMode = AudioRouteMode.CALL_SCO,
            scoTimedOutOrFailed = true
        )
        assertEquals("BT_A2DP", btFallback.label)
        assertFalse(btFallback.shouldEnableSpeakerphone)
        assertFalse(btFallback.shouldStartSco)

        val speaker = AudioRoutePriority.decide(
            hasWiredOrUsb = false,
            hasBluetooth = false,
            routeMode = AudioRouteMode.CALL_SCO
        )
        assertEquals(ConnectedRoute.SPEAKER, speaker.route)
        assertTrue(speaker.shouldEnableSpeakerphone)
    }
}
