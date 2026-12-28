package com.youtalk.app.network

import com.youtalk.app.core.config.GeminiConfig

/** The stages a single evaluation passes through, in the only order they may be reported. */
enum class EvalStage(val label: String) {
    PREPARING("Preparing payload"),
    SENDING("Sending request"),
    WAITING("Waiting for response"),
    READING("Reading body"),
    PARSING("Parsing JSON")
}

/**
 * One HTTP attempt, kept whole. Attempts are never merged: a 503 from the first and a timeout
 * from the second are two separate records with their own model, mode and stage.
 */
data class EvalAttempt(
    val index: Int,
    val modelId: String,
    val mode: String,
    val payloadBytes: Int,
    val stage: EvalStage,
    val httpCode: Int = 0,
    val retryAfterSec: Int? = null,
    val bodySnippet: String = "",
    val exceptionType: String? = null,
    val exceptionMsg: String? = null,
    val elapsedMs: Long = 0
) {
    fun render(): String = buildString {
        appendLine("Attempt #$index · $mode · model=$modelId · ${payloadBytes}B · ${elapsedMs}ms")
        appendLine("  stage: ${stage.label}")
        if (httpCode != 0) appendLine("  http: $httpCode")
        retryAfterSec?.let { appendLine("  retry-after: ${it}s") }
        if (bodySnippet.isNotBlank()) appendLine("  body: $bodySnippet")
        if (exceptionType != null) appendLine("  exception: $exceptionType: ${exceptionMsg.orEmpty()}")
    }
}

/** What the error card and the diagnostics overlay read. */
data class EvalResult(
    val body: String?,
    val stage: EvalStage,
    val attempts: List<EvalAttempt>,
    val modelUsed: String?,
    val status: String
) {
    val failed: Boolean get() = body == null

    fun diagnosticText(versionName: String, sdkInt: Int, fallbackModel: String?): String = buildString {
        appendLine("YouTalk evaluation diagnostic")
        appendLine("App: $versionName · Android SDK $sdkInt")
        appendLine("LIVE_MODEL_ID: ${GeminiConfig.LIVE_MODEL_ID}")
        appendLine("EVAL_MODEL_ID: ${GeminiConfig.EVAL_MODEL_ID}")
        appendLine("Fallback eval model: ${fallbackModel ?: "(none)"}")
        appendLine("Stage: ${stage.label}")
        appendLine("Attempts: ${attempts.size}")
        attempts.forEach { append(it.render()) }
    }
}

/** Retry rules, kept pure so they can be tested without a network. */
object EvalPolicy {

    /** 503 and 429 are the two answers that mean "ask again"; 4xx means the request is wrong. */
    fun isRetryable(httpCode: Int): Boolean = httpCode == 503 || httpCode == 429

    fun isRetryable(exceptionType: String?): Boolean =
        exceptionType == "SocketTimeoutException" ||
            exceptionType == "UnknownHostException" ||
            exceptionType == "ConnectException"

    /** Honours Retry-After when the server sends one, otherwise 2 s then 5 s. */
    fun backoffMs(attemptIndex: Int, retryAfterSec: Int?): Long {
        if (retryAfterSec != null && retryAfterSec > 0) return retryAfterSec * 1000L
        return if (attemptIndex <= 1) 2_000L else 5_000L
    }

    /** Two retries on the primary model, then one try on the fallback if the user set one. */
    fun nextModelAfterRetries(fallback: String?): String? =
        fallback?.trim()?.takeIf { it.isNotBlank() }

    fun maxPrimaryAttempts(): Int = 3
}

/** One HTTP answer, already read. */
data class EvalHttp(val code: Int, val body: String, val retryAfterSec: Int? = null)

/**
 * Runs an evaluation the way the spec requires: every attempt recorded separately, the HTTP
 * status checked before any parsing, retries with backoff only for 503/429/transient timeouts,
 * and one fallback-model attempt when the primary stays busy.
 */
class EvalRunner(
    private val post: suspend (modelId: String, body: String) -> EvalHttp,
    private val onStage: (EvalStage) -> Unit = {},
    private val onRetryNotice: (String) -> Unit = {},
    private val sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun run(
        payload: String,
        mode: String,
        primaryModel: String = GeminiConfig.EVAL_MODEL_ID,
        fallbackModel: String? = null
    ): EvalResult {
        val attempts = ArrayList<EvalAttempt>()
        onStage(EvalStage.PREPARING)
        if (payload.isBlank()) {
            return EvalResult(null, EvalStage.PREPARING, attempts, null, "Empty payload")
        }

        var index = 0
        var model = primaryModel
        var retriesLeft = EvalPolicy.maxPrimaryAttempts() - 1
        var fallbackTried = false

        while (true) {
            index++
            val started = clock()
            onStage(EvalStage.SENDING)
            var attempt = EvalAttempt(
                index = index,
                modelId = model,
                mode = mode,
                payloadBytes = payload.toByteArray().size,
                stage = EvalStage.SENDING
            )
            val http = try {
                onStage(EvalStage.WAITING)
                post(model, payload)
            } catch (t: Throwable) {
                val type = t.javaClass.simpleName
                attempts += attempt.copy(
                    stage = EvalStage.WAITING,
                    exceptionType = type,
                    exceptionMsg = t.message,
                    elapsedMs = clock() - started
                )
                if (EvalPolicy.isRetryable(type) && retriesLeft > 0) {
                    retriesLeft--
                    val wait = EvalPolicy.backoffMs(index, null)
                    onRetryNotice("Network problem — retrying in ${wait / 1000}s (${attempts.size}/3)")
                    sleep(wait)
                    continue
                }
                if (!fallbackTried && EvalPolicy.nextModelAfterRetries(fallbackModel) != null) {
                    fallbackTried = true
                    model = EvalPolicy.nextModelAfterRetries(fallbackModel)!!
                    onRetryNotice("Network problem on $primaryModel — trying $model")
                    continue
                }
                return EvalResult(
                    body = null,
                    stage = EvalStage.WAITING,
                    attempts = attempts,
                    modelUsed = model,
                    status = type
                )
            }

            onStage(EvalStage.READING)
            attempt = attempt.copy(
                stage = EvalStage.READING,
                httpCode = http.code,
                retryAfterSec = http.retryAfterSec,
                bodySnippet = http.body.take(400),
                elapsedMs = clock() - started
            )

            // HTTP status is decided BEFORE any parsing: a 503 never reports "Parsing JSON".
            if (http.code !in 200..299) {
                attempts += attempt
                if (EvalPolicy.isRetryable(http.code) && retriesLeft > 0) {
                    retriesLeft--
                    val wait = EvalPolicy.backoffMs(index, http.retryAfterSec)
                    onRetryNotice(
                        "Server busy (HTTP ${http.code}) — retrying in ${wait / 1000}s (${attempts.size}/3)"
                    )
                    sleep(wait)
                    continue
                }
                // A fallback model is only for a busy server, never for a wrong request.
                if (EvalPolicy.isRetryable(http.code) && !fallbackTried &&
                    EvalPolicy.nextModelAfterRetries(fallbackModel) != null
                ) {
                    fallbackTried = true
                    model = EvalPolicy.nextModelAfterRetries(fallbackModel)!!
                    onRetryNotice("HTTP ${http.code} on $primaryModel — trying $model")
                    continue
                }
                return EvalResult(
                    body = null,
                    stage = EvalStage.WAITING,
                    attempts = attempts,
                    modelUsed = model,
                    status = "HTTP ${http.code}"
                )
            }

            attempts += attempt.copy(stage = EvalStage.PARSING)
            onStage(EvalStage.PARSING)
            return EvalResult(
                body = http.body,
                stage = EvalStage.PARSING,
                attempts = attempts,
                modelUsed = model,
                status = "HTTP ${http.code}"
            )
        }
    }
}
