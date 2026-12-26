package com.youtalk.app.network

import android.util.Base64
import com.youtalk.app.core.config.GeminiConfig
import java.util.concurrent.TimeUnit
import kotlin.math.min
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
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

enum class LiveStatus { IDLE, CONNECTING, LIVE, RECONNECTING, PAUSED, ERROR }

sealed interface LiveEvent {
    data object Connected : LiveEvent
    data class Audio(val pcm: ByteArray) : LiveEvent
    data class InputTranscript(val text: String) : LiveEvent
    data class OutputTranscript(val text: String) : LiveEvent
    data object TurnComplete : LiveEvent
    data object Interrupted : LiveEvent
    data class Reconnecting(val attempt: Int) : LiveEvent
    data class Failed(val message: String) : LiveEvent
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
 * Thin, resilient wrapper around the BidiGenerateContent WebSocket:
 * setup handshake, PCM streaming, context updates, GoAway handling and
 * resumption-handle reconnects with exponential backoff (1s, 2s, 4s; max 3 tries).
 */
class GeminiLiveClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(LiveStatus.IDLE)
    val status: StateFlow<LiveStatus> = _status.asStateFlow()

    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 512)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()

    private var socket: WebSocket? = null
    private var config: LiveSessionConfig? = null
    private var resumptionHandle: String? = null
    private var attempt = 0
    private var closing = false
    private var lastActivityAt = 0L
    private var watchdog: Job? = null
    private val json = LiveProtocolJson.json

    fun connect(sessionConfig: LiveSessionConfig) {
        config = sessionConfig
        resumptionHandle = null
        attempt = 0
        closing = false
        openSocket()
        startWatchdog()
    }

    private fun openSocket() {
        val sessionConfig = config ?: return
        _status.value = if (attempt == 0) LiveStatus.CONNECTING else LiveStatus.RECONNECTING
        val request = Request.Builder().url(GeminiConfig.wsUrl(sessionConfig.apiKey)).build()
        socket = http.newWebSocket(request, Listener())
    }

    private fun sendSetup(webSocket: WebSocket) {
        val sessionConfig = config ?: return
        val message = LiveProtocolJson.setupMessage(
            modelResource = GeminiConfig.modelResource(GeminiConfig.LIVE_MODEL_ID),
            systemPrompt = sessionConfig.systemPrompt,
            voice = sessionConfig.voice.ifBlank { GeminiConfig.DEFAULT_VOICE },
            languageCode = sessionConfig.languageCode,
            thinkingLevel = sessionConfig.thinkingLevel,
            resumptionHandle = resumptionHandle,
            enableTranscriptions = sessionConfig.enableTranscriptions
        )
        webSocket.send(json.encodeToString(ClientMessage.serializer(), message))
    }

    /** Streams one PCM16 chunk (16 kHz mono). Ignored unless the session is live. */
    fun sendAudio(pcm: ByteArray) {
        if (_status.value != LiveStatus.LIVE) return
        val encoded = Base64.encodeToString(pcm, Base64.NO_WRAP)
        val message = ClientMessage(
            realtimeInput = RealtimeInput(
                audio = Blob(mimeType = GeminiConfig.INPUT_MIME, data = encoded)
            )
        )
        val sent = socket?.send(json.encodeToString(ClientMessage.serializer(), message)) ?: false
        if (sent) lastActivityAt = System.currentTimeMillis()
    }

    fun sendAudioStreamEnd() {
        if (_status.value != LiveStatus.LIVE) return
        val message = ClientMessage(realtimeInput = RealtimeInput(audioStreamEnd = true))
        socket?.send(json.encodeToString(ClientMessage.serializer(), message))
    }

    /** Silent background context update: never triggers a turn on its own. */
    fun sendContext(text: String) {
        if (text.isBlank()) return
        if (_status.value != LiveStatus.LIVE && _status.value != LiveStatus.RECONNECTING) return
        val message = ClientMessage(
            clientContent = ClientContent(
                turns = listOf(Content(role = "user", parts = listOf(Part(text = text)))),
                turnComplete = false
            )
        )
        socket?.send(json.encodeToString(ClientMessage.serializer(), message))
        lastActivityAt = System.currentTimeMillis()
    }

    fun disconnect() {
        closing = true
        watchdog?.cancel()
        watchdog = null
        socket?.close(1000, "client closed")
        socket = null
        _status.value = LiveStatus.IDLE
    }

    fun resumeAfterInactivity() {
        attempt = 0
        closing = false
        openSocket()
    }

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

    private fun scheduleReconnect(reason: String) {
        if (closing) return
        if (attempt >= GeminiConfig.RECONNECT_MAX_ATTEMPTS) {
            _status.value = LiveStatus.ERROR
            _events.tryEmit(LiveEvent.Failed(reason))
            return
        }
        attempt += 1
        _status.value = LiveStatus.RECONNECTING
        _events.tryEmit(LiveEvent.Reconnecting(attempt))
        val delayMs = GeminiConfig.RECONNECT_BASE_DELAY_MS * (1L shl (attempt - 1))
        scope.launch {
            delay(min(delayMs, 8_000L))
            if (!closing) openSocket()
        }
    }

    private fun handleMessage(text: String) {
        val message = runCatching {
            json.decodeFromString(ServerMessage.serializer(), text)
        }.getOrNull() ?: return

        lastActivityAt = System.currentTimeMillis()

        message.setupComplete?.let {
            attempt = 0
            _status.value = LiveStatus.LIVE
            _events.tryEmit(LiveEvent.Connected)
        }

        message.sessionResumptionUpdate?.let { update ->
            if (update.resumable == true && !update.newHandle.isNullOrBlank()) {
                resumptionHandle = update.newHandle
            }
        }

        message.goAway?.let {
            // Server will drain the connection soon: reconnect transparently.
            if (!closing) {
                socket?.cancel()
                scheduleReconnect("Session rotated by server")
            }
            return
        }

        message.serverContent?.let { content ->
            content.modelTurn?.parts?.forEach { part ->
                val inline = part.inlineData
                if (inline != null && inline.data.isNotBlank()) {
                    val bytes = runCatching {
                        Base64.decode(inline.data, Base64.DEFAULT)
                    }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        _events.tryEmit(LiveEvent.Audio(bytes))
                    }
                }
                part.text?.takeIf { it.isNotBlank() }?.let {
                    _events.tryEmit(LiveEvent.OutputTranscript(it))
                }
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
            sendSetup(webSocket)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleMessage(text)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            val reason = t.message ?: response?.message ?: "Connection lost"
            scheduleReconnect(reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (!closing) {
                _status.value = LiveStatus.PAUSED
                _events.tryEmit(LiveEvent.Closed)
            }
        }
    }
}
