package com.youtalk.app.network

import android.util.Base64
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.data.model.DebriefReport
import com.youtalk.app.data.model.PlacementResult
import com.youtalk.app.data.model.StructuredParser
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Suspend HTTP indirection. Cancelling the coroutine (e.g. `withTimeout`) cancels the OkHttp
 * call through [kotlinx.coroutines.suspendCancellableCoroutine], so a stalled socket can never
 * outlive the 20 s budget.
 */
interface HttpEngine {
    suspend fun post(url: String, jsonBody: String): HttpResponse
}

class OkHttpEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : HttpEngine {
    override suspend fun post(url: String, jsonBody: String): HttpResponse =
        kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            val request = Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    response.use { r ->
                        if (continuation.isActive) {
                            continuation.resume(
                                HttpResponse(
                                    r.code,
                                    r.body?.string().orEmpty(),
                                    r.header("Retry-After")?.trim()?.toIntOrNull()
                                )
                            )
                        }
                    }
                }
            })
        }
}

/**
 * One structured `generateContent` call per Placement / Debrief. Sends the compressed M4A
 * recording when it fits, otherwise falls back to the collected transcripts.
 */
class GeminiDebriefClient(
    private val engine: HttpEngine = OkHttpEngine(),
    /** Above this size the base64 audio part is skipped and the transcript is used instead. */
    private val maxInlineAudioBytes: Int = 1_500_000
) {

    /** Last evaluation, attempt by attempt, for the error card and the diagnostics overlay. */
    @Volatile
    var lastEval: EvalResult? = null
        private set

    @Volatile
    var retryNotice: String = ""
        private set

    /** Settings-driven: transcript only by default, audio included only when the user asks. */
    @Volatile
    var includeAudio: Boolean = false

    /** Optional fallback model, set from Settings. */
    @Volatile
    var fallbackModel: String? = null

    /** Primary model override from Settings; null keeps the literal in GeminiConfig. */
    @Volatile
    var primaryModelOverride: String? = null

    private suspend fun evaluate(
        apiKey: String,
        systemPrompt: String,
        userText: String,
        audioFile: File?,
        mode: String
    ): String? {
        val useAudio = includeAudio && audioFile != null
        val body = buildRequestBody(systemPrompt, userText, if (useAudio) audioFile else null)
        val modeLabel = if (useAudio) "audio+transcript" else "transcript-only"
        val runner = EvalRunner(
            post = { model, payload ->
                val url = "${GeminiConfig.REST_BASE}/models/$model:generateContent?key=$apiKey"
                val response = engine.post(url, payload)
                EvalHttp(response.code, response.body, response.retryAfterSec)
            },
            onStage = { lastStage = it.label },
            onRetryNotice = { retryNotice = it }
        )
        val result = runner.run(
            payload = body ?: "",
            mode = modeLabel,
            primaryModel = primaryModelOverride?.trim()?.takeIf { it.isNotBlank() }
                ?: GeminiConfig.EVAL_MODEL_ID,
            fallbackModel = fallbackModel
        )
        lastEval = result
        lastHttpCode = result.attempts.lastOrNull()?.httpCode ?: 0
        lastHttpBody = result.attempts.lastOrNull()?.bodySnippet.orEmpty()
        lastError = if (result.failed) result.status else ""
        return result.body
    }

    suspend fun placement(
        apiKey: String,
        profile: Prompts.Profile,
        audioFile: File?,
        transcript: String
    ): PlacementResult? = withContext(Dispatchers.IO) {
        val userText = buildString {
            appendLine("Placement conversation transcript (model speech included for context):")
            appendLine(transcript.ifBlank { "(no transcript available)" })
            if (includeAudio && audioFile != null) {
                appendLine("Assess the learner from the attached audio of their own speech.")
            }
        }
        evaluate(apiKey, Prompts.PLACEMENT_SYSTEM, userText, audioFile, "placement")
            ?.let { StructuredParser.parsePlacement(it) }
    }

    suspend fun debrief(
        apiKey: String,
        profile: Prompts.Profile,
        mode: String,
        topic: String,
        durationSeconds: Int,
        audioFile: File?,
        transcript: String
    ): DebriefReport? = withContext(Dispatchers.IO) {
        val userText = Prompts.debriefUser(mode, topic, durationSeconds, transcript)
        evaluate(apiKey, Prompts.debriefSystem(profile), userText, audioFile, "debrief")
            ?.let { StructuredParser.parseDebrief(it) }
    }

    /** Last HTTP status/body seen, for the in-app diagnostic card. */
    @Volatile
    var lastHttpCode: Int = 0
        private set

    @Volatile
    var lastHttpBody: String = ""
        private set

    @Volatile
    var lastError: String = ""
        private set

    /** Last stage the call reached, so the error card never blames the wrong step. */
    @Volatile
    var lastStage: String = ""
        private set

    private suspend fun call(
        apiKey: String,
        systemPrompt: String,
        userText: String,
        audioFile: File?
    ): String? {
        lastStage = "Sending request"
        val body = buildRequestBody(systemPrompt, userText, audioFile) ?: return null
        val url = "${GeminiConfig.REST_BASE}/models/${GeminiConfig.EVAL_MODEL_ID}:generateContent?key=$apiKey"
        return try {
            lastStage = "Waiting for response"
            val response = engine.post(url, body)
            lastStage = "Reading body"
            lastHttpCode = response.code
            lastHttpBody = Redactor.redact(response.body.take(600), apiKey).orEmpty()
            if (response.code !in 200..299) {
                lastError = httpMessage(response.code)
                return null
            }
            lastError = ""
            lastStage = "Parsing JSON"
            StructuredParser.textFromGenerateContent(response.body)
        } catch (io: IOException) {
            lastHttpCode = 0
            lastError = cleanMessage(io)
            null
        } catch (t: Throwable) {
            lastHttpCode = 0
            lastError = cleanMessage(t)
            null
        }
    }

    /** User-facing wording: no obfuscated class prefixes, no raw stack noise. */
    private fun cleanMessage(t: Throwable): String = when (t) {
        is java.net.SocketTimeoutException -> "Network timeout"
        is java.net.UnknownHostException -> "No connection"
        is java.net.ConnectException -> "Connection refused"
        is javax.net.ssl.SSLException -> "Secure connection failed"
        is java.io.IOException -> "Network error: ${t.message ?: "unknown"}"
        else -> t.message?.takeIf { it.isNotBlank() } ?: "Unexpected error"
    }

    private fun httpMessage(code: Int): String = when (code) {
        400 -> "HTTP 400 Bad request"
        401, 403 -> "HTTP $code API key rejected"
        404 -> "HTTP 404 Model not found"
        413 -> "HTTP 413 Payload too large"
        429 -> "HTTP 429 Rate limited"
        in 500..599 -> "HTTP $code Server error"
        else -> "HTTP $code"
    }

    fun buildRequestBody(systemPrompt: String, userText: String, audioFile: File?): String? {
        val inlineAudio = audioFile?.let { file ->
            if (!file.exists() || file.length() <= 0L || file.length() > maxInlineAudioBytes) {
                null
            } else {
                runCatching {
                    Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                }.getOrNull()
            }
        }
        val root: JsonObject = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", systemPrompt) })
                }
            }
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", userText) })
                            if (inlineAudio != null) {
                                add(
                                    buildJsonObject {
                                        putJsonObject("inlineData") {
                                            put("mimeType", GeminiConfig.RECORDING_FILE_MIME)
                                            put("data", inlineAudio)
                                        }
                                    }
                                )
                            }
                        }
                    }
                )
            }
            putJsonObject("generationConfig") {
                put("temperature", JsonPrimitive(0.4))
                put("responseMimeType", JsonPrimitive("application/json"))
            }
        }
        return root.toString()
    }
}
