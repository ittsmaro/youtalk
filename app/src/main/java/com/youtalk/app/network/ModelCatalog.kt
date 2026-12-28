package com.youtalk.app.network

import com.youtalk.app.core.config.GeminiConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType

/**
 * The model list and the one-shot model test, straight from Google.
 *
 * Nothing here guesses a model name: the list comes from the key's own project, and the test
 * prints the literal HTTP code, the latency and the raw answer.
 */
class ModelCatalog(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {

    data class TestResult(
        val model: String,
        val httpCode: Int,
        val latencyMs: Long,
        val snippet: String
    ) {
        fun render(): String = "HTTP $httpCode · ${latencyMs}ms · $snippet"
    }

    suspend fun listGenerateContent(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${GeminiConfig.REST_BASE}${GeminiConfig.MODELS_PATH}?key=$apiKey&pageSize=200")
            .get()
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code !in 200..299) return@use emptyList()
                val root = Json.parseToJsonElement(body).jsonObject
                val models = root["models"]?.jsonArray ?: return@use emptyList()
                models.mapNotNull { element ->
                    val obj = element.jsonObject
                    val methods = obj["supportedGenerationMethods"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
                    if (!methods.contains("generateContent")) return@mapNotNull null
                    obj["name"]?.jsonPrimitive?.content?.removePrefix("models/")
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun test(apiKey: String, model: String): TestResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val payload = """{"contents":[{"parts":[{"text":"Reply with the single word ok."}]}]}"""
        val request = Request.Builder()
            .url("${GeminiConfig.REST_BASE}/models/$model:generateContent?key=$apiKey")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                TestResult(
                    model = model,
                    httpCode = response.code,
                    latencyMs = System.currentTimeMillis() - started,
                    snippet = Redactor.redact(response.body?.string().orEmpty().take(240), apiKey).orEmpty()
                )
            }
        }.getOrElse { error ->
            TestResult(
                model = model,
                httpCode = 0,
                latencyMs = System.currentTimeMillis() - started,
                snippet = "${error.javaClass.simpleName}: ${error.message.orEmpty()}"
            )
        }
    }
}
