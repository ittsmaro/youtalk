package com.youtalk.app.network

import com.youtalk.app.core.config.GeminiConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class HttpResponse(val code: Int, val body: String, val retryAfterSec: Int? = null)

/** Indirection so key validation can be unit-tested without a network. */
interface HttpTransport {
    fun get(url: String): HttpResponse
}

class OkHttpTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) : HttpTransport {
    override fun get(url: String): HttpResponse {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            return HttpResponse(response.code, response.body?.string().orEmpty())
        }
    }
}

sealed interface KeyValidationResult {
    data object Valid : KeyValidationResult
    data object Invalid : KeyValidationResult
    data object RateLimited : KeyValidationResult
    data object EmptyKey : KeyValidationResult
    data object Offline : KeyValidationResult
    data class Failed(val message: String) : KeyValidationResult
}

/**
 * Lightweight REST ping used by API Setup and Settings: lists models, never opens a Live socket.
 */
class GeminiKeyValidator(
    private val transport: HttpTransport = OkHttpTransport()
) {

    fun looksLikeApiKey(key: String): Boolean {
        val trimmed = key.trim()
        return trimmed.length >= 20 && !trimmed.contains(' ') && !trimmed.contains('\n')
    }

    suspend fun validate(key: String): KeyValidationResult = withContext(Dispatchers.IO) {
        validateBlocking(key)
    }

    fun validateBlocking(key: String): KeyValidationResult {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return KeyValidationResult.EmptyKey
        if (!looksLikeApiKey(trimmed)) return KeyValidationResult.Invalid
        val url = GeminiConfig.REST_BASE + GeminiConfig.MODELS_PATH + "?pageSize=1&key=" + trimmed
        return try {
            val response = transport.get(url)
            mapStatus(response.code, response.body)
        } catch (io: IOException) {
            KeyValidationResult.Offline
        } catch (t: Throwable) {
            KeyValidationResult.Failed(t.message ?: "Unexpected error")
        }
    }

    fun mapStatus(code: Int, body: String = ""): KeyValidationResult = when (code) {
        in 200..299 -> KeyValidationResult.Valid
        400, 401, 403 -> KeyValidationResult.Invalid
        429 -> KeyValidationResult.RateLimited
        else -> KeyValidationResult.Failed("HTTP $code" + if (body.isBlank()) "" else ": ${body.take(160)}")
    }
}
