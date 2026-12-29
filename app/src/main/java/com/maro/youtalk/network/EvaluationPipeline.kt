package com.maro.youtalk.network

import com.maro.youtalk.data.DebriefResult
import com.maro.youtalk.data.EvalAttemptLog
import com.maro.youtalk.data.EvalFailure
import com.maro.youtalk.data.KeyMoment
import com.maro.youtalk.data.ModelConfig
import com.maro.youtalk.data.PlacementProfile
import com.maro.youtalk.data.VocabUpgrade
import com.maro.youtalk.data.redactApiKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface EvalOutcome<out T> {
    data class Success<T>(val value: T, val modelUsed: String, val httpCode: Int, val elapsedMs: Long, val attempts: Int) : EvalOutcome<T>
    data class Failure(val failure: EvalFailure) : EvalOutcome<Nothing>
}

data class AvailableModelInfo(val id: String, val displayName: String)

data class ModelTestResult(
    val modelId: String,
    val httpCode: Int?,
    val elapsedMs: Long,
    val rawText: String,
    val isSuccess: Boolean
)

class EvaluationPipeline(
    private val baseUrl: String = ModelConfig.REST_BASE_URL,
    private val backoffDelaysMs: List<Long> = listOf(2000L, 5000L),
    private val appVersion: String = "1.0.0",
    private val androidSdk: Int = 0
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun evaluateDebrief(
        apiKey: String,
        transcript: String,
        modeLabel: String,
        durationSec: Int,
        primaryModelId: String,
        fallbackModelId: String,
        includeAudio: Boolean,
        audioBase64: String? = null,
        onStageUpdate: (String) -> Unit
    ): EvalOutcome<DebriefResult> {
        val prompt = buildDebriefPrompt(transcript, modeLabel)
        val outcome = executeWithRetry(
            apiKey = apiKey,
            prompt = prompt,
            primaryModelId = primaryModelId,
            fallbackModelId = fallbackModelId,
            includeAudio = includeAudio,
            audioBase64 = audioBase64,
            onStageUpdate = onStageUpdate
        )
        return when (outcome) {
            is EvalOutcome.Failure -> outcome
            is EvalOutcome.Success -> {
                val parsed = parseDebriefJson(outcome.value, modeLabel, durationSec)
                if (parsed != null) {
                    EvalOutcome.Success(parsed, outcome.modelUsed, outcome.httpCode, outcome.elapsedMs, outcome.attempts)
                } else {
                    EvalOutcome.Failure(
                        EvalFailure(
                            stage = "Parsing JSON",
                            httpCode = outcome.httpCode,
                            readableError = "Invalid JSON response",
                            modelId = outcome.modelUsed,
                            redactedKey = redactApiKey(apiKey),
                            attempts = listOf(
                                EvalAttemptLog(
                                    attemptNumber = outcome.attempts,
                                    modelId = outcome.modelUsed,
                                    mode = if (includeAudio) "audio+transcript" else "transcript-only",
                                    payloadBytes = prompt.toByteArray().size,
                                    httpCode = outcome.httpCode,
                                    retryAfterSec = null,
                                    bodySnippet = outcome.value.take(240),
                                    exceptionType = "JsonParseError",
                                    exceptionMsg = "Response did not match Debrief schema",
                                    elapsedMs = outcome.elapsedMs
                                )
                            ),
                            primaryEvalModelId = primaryModelId,
                            fallbackEvalModelId = fallbackModelId,
                            appVersion = appVersion,
                            androidSdk = androidSdk
                        )
                    )
                }
            }
        }
    }

    suspend fun evaluatePlacement(
        apiKey: String,
        transcript: String,
        primaryModelId: String,
        fallbackModelId: String,
        onStageUpdate: (String) -> Unit
    ): EvalOutcome<PlacementProfile> {
        val prompt = buildPlacementPrompt(transcript)
        val outcome = executeWithRetry(
            apiKey = apiKey,
            prompt = prompt,
            primaryModelId = primaryModelId,
            fallbackModelId = fallbackModelId,
            includeAudio = false,
            audioBase64 = null,
            onStageUpdate = onStageUpdate
        )
        return when (outcome) {
            is EvalOutcome.Failure -> outcome
            is EvalOutcome.Success -> {
                val parsed = parsePlacementJson(outcome.value)
                if (parsed != null) {
                    EvalOutcome.Success(parsed, outcome.modelUsed, outcome.httpCode, outcome.elapsedMs, outcome.attempts)
                } else {
                    EvalOutcome.Failure(
                        EvalFailure(
                            stage = "Parsing JSON",
                            httpCode = outcome.httpCode,
                            readableError = "Invalid JSON response",
                            modelId = outcome.modelUsed,
                            redactedKey = redactApiKey(apiKey),
                            attempts = emptyList(),
                            primaryEvalModelId = primaryModelId,
                            fallbackEvalModelId = fallbackModelId,
                            appVersion = appVersion,
                            androidSdk = androidSdk
                        )
                    )
                }
            }
        }
    }

    suspend fun executeWithRetry(
        apiKey: String,
        prompt: String,
        primaryModelId: String,
        fallbackModelId: String,
        includeAudio: Boolean,
        audioBase64: String? = null,
        onStageUpdate: (String) -> Unit
    ): EvalOutcome<String> = withContext(Dispatchers.IO) {
        val mode = if (includeAudio && !audioBase64.isNullOrBlank()) "audio+transcript" else "transcript-only"
        val timeoutSec = if (mode == "audio+transcript") {
            ModelConfig.TIMEOUT_AUDIO_TRANSCRIPT_SEC
        } else {
            ModelConfig.TIMEOUT_TRANSCRIPT_ONLY_SEC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .writeTimeout(timeoutSec, TimeUnit.SECONDS)
            .callTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()

        val attempts = mutableListOf<EvalAttemptLog>()
        var lastStage = "Preparing payload"
        var lastHttpCode: Int? = null
        var lastReadableError = "Unknown error"
        var lastModel = primaryModelId

        val modelsQueue = buildList {
            // 1 primary + up to backoffDelaysMs.size retries
            repeat(1 + backoffDelaysMs.size) { add(primaryModelId to true) }
            if (fallbackModelId.isNotBlank() && fallbackModelId != primaryModelId) {
                add(fallbackModelId to false)
            }
        }

        val totalPrimaryAttempts = 1 + backoffDelaysMs.size
        var idx = 0
        while (idx < modelsQueue.size) {
            val (modelId, isPrimary) = modelsQueue[idx]
            lastModel = modelId
            val attemptNum = attempts.size + 1

            lastStage = "Preparing payload"
            onStageUpdate(lastStage)

            val requestBodyJson = buildGenerateContentJson(prompt, if (mode == "audio+transcript") audioBase64 else null)
            val bodyBytes = requestBodyJson.toByteArray(Charsets.UTF_8)
            val url = "$baseUrl/models/$modelId:generateContent?key=${apiKey.trim()}"
            val request = Request.Builder()
                .url(url)
                .post(bodyBytes.toRequestBody(jsonMediaType))
                .build()

            lastStage = "Sending request"
            onStageUpdate(lastStage)

            val startedMs = System.currentTimeMillis()
            try {
                lastStage = "Waiting for response"
                onStageUpdate(lastStage)

                val response = client.newCall(request).await()
                val elapsedMs = System.currentTimeMillis() - startedMs
                val code = response.code
                val retryAfterSec = response.header("Retry-After")?.toIntOrNull()
                lastHttpCode = code

                val rawBody = response.use { res ->
                    res.body?.string().orEmpty()
                }

                // STRICT STAGE ORDERING: Stop at Waiting for response (HTTP code) on non-2xx.
                // NEVER transition to Parsing JSON on HTTP error.
                if (code !in 200..299) {
                    lastStage = "Waiting for response (HTTP $code)"
                    lastReadableError = mapHttpError(code, modelId)
                    attempts += EvalAttemptLog(
                        attemptNumber = attemptNum,
                        modelId = modelId,
                        mode = mode,
                        payloadBytes = bodyBytes.size,
                        httpCode = code,
                        retryAfterSec = retryAfterSec,
                        bodySnippet = rawBody.take(260),
                        exceptionType = null,
                        exceptionMsg = null,
                        elapsedMs = elapsedMs
                    )

                    val retryable = code == 503 || code == 429
                    if (!retryable) {
                        // Do NOT retry 400, 401, 403, 404
                        return@withContext EvalOutcome.Failure(
                            EvalFailure(
                                stage = lastStage,
                                httpCode = code,
                                readableError = lastReadableError,
                                modelId = modelId,
                                redactedKey = redactApiKey(apiKey),
                                attempts = attempts.toList(),
                                primaryEvalModelId = primaryModelId,
                                fallbackEvalModelId = fallbackModelId,
                                appVersion = appVersion,
                                androidSdk = androidSdk
                            )
                        )
                    }

                    // Retry primary with exponential backoff if remaining
                    if (isPrimary && idx < backoffDelaysMs.size) {
                        val waitMs = retryAfterSec?.let { it * 1000L } ?: backoffDelaysMs[idx]
                        val waitSec = (waitMs / 1000L).coerceAtLeast(1L)
                        onStageUpdate("Server busy (HTTP $code) — retrying in ${waitSec}s (${idx + 2}/$totalPrimaryAttempts)")
                        delay(waitMs)
                        idx++
                        continue
                    }

                    // Primary retries exhausted -> jump to fallback if present
                    val fallbackIndex = modelsQueue.indexOfFirst { !it.second }
                    if (isPrimary && fallbackIndex > idx) {
                        onStageUpdate("Trying fallback model ($fallbackModelId)...")
                        idx = fallbackIndex
                        continue
                    }
                    break
                }

                lastStage = "Reading body"
                onStageUpdate(lastStage)
                val extractedText = extractCandidateText(rawBody)
                if (extractedText.isBlank()) {
                    lastStage = "Parsing JSON"
                    lastReadableError = "Empty model response"
                    attempts += EvalAttemptLog(
                        attemptNumber = attemptNum,
                        modelId = modelId,
                        mode = mode,
                        payloadBytes = bodyBytes.size,
                        httpCode = code,
                        retryAfterSec = null,
                        bodySnippet = rawBody.take(260),
                        exceptionType = "EmptyResponse",
                        exceptionMsg = "No candidate text returned",
                        elapsedMs = elapsedMs
                    )
                    break
                }

                attempts += EvalAttemptLog(
                    attemptNumber = attemptNum,
                    modelId = modelId,
                    mode = mode,
                    payloadBytes = bodyBytes.size,
                    httpCode = code,
                    retryAfterSec = null,
                    bodySnippet = "",
                    exceptionType = null,
                    exceptionMsg = null,
                    elapsedMs = elapsedMs
                )
                return@withContext EvalOutcome.Success(
                    value = sanitizeJson(extractedText),
                    modelUsed = modelId,
                    httpCode = code,
                    elapsedMs = elapsedMs,
                    attempts = attempts.size
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val elapsedMs = System.currentTimeMillis() - startedMs
                val readable = when (e) {
                    is SocketTimeoutException -> "Network timeout"
                    is IOException -> "Network connection error"
                    else -> e.message ?: "Request failed"
                }
                lastStage = "Waiting for response"
                lastHttpCode = null
                lastReadableError = readable
                attempts += EvalAttemptLog(
                    attemptNumber = attemptNum,
                    modelId = modelId,
                    mode = mode,
                    payloadBytes = bodyBytes.size,
                    httpCode = null,
                    retryAfterSec = null,
                    bodySnippet = "",
                    exceptionType = e.javaClass.simpleName,
                    exceptionMsg = readable,
                    elapsedMs = elapsedMs
                )
                if (isPrimary && idx < backoffDelaysMs.size) {
                    val waitMs = backoffDelaysMs[idx]
                    val waitSec = (waitMs / 1000L).coerceAtLeast(1L)
                    onStageUpdate("$readable — retrying in ${waitSec}s (${idx + 2}/$totalPrimaryAttempts)")
                    delay(waitMs)
                    idx++
                    continue
                }
                val fallbackIndex = modelsQueue.indexOfFirst { !it.second }
                if (isPrimary && fallbackIndex > idx) {
                    onStageUpdate("Trying fallback model ($fallbackModelId)...")
                    idx = fallbackIndex
                    continue
                }
                break
            }
        }

        EvalOutcome.Failure(
            EvalFailure(
                stage = lastStage,
                httpCode = lastHttpCode,
                readableError = lastReadableError,
                modelId = lastModel,
                redactedKey = redactApiKey(apiKey),
                attempts = attempts.toList(),
                primaryEvalModelId = primaryModelId,
                fallbackEvalModelId = fallbackModelId,
                appVersion = appVersion,
                androidSdk = androidSdk
            )
        )
    }

    suspend fun fetchAvailableModels(apiKey: String): Result<List<AvailableModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val client = OkHttpClient.Builder()
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url("$baseUrl/models?key=${apiKey.trim()}")
                .get()
                .build()
            client.newCall(req).await().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code}: ${mapHttpError(res.code, "models")}")
                }
                val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                val list = mutableListOf<AvailableModelInfo>()
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                    val supportsGenerate = (0 until methods.length()).any {
                        methods.optString(it) == "generateContent"
                    }
                    if (supportsGenerate) {
                        val rawName = m.optString("name").removePrefix("models/")
                        val display = m.optString("displayName", rawName)
                        if (rawName.isNotBlank()) list += AvailableModelInfo(rawName, display)
                    }
                }
                list
            }
        }
    }

    suspend fun testModel(apiKey: String, modelId: String): ModelTestResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        try {
            val client = OkHttpClient.Builder()
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
            val payload = buildGenerateContentJson("Return JSON: {\"ok\": true}")
            val req = Request.Builder()
                .url("$baseUrl/models/${modelId.trim()}:generateContent?key=${apiKey.trim()}")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).await().use { res ->
                val elapsed = System.currentTimeMillis() - started
                val body = res.body?.string().orEmpty()
                val text = if (res.isSuccessful) extractCandidateText(body).ifBlank { body } else body
                ModelTestResult(modelId, res.code, elapsed, text.take(260), res.isSuccessful)
            }
        } catch (e: Exception) {
            ModelTestResult(
                modelId = modelId,
                httpCode = null,
                elapsedMs = System.currentTimeMillis() - started,
                rawText = e.message ?: "Request failed",
                isSuccess = false
            )
        }
    }

    private fun buildGenerateContentJson(prompt: String, audioBase64: String? = null): String {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (!audioBase64.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "audio/wav")
                            .put("data", audioBase64)
                    )
                )
            }
        }
        return JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("maxOutputTokens", 2048)
            )
        }.toString()
    }

    private fun extractCandidateText(rawBody: String): String = runCatching {
        val obj = JSONObject(rawBody)
        val candidates = obj.optJSONArray("candidates") ?: return@runCatching ""
        if (candidates.length() == 0) return@runCatching ""
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return@runCatching ""
        buildString {
            for (i in 0 until parts.length()) {
                append(parts.getJSONObject(i).optString("text", ""))
            }
        }
    }.getOrDefault("")

    private fun mapHttpError(code: Int, modelId: String): String = when (code) {
        400 -> "HTTP 400 Bad request for $modelId"
        401 -> "HTTP 401 Invalid API key"
        403 -> "HTTP 403 Permission denied"
        404 -> "HTTP 404 Model not found ($modelId)"
        429 -> "HTTP 429 Rate limited"
        503 -> "HTTP 503 Server busy"
        else -> "HTTP $code Request failed"
    }

    private fun buildDebriefPrompt(transcript: String, modeLabel: String): String = """
        You are YouTalk, an English speaking coach grounded in Swain's Output Hypothesis.
        Analyze this $modeLabel speaking session transcript.
        Zero scores, zero XP, zero filler praise, zero extra summary paragraph.
        Return strictly JSON matching:
        {
          "keyMoments": [
            { "originalPhrase": "...", "naturalPhrasing": "...", "reason": "1 short line" }
          ],
          "vocabUpgrades": [
            { "basicPhrase": "...", "upgradedPhrase": "..." }
          ],
          "nextSessionPrompt": "One engaging follow-up prompt"
        }
        Provide 3-5 keyMoments and 2-4 vocabUpgrades (+1 level).
        Transcript:
        $transcript
    """.trimIndent()

    private fun buildPlacementPrompt(transcript: String): String = """
        You are YouTalk running a 3-stage Quick Check placement interview.
        Assess active speaking level (CEFR A1-C1) separately from ideas & vocabulary depth.
        Return strictly JSON:
        {
          "speakingLevel": "B1",
          "ideasDepth": "B2+",
          "primaryFocus": "Short actionable speaking focus",
          "rationale": "Brief neutral note"
        }
        Transcript:
        $transcript
    """.trimIndent()

    companion object {
        /**
         * Strips markdown code fences and extracts the outermost JSON object { ... }.
         */
        fun sanitizeJson(raw: String): String {
            var cleaned = raw.trim()
            cleaned = cleaned.replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            cleaned = cleaned.replace(Regex("\\s*```$"), "")
            val first = cleaned.indexOf('{')
            val last = cleaned.lastIndexOf('}')
            if (first in 0..last) {
                return cleaned.substring(first, last + 1).trim()
            }
            return cleaned.trim()
        }

        fun parseDebriefJson(sanitized: String, modeLabel: String, durationSec: Int): DebriefResult? = runCatching {
            val obj = JSONObject(sanitizeJson(sanitized))
            val mArr = obj.optJSONArray("keyMoments") ?: return@runCatching null
            val moments = (0 until mArr.length()).map { i ->
                val o = mArr.getJSONObject(i)
                KeyMoment(
                    originalPhrase = o.optString("originalPhrase"),
                    naturalPhrasing = o.optString("naturalPhrasing"),
                    reason = o.optString("reason")
                )
            }
            val vArr = obj.optJSONArray("vocabUpgrades") ?: JSONArray()
            val vocabs = (0 until vArr.length()).map { i ->
                val o = vArr.getJSONObject(i)
                VocabUpgrade(
                    basicPhrase = o.optString("basicPhrase"),
                    upgradedPhrase = o.optString("upgradedPhrase")
                )
            }
            val nextPrompt = obj.optString("nextSessionPrompt", "").ifBlank {
                "If AI removed the need to learn languages, what subtle human value would we lose?"
            }
            val firstVocab = vocabs.firstOrNull()
            DebriefResult(
                keyMoments = moments,
                vocabUpgrades = vocabs,
                nextSessionPrompt = nextPrompt,
                modeLabel = modeLabel,
                durationSec = durationSec,
                warmUpOld = firstVocab?.basicPhrase?.let { "“$it”" } ?: "“stop thinking”",
                warmUpNew = firstVocab?.upgradedPhrase?.let { "“$it”" } ?: "“take a step back”"
            )
        }.getOrNull()

        fun parsePlacementJson(sanitized: String): PlacementProfile? = runCatching {
            val obj = JSONObject(sanitizeJson(sanitized))
            PlacementProfile(
                speakingLevel = obj.optString("speakingLevel", "B1"),
                ideasDepth = obj.optString("ideasDepth", "B2+"),
                primaryFocus = obj.optString("primaryFocus", "Connect longer thoughts with fewer pauses"),
                rationale = obj.optString("rationale", "")
            )
        }.getOrNull()
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response)
        }
    })
}
