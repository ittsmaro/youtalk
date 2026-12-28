package com.youtalk.app.session

import android.content.Context
import com.youtalk.app.audio.AudioCaptureEngine
import com.youtalk.app.audio.AudioFocusController
import com.youtalk.app.audio.AudioRouter
import com.youtalk.app.audio.AudioPlaybackEngine
import com.youtalk.app.audio.TempAacRecorder
import com.youtalk.app.network.GeminiLiveClient
import com.youtalk.app.network.LiveDiagnostics
import com.youtalk.app.network.LiveEvent
import com.youtalk.app.network.LiveSessionConfig
import com.youtalk.app.network.LiveStage
import com.youtalk.app.network.LiveStatus
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns a spoken session. v1.0.1: the microphone, playback track and temp AAC recorder are only
 * created **after** the server confirms `setupComplete`, so audio initialisation can never delay
 * or block the WebSocket handshake, and every failure is reported with its exact stage.
 */
class LiveSessionController(
    context: Context,
    private val client: GeminiLiveClient,
    private val scope: CoroutineScope
) {

    private val appContext = context.applicationContext
    private var playback: AudioPlaybackEngine? = null
    private var capture: AudioCaptureEngine? = null
    private var recorder: TempAacRecorder? = null
    private val focus = AudioFocusController(appContext)
    private val router = AudioRouter(appContext)

    /** Live routing state for the diagnostics overlay. */
    val routeState = router.state

    /** Playback health for the diagnostics overlay. */
    fun playbackBufferedMs(): Int = playback?.bufferedMs() ?: 0
    fun playbackUnderruns(): Int = playback?.underruns() ?: 0

    private var pumpJob: Job? = null
    private var eventJob: Job? = null
    private var audioReady = false

    private val _micLevel = MutableStateFlow(0f)
    private val _playbackLevel = MutableStateFlow(0f)
    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 256)
    private val _awaitingGreeting = MutableStateFlow(false)
    private var pendingOpener: String = ""
    private var openerSent = false
    private val transcriptBuilder = StringBuilder()
    private val inputBuilder = StringBuilder()

    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()
    val playbackLevel: StateFlow<Float> = _playbackLevel.asStateFlow()
    val status: StateFlow<LiveStatus> = client.status
    val stage: StateFlow<LiveStage> = client.stage
    val diagnostics: StateFlow<LiveDiagnostics> = client.diagnostics
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()

    /** True from setupComplete until the first model audio frame (shows "Starting conversation..."). */
    val awaitingGreeting: StateFlow<Boolean> = _awaitingGreeting.asStateFlow()

    @Volatile
    var micMuted: Boolean = false
        private set

    var recordingEnabled: Boolean = true

    /**
     * Connects only. Audio hardware starts when [LiveEvent.Connected] arrives, and the opening
     * turn is sent right after that so the model greets the learner first.
     */
    fun start(config: LiveSessionConfig, opener: String = ""): Boolean {
        pendingOpener = opener
        openerSent = false
        _awaitingGreeting.value = false
        if (!focus.request()) return false
        router.start()
        eventJob?.cancel()
        eventJob = scope.launch {
            client.events.collect { event ->
                when (event) {
                    LiveEvent.Connected -> {
                        startAudio()
                        if (pendingOpener.isNotBlank() &&
                            com.youtalk.app.core.session.SessionRules.shouldSendOpening(
                                stage = client.stage.value,
                                alreadySent = openerSent
                            )
                        ) {
                            openerSent = true
                            _awaitingGreeting.value = true
                            client.sendTurn(pendingOpener, turnComplete = true)
                        }
                    }
                    is LiveEvent.Audio -> {
                        _awaitingGreeting.value = false
                        playback?.enqueue(event.pcm)
                    }
                    is LiveEvent.InputTranscript -> {
                        inputBuilder.append(event.text).append(' ')
                        _events.emit(event)
                    }
                    is LiveEvent.OutputTranscript -> {
                        transcriptBuilder.append(event.text).append(' ')
                        _events.emit(event)
                    }
                    LiveEvent.Interrupted -> {
                        playback?.interrupt()
                        _events.emit(event)
                    }
                    else -> _events.emit(event)
                }
            }
        }
        client.connect(config)
        return true
    }

    private fun startAudio() {
        if (audioReady) return
        try {
            val player = AudioPlaybackEngine()
            if (!player.start()) {
                _events.tryEmit(LiveEvent.Failed(com.youtalk.app.network.LiveDiagnostics(
                    stage = LiveStage.AUDIO_START,
                    summary = "Could not open the playback track",
                    retryable = true
                )))
                return
            }
            playback = player
            if (recordingEnabled) {
                recorder = TempAacRecorder(appContext.cacheDir).also { it.start() }
            }
            val captureEngine = AudioCaptureEngine { chunk ->
                if (!micMuted) {
                    client.sendAudio(chunk)
                    recorder?.feed(chunk)
                }
            }
            if (!captureEngine.start()) {
                _events.tryEmit(LiveEvent.Failed(com.youtalk.app.network.LiveDiagnostics(
                    stage = LiveStage.AUDIO_START,
                    summary = "Could not open the microphone",
                    retryable = true
                )))
                return
            }
            capture = captureEngine
            micMuted = false
            audioReady = true
            pumpJob = scope.launch {
                while (true) {
                    _micLevel.value = captureEngine.level.value
                    _playbackLevel.value = player.level.value
                    kotlinx.coroutines.delay(60)
                }
            }
        } catch (t: Throwable) {
            _events.tryEmit(LiveEvent.Failed(com.youtalk.app.network.LiveDiagnostics(
                stage = LiveStage.AUDIO_START,
                summary = "Audio start failed",
                exception = "${t.javaClass.simpleName}: ${t.message}",
                retryable = true
            )))
        }
    }

    fun setMuted(muted: Boolean) {
        micMuted = muted
        capture?.muted = muted
        if (muted) playback?.interrupt()
        if (recordingEnabled) {
            if (muted) recorder?.pause() else recorder?.resume()
        }
        if (muted) client.sendAudioStreamEnd()
    }

    fun sendContext(text: String) = client.sendContext(text)

    fun retryFreshSession() {
        audioReady = false
        client.retryFreshSession()
    }

    fun resumeAfterInactivity() = retryFreshSession()

    fun transcript(): String {
        val model = transcriptBuilder.toString().trim()
        val user = inputBuilder.toString().trim()
        return buildString {
            if (user.isNotBlank()) appendLine("Learner: $user")
            if (model.isNotBlank()) appendLine("YouTalk: $model")
        }.trim()
    }

    /**
     * Ends the session, finalises the recording and returns the temp M4A (or null).
     * Finalisation is bounded: a stuck MediaCodec/MediaMuxer on Android 10 can never hang the
     * Debrief flow, it just yields null and the report is generated from transcripts.
     */
    suspend fun stop(): File? {
        teardownAudio()
        client.disconnect()
        router.stop()
        focus.release()
        val activeRecorder = recorder
        recorder = null
        if (!recordingEnabled || activeRecorder == null) return null
        return kotlinx.coroutines.withTimeoutOrNull(
            com.youtalk.app.core.session.SessionRules.RECORDER_TIMEOUT_MS
        ) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { activeRecorder.finish() }.getOrNull()
            }
        }
    }

    fun abort() {
        teardownAudio()
        client.disconnect()
        router.stop()
        focus.release()
        val activeRecorder = recorder
        recorder = null
        runCatching { activeRecorder?.abort() }
    }

    private fun teardownAudio() {
        capture?.stop()
        capture = null
        pumpJob?.cancel()
        pumpJob = null
        playback?.stop()
        playback = null
        audioReady = false
        _micLevel.value = 0f
        _playbackLevel.value = 0f
    }
}
