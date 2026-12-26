package com.youtalk.app.session

import android.content.Context
import com.youtalk.app.audio.AudioCaptureEngine
import com.youtalk.app.audio.AudioFocusController
import com.youtalk.app.audio.AudioPlaybackEngine
import com.youtalk.app.audio.TempAacRecorder
import com.youtalk.app.network.GeminiLiveClient
import com.youtalk.app.network.LiveEvent
import com.youtalk.app.network.LiveSessionConfig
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
 * Owns everything that happens during a spoken session: mic capture, playback, the compressed
 * temp recording, audio focus and the WebSocket client. Mute truly stops PCM from leaving the
 * device and pauses the recording so the file matches spoken content.
 */
class LiveSessionController(
    context: Context,
    private val client: GeminiLiveClient,
    private val scope: CoroutineScope
) {

    private val appContext = context.applicationContext
    private val playback = AudioPlaybackEngine()
    private val focus = AudioFocusController(appContext)
    private val recorder = TempAacRecorder(appContext.cacheDir)

    private var capture: AudioCaptureEngine? = null
    private var pumpJob: Job? = null

    private val _micLevel = MutableStateFlow(0f)
    private val _playbackLevel = MutableStateFlow(0f)
    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 256)
    private val transcriptBuilder = StringBuilder()
    private val inputBuilder = StringBuilder()

    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()
    val playbackLevel: StateFlow<Float> = _playbackLevel.asStateFlow()
    val status: StateFlow<LiveStatus> = client.status
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()

    @Volatile
    var micMuted: Boolean = false
        private set

    var recordingEnabled: Boolean = true

    fun start(config: LiveSessionConfig): Boolean {
        if (!focus.request()) return false
        val playbackStarted = playback.start()
        if (recordingEnabled) recorder.start()
        val captureEngine = AudioCaptureEngine { chunk ->
            if (!micMuted) {
                client.sendAudio(chunk)
                if (recordingEnabled) recorder.feed(chunk)
            }
        }
        val captureStarted = captureEngine.start()
        if (!captureStarted) {
            focus.release()
            playback.stop()
            recorder.abort()
            return false
        }
        capture = captureEngine
        micMuted = false
        client.connect(config)
        pumpJob = scope.launch {
            while (true) {
                _micLevel.value = captureEngine.level.value
                _playbackLevel.value = playback.level.value
                kotlinx.coroutines.delay(60)
            }
        }
        scope.launch {
            client.events.collect { event ->
                when (event) {
                    is LiveEvent.Audio -> playback.enqueue(event.pcm)
                    is LiveEvent.InputTranscript -> {
                        inputBuilder.append(event.text).append(' ')
                        _events.emit(event)
                    }
                    is LiveEvent.OutputTranscript -> {
                        transcriptBuilder.append(event.text).append(' ')
                        _events.emit(event)
                    }
                    LiveEvent.Interrupted -> {
                        playback.clearQueue()
                        _events.emit(event)
                    }
                    else -> _events.emit(event)
                }
            }
        }
        return true
    }

    fun setMuted(muted: Boolean) {
        micMuted = muted
        capture?.muted = muted
        if (recordingEnabled) {
            if (muted) recorder.pause() else recorder.resume()
        }
        if (muted) client.sendAudioStreamEnd()
    }

    fun sendContext(text: String) = client.sendContext(text)

    fun resumeAfterInactivity() = client.resumeAfterInactivity()

    fun transcript(): String {
        val model = transcriptBuilder.toString().trim()
        val user = inputBuilder.toString().trim()
        return buildString {
            if (user.isNotBlank()) appendLine("Learner: $user")
            if (model.isNotBlank()) appendLine("YouTalk: $model")
        }.trim()
    }

    /** Ends the session, finalises the recording and returns the temp M4A (or null). */
    fun stop(): File? {
        capture?.stop()
        capture = null
        pumpJob?.cancel()
        pumpJob = null
        client.disconnect()
        playback.stop()
        focus.release()
        return if (recordingEnabled) recorder.finish() else null
    }

    fun abort() {
        capture?.stop()
        capture = null
        pumpJob?.cancel()
        pumpJob = null
        client.disconnect()
        playback.stop()
        focus.release()
        recorder.abort()
    }
}
