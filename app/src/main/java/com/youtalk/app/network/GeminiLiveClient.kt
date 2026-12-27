package com.youtalk.app.network

import android.util.Base64
import com.youtalk.app.core.config.GeminiConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

enum class LiveStatus { IDLE, CONNECTING, LIVE, RECONNECTING, PAUSED, ERROR }

sealed interface LiveEvent {
    data object Connected : LiveEvent
    data class Audio(val pcm: ByteArray) : LiveEvent
    data class InputTranscript(val text: String) : LiveEvent
    data class OutputTranscript(val text: String) : LiveEvent
    data object TurnComplete : LiveEvent
    data object Interrupted : LiveEvent
    data class Reconnecting(val attempt: Int, val max: Int) : LiveEvent
    data class Failed(val diagnostics: LiveDiagnostics) : LiveEvent
    data object Closed : LiveEvent
    data object InactivityPaused : LiveEvent
}

data class LiveSessionConfig(
    val apiKey: String,
    val systemPrompt: String,
    val voice: String = GeminiConfig.DEFAULT_VOICE,
    val languageCode: String? = GeminiConfig.DEFAULT_LANGUAGE_CODE,
    val thinkingLevel: String? = null,
    val enableTranscriptions: Boolean = true
)

/**
 * BidiGenerateContent WebSocket client with an explicit, observable state machine.
 *
 * v1.0.1 changes (after the "Connecting" hang):
 *  - A 12 s watchdog on handshake + setupComplete; the UI can never sit on "Connecting" forever.
 *  - Every callback (onOpen/onClosing/onClosed/onFailure), every in-band `{"error":…}` frame and
 *    every JSON failure is captured in [LiveDiagnostics] with the API key redacted.
 *  - Non-retryable close codes (1003/1007/1008) and handshake HTTP errors (400/401/403/404) stop
 *    immediately instead of looping.
 *  - Audio is never started from here; the session controller waits for [LiveEvent.Connected].
 */
class GeminiLiveClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(GeminiConfig.CONNECT_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(GeminiConfig.CONNECT_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(LiveStatus.IDLE)
    val status: StateFlow<LiveStatus> = _status.asStateFlow()

    private val _diagnostics = MutableStateFlow(LiveDiagnostics())
    val diagnostics: StateFlow<LiveDiagnostics> = _diagnostics.asStateFlow()

    private val _stage = MutableStateFlow(LiveStage.IDLE)
    val stage: StateFlow<LiveStage> = _stage.asStateFlow()

    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 512)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()

    private var socket: WebSocket? = null
    private var config: LiveSessionConfig? = null
    private var resumptionHandle: String? = null
    private var attempt = 0
    private var closing = false
    private var lastActivityAt = 0L
    private var watchdog: Job? = null
    private var handshakeJob: Job? = null
    private val json = LiveProtocolJson.json

    fun connect(sessionConfig: LiveSessionConfig) {
        config = sessionConfig
        resumptionHandle = null
        attempt = 0
        closing = false
        _diagnostics.value = LiveDiagnostics(stage = LiveStage.WS_HANDSHAKE)
        openSocket()
        startWatchdog()
    }

    private fun openSocket() {
        val sessionConfig = config ?: return
        _status.value = if (attempt == 0) LiveStatus.CONNECTING else LiveStatus.RECONNECTING
        _stage.value = LiveStage.WS_HANDSHAKE
        val request = Request.Builder().url(GeminiConfig.wsUrl(sessionConfig.apiKey)).build()
        startHandshakeTimer()
        socket = http.newWebSocket(request, Listener())
    }

    private fun startHandshakeTimer() {
        handshakeJob?.cancel()
        handshakeJob = scope.launch {
            delay(GeminiConfig.CONNECT_TIMEOUT_SECONDS * 1_000L)
            if (_status.value != LiveStatus.LIVE && !closing) {
                fail(
                    summary = "No response from Gemini within ${GeminiConfig.CONNECT_TIMEOUT_SECONDS}s",
                    stage = _stage.value,
                    retryable = true
                )
            }
        }
    }

    private fun sendSetup(webSocket: WebSocket) {
        val sessionConfig = config ?: return
        _stage.value = LiveStage.SENDING_SETUP
        val message = LiveProtocolJson.setupMessage(
            modelResource = GeminiConfig.modelResource(GeminiConfig.LIVE_MODEL_ID),
            systemPrompt = sessionConfig.systemPrompt,
            voice = sessionConfig.voice.ifBlank { GeminiConfig.DEFAULT_VOICE },
            languageCode = sessionConfig.languageCode,
            thinkingLevel = sessionConfig.thinkingLevel,
            resumptionHandle = resumptionHandle,
            enableTranscriptions = sessionConfig.enableTranscriptions
        )
        try {
            val payload = json.encodeToString(ClientMessage.serializer(), message)
            val sent = webSocket.send(payload)
            if (!sent) {
                fail("Could not write the setup frame to the socket", LiveStage.SENDING_SETUP, retryable = true)
                return
            }
            _stage.value = LiveStage.WAITING_SETUP_COMPLETE
        } catch (t: Throwable) {
            fail(
                summary = "Could not encode the setup message",
                stage = LiveStage.SENDING_SETUP,
                exception = "${t.javaClass.simpleName}: ${t.message}",
                retryable = false
            )
        }
    }

    fun sendAudio(pcm: ByteArray) {
        if (_status.value != LiveStatus.LIVE) return
        val encoded = Base64.encodeToString(pcm, Base64.NO_WRAP)
        val message = ClientMessage(
            realtimeInput = RealtimeInput(
                audio = Blob(mimeType = GeminiConfig.INPUT_MIME, data = encoded)
            )
        )
        try {
            val sent = socket?.send(json.encodeToString(ClientMessage.serializer(), message)) ?: false
            if (sent) lastActivityAt = System.currentTimeMillis()
        } catch (t: Throwable) {
            fail(
                summary = "Could not encode an audio frame",
                stage = LiveStage.LIVE,
                exception = "${t.javaClass.simpleName}: ${t.message}",
                retryable = false
            )
        }
    }

    fun sendAudioStreamEnd() {
        if (_status.value != LiveStatus.LIVE) return
        val message = ClientMessage(realtimeInput = RealtimeInput(audioStreamEnd = true))
        runCatching { socket?.send(json.encodeToString(ClientMessage.serializer(), message)) }
    }

    /**
     * A real user turn with `turnComplete = true`: this is what makes the model speak first.
     * Sent immediately after `setupComplete` (see LiveSessionController).
     */
    fun sendTurn(text: String, turnComplete: Boolean = true) {
        if (text.isBlank()) return
        if (_status.value != LiveStatus.LIVE) return
        val message = ClientMessage(
            clientContent = ClientContent(
                turns = listOf(Content(role = "user", parts = listOf(Part(text = text)))),
                turnComplete = turnComplete
            )
        )
        try {
            socket?.send(json.encodeToString(ClientMessage.serializer(), message))
            lastActivityAt = System.currentTimeMillis()
        } catch (t: Throwable) {
            fail(
                summary = "Could not send the opening turn",
                stage = _stage.value,
                exception = "${t.javaClass.simpleName}: ${t.message}",
                retryable = false
            )
        }
    }

    /** Silent background context update: never triggers a turn on its own. */
    fun sendContext(text: String) {
        if (text.isBlank()) return
        if (_status.value != LiveStatus.LIVE) return
        val message = ClientMessage(
            clientContent = ClientContent(
                turns = listOf(Content(role = "user", parts = listOf(Part(text = text)))),
                turnComplete = false
            )
        )
        try {
            socket?.send(json.encodeToString(ClientMessage.serializer(), message))
            lastActivityAt = System.currentTimeMillis()
        } catch (t: Throwable) {
            fail(
                summary = "Could not encode a context update",
                stage = LiveStage.LIVE,
                exception = "${t.javaClass.simpleName}: ${t.message}",
                retryable = false
            )
        }
    }

    fun disconnect() {
        closing = true
        watchdog?.cancel()
        watchdog = null
        handshakeJob?.cancel()
        handshakeJob = null
        runCatching { socket?.close(1000, "client closed") }
        socket = null
        _status.value = LiveStatus.IDLE
        _stage.value = LiveStage.IDLE
    }

    /** Retry button: clears a stale resumption handle and starts a fresh session. */
    fun retryFreshSession() {
        resumptionHandle = null
        attempt = 0
        closing = false
        _diagnostics.value = LiveDiagnostics(stage = LiveStage.WS_HANDSHAKE)
        openSocket()
    }

    fun resumeAfterInactivity() = retryFreshSession()

    private fun startWatchdog() {
        watchdog?.cancel()
        watchdog = scope.launch {
            while (!closing) {
                delay(5_000)
                if (_status.value == LiveStatus.LIVE && lastActivityAt > 0L) {
                    val idleSeconds = (System.currentTimeMillis() - lastActivityAt) / 1000
                    if (idleSeconds >= GeminiConfig.INACTIVITY_TIMEOUT_SECONDS - 15) {
                        _status.value = LiveStatus.PAUSED
                        _events.tryEmit(LiveEvent.InactivityPaused)
                    }
                }
            }
        }
    }

    private fun redacted(text: String?): String? = Redactor.redact(text, config?.apiKey)

    private fun fail(
        summary: String,
        stage: LiveStage,
        retryable: Boolean,
        httpCode: Int? = null,
        httpMessage: String? = null,
        closeCode: Int? = null,
        closeReason: String? = null,
        exception: String? = null,
        jsonError: String? = null
    ) {
        handshakeJob?.cancel()
        handshakeJob = null
        runCatching { socket?.cancel() }
        socket = null
        _stage.value = stage
        val diagnostics = LiveDiagnostics(
            stage = stage,
            summary = redacted(summary).orEmpty(),
            httpCode = httpCode,
            httpMessage = redacted(httpMessage),
            closeCode = closeCode,
            closeReason = redacted(closeReason),
            exception = redacted(exception),
            jsonError = redacted(jsonError),
            attempts = attempt,
            retryable = retryable
        )
        _diagnostics.value = diagnostics
        if (retryable && !closing && attempt < GeminiConfig.RECONNECT_MAX_ATTEMPTS) {
            scheduleReconnect(diagnostics)
        } else {
            _status.value = LiveStatus.ERROR
            _events.tryEmit(LiveEvent.Failed(diagnostics))
        }
    }

    private fun scheduleReconnect(diagnostics: LiveDiagnostics) {
        attempt += 1
        _status.value = LiveStatus.RECONNECTING
        _events.tryEmit(LiveEvent.Reconnecting(attempt, GeminiConfig.RECONNECT_MAX_ATTEMPTS))
        val delayMs = GeminiConfig.RECONNECT_BASE_DELAY_MS * (1L shl (attempt - 1))
        scope.launch {
            delay(minOf(delayMs, 4_000L))
            if (!closing) openSocket()
        }
    }

    private fun handleMessage(text: String) {
        lastActivityAt = System.currentTimeMillis()

        // In-band protocol errors arrive as {"error":{code,message,status}} — never swallow them.
        val inBandError = runCatching {
            val root = json.parseToJsonElement(text).jsonObject
            (root["error"] as? JsonObject)
        }.getOrNull()
        if (inBandError != null) {
            val code = inBandError["code"]?.jsonPrimitive?.contentOrNull
            val message = inBandError["message"]?.jsonPrimitive?.contentOrNull
            fail(
                summary = "Gemini rejected the session",
                stage = _stage.value,
                retryable = false,
                httpCode = code?.toIntOrNull(),
                httpMessage = message
            )
            return
        }

        val message = try {
            json.decodeFromString(ServerMessage.serializer(), text)
        } catch (t: Throwable) {
            fail(
                summary = "Could not parse a server frame",
                stage = _stage.value,
                exception = "${t.javaClass.simpleName}: ${t.message}",
                jsonError = t.message,
                retryable = false
            )
            return
        }

        message.setupComplete?.let {
            attempt = 0
            handshakeJob?.cancel()
            handshakeJob = null
            _stage.value = LiveStage.LIVE
            _status.value = LiveStatus.LIVE
            _events.tryEmit(LiveEvent.Connected)
        }

        message.sessionResumptionUpdate?.let { update ->
            if (update.resumable == true && !update.newHandle.isNullOrBlank()) {
                resumptionHandle = update.newHandle
            }
        }

        message.goAway?.let {
            if (!closing) {
                // Planned drain: reconnect once with the latest handle, without touching the UI stage.
                _status.value = LiveStatus.RECONNECTING
                _events.tryEmit(LiveEvent.Reconnecting(attempt + 1, GeminiConfig.RECONNECT_MAX_ATTEMPTS))
                runCatching { socket?.close(1000, "goAway") }
                socket = null
                attempt = 0
                scope.launch {
                    delay(600)
                    if (!closing) openSocket()
                }
            }
            return
        }

        message.serverContent?.let { content ->
            content.modelTurn?.parts?.forEach { part ->
                val inline = part.inlineData
                if (inline != null && inline.data.isNotBlank()) {
                    val bytes = runCatching { Base64.decode(inline.data, Base64.DEFAULT) }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) _events.tryEmit(LiveEvent.Audio(bytes))
                }
                part.text?.takeIf { it.isNotBlank() }?.let { _events.tryEmit(LiveEvent.OutputTranscript(it)) }
            }
            content.inputTranscription?.text?.takeIf { it.isNotBlank() }?.let {
                _events.tryEmit(LiveEvent.InputTranscript(it))
            }
            content.outputTranscription?.text?.takeIf { it.isNotBlank() }?.let {
                _events.tryEmit(LiveEvent.OutputTranscript(it))
            }
            if (content.interrupted == true) _events.tryEmit(LiveEvent.Interrupted)
            if (content.turnComplete == true) _events.tryEmit(LiveEvent.TurnComplete)
        }
    }

    private inner class Listener : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            _stage.value = LiveStage.WS_HANDSHAKE
            sendSetup(webSocket)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleMessage(text)
        }

        /**
         * Gemini Live sends some (or all) server frames as binary WebSocket frames. v1.0.0 only
         * implemented the String overload, so every binary frame — including `setupComplete` —
         * was silently dropped and the UI sat on "Connecting" forever with no error at all.
         */
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            handleMessage(bytes.utf8())
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            if (closing) return
            fail(
                summary = "Server closed the session",
                stage = _stage.value,
                retryable = ClosePolicy.isRetryableClose(code),
                closeCode = code,
                closeReason = reason.ifBlank { null }
            )
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (closing) return
            fail(
                summary = "Session closed",
                stage = _stage.value,
                retryable = ClosePolicy.isRetryableClose(code),
                closeCode = code,
                closeReason = reason.ifBlank { null }
            )
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            val httpCode = response?.code
            fail(
                summary = response?.message ?: "Connection failed",
                stage = _stage.value,
                retryable = httpCode?.let { ClosePolicy.isRetryableHttp(it) } ?: true,
                httpCode = httpCode,
                httpMessage = response?.message,
                exception = "${t.javaClass.simpleName}: ${t.message}"
            )
        }
    }
}
