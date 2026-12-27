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

/** POST transport indirection so the debrief client can be exercised without a network. */
interface PostTransport {
    fun post(url: String, jsonBody: String): HttpResponse
}

class OkHttpPostTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) : PostTransport {
    override fun post(url: String, jsonBody: String): HttpResponse {
        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            return HttpResponse(response.code, response.body?.string().orEmpty())
        }
    }
}

/**
 * One structured `generateContent` call per Placement / Debrief. Sends the compressed M4A
 * recording when it fits, otherwise falls back to the collected transcripts.
 */
class GeminiDebriefClient(
    private val transport: PostTransport = OkHttpPostTransport(),
    private val maxInlineAudioBytes: Int = 6 * 1024 * 1024
) {

    suspend fun placement(
        apiKey: String,
        profile: Prompts.Profile,
        audioFile: File?,
        transcript: String
    ): PlacementResult? = withContext(Dispatchers.IO) {
        val userText = buildString {
            appendLine("Placement conversation transcript (model speech included for context):")
            appendLine(transcript.ifBlank { "(no transcript available)" })
            appendLine("Assess the learner from the attached audio of their own speech.")
        }
        var raw = call(apiKey, Prompts.PLACEMENT_SYSTEM, userText, audioFile)
        if (raw == null && audioFile != null) {
            // Retry once without the audio part: some projects reject inline audio.
            raw = call(apiKey, Prompts.PLACEMENT_SYSTEM, userText, null)
        }
        raw?.let { StructuredParser.parsePlacement(it) }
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
        var raw = call(apiKey, Prompts.debriefSystem(profile), userText, audioFile)
        if (raw == null && audioFile != null) {
            // Audio part rejected or unreadable: retry once from the transcript alone.
            raw = call(apiKey, Prompts.debriefSystem(profile), userText, null)
        }
        raw?.let { StructuredParser.parseDebrief(it) }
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

    private fun call(
        apiKey: String,
        systemPrompt: String,
        userText: String,
        audioFile: File?
    ): String? {
        val body = buildRequestBody(systemPrompt, userText, audioFile) ?: return null
        val url = "${GeminiConfig.REST_BASE}/models/${GeminiConfig.EVAL_MODEL_ID}:generateContent?key=$apiKey"
        return try {
            val response = transport.post(url, body)
            lastHttpCode = response.code
            lastHttpBody = Redactor.redact(response.body.take(600), apiKey).orEmpty()
            if (response.code !in 200..299) {
                lastError = "HTTP ${response.code}"
                return null
            }
            lastError = ""
            StructuredParser.textFromGenerateContent(response.body)
        } catch (io: IOException) {
            lastHttpCode = 0
            lastError = "${io.javaClass.simpleName}: ${io.message}"
            null
        } catch (t: Throwable) {
            lastHttpCode = 0
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            null
        }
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
