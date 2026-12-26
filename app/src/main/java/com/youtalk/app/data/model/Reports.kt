package com.youtalk.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class PlacementResult(
    val speakingLevel: String = "B1",
    val ideasDepth: String = "B2",
    val primaryFocus: String = ""
)

@Serializable
data class Correction(
    val youSaid: String = "",
    val moreNatural: String = "",
    val why: String = ""
)

@Serializable
data class VocabUpgrade(
    val simpleWord: String = "",
    val upgrade: String = "",
    val example: String = ""
)

@Serializable
data class DebriefReport(
    val snapshot: String = "",
    val corrections: List<Correction> = emptyList(),
    val vocabUpgrades: List<VocabUpgrade> = emptyList(),
    val nextPrompt: String = ""
) {
    companion object {
        fun fallback(): DebriefReport = DebriefReport(
            snapshot = "This session could not be analysed, so nothing was scored or rewritten.",
            corrections = emptyList(),
            vocabUpgrades = emptyList(),
            nextPrompt = "Want to try the same topic again for a few minutes?"
        )
    }
}

/**
 * Tolerant parser for the structured JSON returned by the evaluation model.
 * Handles markdown fences, leading prose, truncated payloads and missing keys.
 */
object StructuredParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun parsePlacement(raw: String): PlacementResult? {
        val cleaned = extractJsonObject(raw) ?: return null
        return runCatching { json.decodeFromString(PlacementResult.serializer(), cleaned) }
            .getOrNull()
            ?.takeIf { it.speakingLevel.isNotBlank() && it.ideasDepth.isNotBlank() }
    }

    fun parseDebrief(raw: String): DebriefReport? {
        val cleaned = extractJsonObject(raw) ?: return null
        val report = runCatching { json.decodeFromString(DebriefReport.serializer(), cleaned) }.getOrNull()
            ?: return null
        return report.takeIf { it.snapshot.isNotBlank() }
    }

    /** Pulls the outermost JSON object out of a model reply, tolerating fences and prose. */
    fun extractJsonObject(raw: String): String? {
        if (raw.isBlank()) return null
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        var end = -1
        var i = start
        while (i < raw.length) {
            val c = raw[i]
            when {
                escaped -> escaped = false
                c == '\\' && inString -> escaped = true
                c == '"' -> inString = !inString
                !inString && c == '{' -> depth += 1
                !inString && c == '}' -> {
                    depth -= 1
                    if (depth == 0) {
                        end = i
                        break
                    }
                }
            }
            i += 1
        }
        if (end < 0) return null
        return raw.substring(start, end + 1)
    }

    /** Reads the plain-text answer out of a generateContent REST response. */
    fun textFromGenerateContent(body: String): String? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val candidates = root["candidates"]?.jsonArray ?: return null
        val first = candidates.firstOrNull()?.jsonObject ?: return null
        val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray ?: return null
        val builder = StringBuilder()
        for (part in parts) {
            val text = (part as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
            if (!text.isNullOrBlank()) builder.append(text)
        }
        return builder.toString().ifBlank { null }
    }
}
