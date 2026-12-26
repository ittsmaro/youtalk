package com.youtalk.app

import com.youtalk.app.network.GeminiKeyValidator
import com.youtalk.app.network.HttpResponse
import com.youtalk.app.network.HttpTransport
import com.youtalk.app.network.KeyValidationResult
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyValidatorTest {

    private class FakeTransport(
        private val response: HttpResponse? = null,
        private val error: Exception? = null
    ) : HttpTransport {
        var lastUrl: String? = null
        override fun get(url: String): HttpResponse {
            lastUrl = url
            error?.let { throw it }
            return response ?: HttpResponse(200, "{}")
        }
    }

    private val goodKey = "AIzaSyD-1234567890abcdefghijklmnopqrs"

    @Test
    fun `200 maps to valid`() {
        val validator = GeminiKeyValidator(FakeTransport(HttpResponse(200, "{\"models\":[]}")))
        assertEquals(KeyValidationResult.Valid, validator.validateBlocking(goodKey))
    }

    @Test
    fun `400 401 and 403 map to invalid`() {
        listOf(400, 401, 403).forEach { code ->
            val validator = GeminiKeyValidator(FakeTransport(HttpResponse(code, "")))
            assertEquals(KeyValidationResult.Invalid, validator.validateBlocking(goodKey))
        }
    }

    @Test
    fun `429 maps to rate limited`() {
        val validator = GeminiKeyValidator(FakeTransport(HttpResponse(429, "")))
        assertEquals(KeyValidationResult.RateLimited, validator.validateBlocking(goodKey))
    }

    @Test
    fun `io failure maps to offline`() {
        val validator = GeminiKeyValidator(FakeTransport(error = IOException("no network")))
        assertEquals(KeyValidationResult.Offline, validator.validateBlocking(goodKey))
    }

    @Test
    fun `blank and short keys are rejected without a request`() {
        val transport = FakeTransport(HttpResponse(200, "{}"))
        val validator = GeminiKeyValidator(transport)
        assertEquals(KeyValidationResult.EmptyKey, validator.validateBlocking("   "))
        assertEquals(KeyValidationResult.Invalid, validator.validateBlocking("short"))
        assertEquals(null, transport.lastUrl)
    }

    @Test
    fun `request goes to the models endpoint with the key`() {
        val transport = FakeTransport(HttpResponse(200, "{}"))
        GeminiKeyValidator(transport).validateBlocking(goodKey)
        val url = transport.lastUrl.orEmpty()
        assertTrue(url.contains("/v1beta/models"))
        assertTrue(url.contains("key=$goodKey"))
    }
}
