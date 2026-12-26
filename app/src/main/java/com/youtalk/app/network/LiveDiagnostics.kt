package com.youtalk.app.network

/** How far a connection attempt got. Shown verbatim on the in-app error card. */
enum class LiveStage(val label: String) {
    IDLE("Idle"),
    WS_HANDSHAKE("WS handshake"),
    SENDING_SETUP("Sending setup"),
    WAITING_SETUP_COMPLETE("Waiting for setupComplete"),
    AUDIO_START("Audio start"),
    LIVE("Live")
}

/**
 * Everything we know about a failed (or slow) connection attempt, with the API key stripped.
 * Pure data + pure helpers so it can be unit-tested.
 */
data class LiveDiagnostics(
    val stage: LiveStage = LiveStage.IDLE,
    val summary: String = "",
    val httpCode: Int? = null,
    val httpMessage: String? = null,
    val closeCode: Int? = null,
    val closeReason: String? = null,
    val exception: String? = null,
    val jsonError: String? = null,
    val attempts: Int = 0,
    val retryable: Boolean = true
) {
    fun render(): String = buildString {
        appendLine("YouTalk connection diagnostic")
        appendLine("Stage: ${stage.label}")
        if (summary.isNotBlank()) appendLine("Detail: $summary")
        if (httpCode != null) appendLine("HTTP: $httpCode ${httpMessage.orEmpty()}".trim())
        if (closeCode != null) appendLine("WebSocket close: $closeCode ${closeReason.orEmpty()}".trim())
        if (exception != null) appendLine("Exception: $exception")
        if (jsonError != null) appendLine("JSON: $jsonError")
        appendLine("Attempts: $attempts")
        appendLine("Retryable: $retryable")
        append("Endpoint: ${GeminiEndpoints.WS_PATH_LABEL}")
    }

    /** One-line version for the inline card. */
    fun headline(): String = when {
        closeCode != null && !closeReason.isNullOrBlank() -> "${stage.label} · ${closeCode}: $closeReason"
        httpCode != null -> "${stage.label} · HTTP $httpCode ${httpMessage.orEmpty()}".trim()
        jsonError != null -> "${stage.label} · $jsonError"
        exception != null -> "${stage.label} · $exception"
        summary.isNotBlank() -> "${stage.label} · $summary"
        else -> stage.label
    }
}

object GeminiEndpoints {
    const val WS_PATH_LABEL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
}

object Redactor {

    /** Removes the API key (and any key= query value) from anything user-visible or copied. */
    fun redact(text: String?, apiKey: String?): String? {
        if (text == null) return null
        var out = text
        if (!apiKey.isNullOrBlank()) {
            out = out.replace(apiKey, maskKey(apiKey))
        }
        out = Regex("([?&]key=)([A-Za-z0-9_\\-]+)").replace(out) { match ->
            match.groupValues[1] + maskKey(match.groupValues[2])
        }
        out = Regex("AIza[0-9A-Za-z_\\-]{10,}").replace(out) { match -> maskKey(match.value) }
        return out
    }

    fun maskKey(key: String): String {
        if (key.length <= 4) return "••••"
        return "••••" + key.takeLast(4)
    }
}

object ClosePolicy {

    /** Close codes that mean "this request will never succeed": do not retry silently. */
    fun isRetryableClose(code: Int): Boolean = code != 1003 && code != 1007 && code != 1008

    /** Handshake HTTP codes that mean the request itself is wrong: do not retry. */
    fun isRetryableHttp(code: Int): Boolean =
        code != 400 && code != 401 && code != 403 && code != 404
}
