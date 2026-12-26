package com.youtalk.app

import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.network.ClientMessage
import com.youtalk.app.network.ClosePolicy
import com.youtalk.app.network.LiveDiagnostics
import com.youtalk.app.network.LiveProtocolJson
import com.youtalk.app.network.LiveStage
import com.youtalk.app.network.Redactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolAndDiagnosticsTest {

    private val apiKey = "AIzaSyD-1234567890abcdefghijklmnopqrs"

    private fun setupJson(thinking: String? = null, handle: String? = null): String {
        val message = LiveProtocolJson.setupMessage(
            modelResource = GeminiConfig.modelResource(GeminiConfig.LIVE_MODEL_ID),
            systemPrompt = "You are a warm conversation partner.",
            voice = "Kore",
            languageCode = "en-US",
            thinkingLevel = thinking,
            resumptionHandle = handle,
            enableTranscriptions = true
        )
        return LiveProtocolJson.json.encodeToString(ClientMessage.serializer(), message)
    }

    @Test
    fun `setup payload carries exactly the documented wire fields`() {
        val json = setupJson()
        assertTrue(json.startsWith("{\"setup\""))
        assertTrue(json.contains("\"model\":\"models/gemini-4-live\""))
        assertTrue(json.contains("\"responseModalities\":[\"AUDIO\"]"))
        assertTrue(json.contains("\"prebuiltVoiceConfig\":{\"voiceName\":\"Kore\"}"))
        assertTrue(json.contains("\"languageCode\":\"en-US\""))
        assertTrue(json.contains("\"systemInstruction\""))
        assertTrue(json.contains("\"contextWindowCompression\""))
        assertTrue(json.contains("\"slidingWindow\""))
        assertTrue(json.contains("\"sessionResumption\""))
        assertTrue(json.contains("\"inputAudioTranscription\""))
        assertTrue(json.contains("\"outputAudioTranscription\""))
        assertFalse(json.contains("realtimeInput"))
    }

    @Test
    fun `thinking level is omitted when null and present when set`() {
        assertFalse(setupJson(thinking = null).contains("thinkingConfig"))
        val medium = setupJson(thinking = "MEDIUM")
        assertTrue(medium.contains("\"thinkingConfig\""))
        assertTrue(medium.contains("\"thinkingLevel\":\"MEDIUM\""))
    }

    @Test
    fun `resumption handle is only sent when known`() {
        assertFalse(setupJson(handle = null).contains("handle"))
        assertTrue(setupJson(handle = "abc123").contains("\"handle\":\"abc123\""))
    }

    @Test
    fun `non retryable close codes stop the loop`() {
        assertFalse(ClosePolicy.isRetryableClose(1003))
        assertFalse(ClosePolicy.isRetryableClose(1007))
        assertFalse(ClosePolicy.isRetryableClose(1008))
        assertTrue(ClosePolicy.isRetryableClose(1000))
        assertTrue(ClosePolicy.isRetryableClose(1011))
    }

    @Test
    fun `handshake http errors are not retried`() {
        listOf(400, 401, 403, 404).forEach { code ->
            assertFalse("HTTP $code should not retry", ClosePolicy.isRetryableHttp(code))
        }
        assertTrue(ClosePolicy.isRetryableHttp(429))
        assertTrue(ClosePolicy.isRetryableHttp(500))
    }

    @Test
    fun `api key never leaks into diagnostics`() {
        val diagnostics = LiveDiagnostics(
            stage = LiveStage.WAITING_SETUP_COMPLETE,
            summary = "GET https://generativelanguage.googleapis.com/ws?key=$apiKey failed",
            exception = "ProtocolException: bad key $apiKey",
            closeReason = "API key not valid for $apiKey",
            closeCode = 1007
        )
        val rendered = Redactor.redact(diagnostics.render(), apiKey).orEmpty()
        assertFalse(rendered.contains(apiKey))
        assertTrue(rendered.contains("••••"))
        assertTrue(rendered.contains("Waiting for setupComplete"))
        assertTrue(rendered.contains("1007"))
    }

    @Test
    fun `redaction also masks key query parameters and bare keys`() {
        val text = Redactor.redact("url ?key=abcd1234efgh and AIzaSyD-9999999999999999", null)
        assertFalse(text.orEmpty().contains("abcd1234efgh"))
        assertFalse(text.orEmpty().contains("AIzaSyD-9999999999999999"))
    }

    @Test
    fun `connect timeout is twelve seconds`() {
        assertEquals(12, GeminiConfig.CONNECT_TIMEOUT_SECONDS)
    }

    @Test
    fun `diagnostics headline prefers the websocket close reason`() {
        val diagnostics = LiveDiagnostics(
            stage = LiveStage.WAITING_SETUP_COMPLETE,
            closeCode = 1007,
            closeReason = "Invalid JSON payload received"
        )
        assertTrue(diagnostics.headline().contains("1007"))
        assertTrue(diagnostics.headline().contains("Invalid JSON payload"))
    }
}
