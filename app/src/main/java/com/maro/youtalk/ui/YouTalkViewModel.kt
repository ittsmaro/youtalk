package com.maro.youtalk.ui

import android.app.Activity
import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.maro.youtalk.BuildConfig
import com.maro.youtalk.audio.AudioEngine
import com.maro.youtalk.data.AccentKey
import com.maro.youtalk.data.AppScreen
import com.maro.youtalk.data.AudioRouteMode
import com.maro.youtalk.data.DebriefPaneState
import com.maro.youtalk.data.DebriefResult
import com.maro.youtalk.data.HINT_STARTERS
import com.maro.youtalk.data.LiveDiagnosticsSnapshot
import com.maro.youtalk.data.PlacementProfile
import com.maro.youtalk.data.PracticeMode
import com.maro.youtalk.data.SAMPLE_TOPICS
import com.maro.youtalk.data.SecureStorage
import com.maro.youtalk.data.SurfaceTheme
import com.maro.youtalk.data.ThreadVisualState
import com.maro.youtalk.data.UserSettings
import com.maro.youtalk.data.redactApiKey
import com.maro.youtalk.network.AvailableModelInfo
import com.maro.youtalk.network.EvalOutcome
import com.maro.youtalk.network.EvaluationPipeline
import com.maro.youtalk.network.GeminiLiveClient
import com.maro.youtalk.network.LiveSessionListener
import com.maro.youtalk.network.ModelTestResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class YouTalkUiState(
    val currentScreen: AppScreen = AppScreen.API_SETUP,
    val placementOpenedFromSettings: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val maskedApiKey: String = "(not set)",
    val placementProfile: PlacementProfile? = null,
    val placementStage: Int = 0, // 0,1,2 = live stages, 3 = result card
    val selectedMode: PracticeMode = PracticeMode.FREE,
    val topicInput: String = "",
    val activeTopic: String = PracticeMode.FREE.defaultTopic,
    val lastDebrief: DebriefResult? = null,
    val threadState: ThreadVisualState = ThreadVisualState.IDLE,
    val isMuted: Boolean = false,
    val captionsVisible: Boolean = false,
    val hintVisible: Boolean = false,
    val hintEyebrow: String = "Natural Phrase",
    val hintText: String = HINT_STARTERS.first(),
    val lastCaptionSpeaker: String = "YouTalk",
    val lastCaptionText: String = "",
    val drillRound: Int = 0, // 0=4m, 1=3m, 2=2m
    val drillRemainingSec: Int = 240,
    val debriefPane: DebriefPaneState = DebriefPaneState.Loading(),
    val debriefSummaryChip: String = "Free Talk · 0m",
    val diagnostics: LiveDiagnosticsSnapshot = LiveDiagnosticsSnapshot(),
    val availableModels: List<AvailableModelInfo> = emptyList(),
    val modelsLoading: Boolean = false,
    val modelsError: String? = null,
    val testModelResult: ModelTestResult? = null,
    val toastMessage: String? = null,
    val showEndSessionDialog: Boolean = false,
    val showSkipPlacementDialog: Boolean = false
)

class YouTalkViewModel(application: Application) : AndroidViewModel(application), LiveSessionListener {

    private val storage = SecureStorage(application)
    private val evalPipeline = EvaluationPipeline(
        appVersion = BuildConfig.VERSION_NAME.removeSuffix("-debug"),
        androidSdk = Build.VERSION.SDK_INT
    )
    private val audioEngine = AudioEngine(application) { pcm ->
        liveClient.sendMicPcm16k(pcm)
    }
    private val liveClient = GeminiLiveClient(this)

    private val _uiState = MutableStateFlow(YouTalkUiState())
    val uiState: StateFlow<YouTalkUiState> = _uiState.asStateFlow()

    private val sessionTranscript = StringBuilder()
    private var liveStartedAtMs: Long = 0L
    private var topicCycleIndex: Int = 0
    private var hintCycleIndex: Int = 0
    private var wsStateStr: String = "IDLE"
    private var wsCloseCodeStr: String = "-"

    private var drillTimerJob: Job? = null
    private var evalJob: Job? = null
    private var evalTickerJob: Job? = null
    private var diagPollJob: Job? = null

    init {
        val savedKey = storage.getApiKey()
        val settings = storage.loadSettings()
        val placement = storage.loadPlacement()
        val lastDebrief = storage.loadLastDebrief()
        _uiState.update {
            it.copy(
                currentScreen = if (savedKey.isBlank()) AppScreen.API_SETUP else AppScreen.HOME,
                settings = settings,
                maskedApiKey = redactApiKey(savedKey),
                placementProfile = placement,
                lastDebrief = lastDebrief,
                captionsVisible = settings.showTranscriptByDefault
            )
        }
    }

    fun getLiveMicLevel(): Float = audioEngine.getMicLevel()
    fun getLiveAiLevel(): Float = audioEngine.getAiLevel()

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    // -----------------------------------------------------------------------
    // API Setup & Key Management
    // -----------------------------------------------------------------------
    fun saveApiKeyAndContinue(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            showToast("Please paste your API key first")
            return
        }
        storage.setApiKey(clean)
        _uiState.update {
            it.copy(
                maskedApiKey = redactApiKey(clean),
                currentScreen = AppScreen.PLACEMENT,
                placementOpenedFromSettings = false,
                placementStage = 0,
                threadState = ThreadVisualState.IDLE
            )
        }
        showToast("Key saved encrypted locally")
    }

    fun updateApiKeyInSettings(rawKey: String) {
        val clean = rawKey.trim()
        if (clean.isEmpty()) return
        storage.setApiKey(clean)
        _uiState.update { it.copy(maskedApiKey = redactApiKey(clean)) }
        showToast("API key updated")
    }

    fun removeApiKey() {
        stopLiveSessionResources()
        storage.removeApiKey()
        _uiState.update {
            it.copy(
                maskedApiKey = "(not set)",
                currentScreen = AppScreen.API_SETUP
            )
        }
        showToast("API key removed")
    }

    // -----------------------------------------------------------------------
    // Settings Updates
    // -----------------------------------------------------------------------
    fun setTheme(theme: SurfaceTheme) = updateSettings { it.copy(theme = theme) }
    fun setAccent(accent: AccentKey) = updateSettings { it.copy(accent = accent) }
    fun setAiVoice(voice: String) {
        updateSettings { it.copy(aiVoice = voice.trim()) }
        showToast("Voice saved: ${voice.trim()}")
    }
    fun setShowTranscriptDefault(enabled: Boolean) = updateSettings { it.copy(showTranscriptByDefault = enabled) }
    fun setRouteMode(activity: Activity?, mode: AudioRouteMode) {
        updateSettings { it.copy(routeMode = mode) }
        audioEngine.switchRouteMode(activity, mode)
    }
    fun setOutputGain(gain: Float) {
        val clamped = gain.coerceIn(1.0f, 2.5f)
        updateSettings { it.copy(outputGain = clamped) }
        audioEngine.updateGain(clamped)
    }
    fun setAudioFx(aec: Boolean? = null, ns: Boolean? = null, agc: Boolean? = null) {
        updateSettings { s ->
            val next = s.copy(
                aecEnabled = aec ?: s.aecEnabled,
                nsEnabled = ns ?: s.nsEnabled,
                agcEnabled = agc ?: s.agcEnabled
            )
            audioEngine.updateFx(next.aecEnabled, next.nsEnabled, next.agcEnabled)
            next
        }
    }
    fun setPrimaryEvalModel(modelId: String) = updateSettings { it.copy(primaryEvalModelId = modelId.trim()) }
    fun setFallbackEvalModel(modelId: String) = updateSettings { it.copy(fallbackEvalModelId = modelId.trim()) }
    fun setIncludeAudioInDebrief(enabled: Boolean) = updateSettings { it.copy(includeAudioInDebrief = enabled) }
    fun setShowLiveDiagnostics(enabled: Boolean) = updateSettings { it.copy(showLiveDiagnostics = enabled) }

    private fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val next = transform(_uiState.value.settings)
        storage.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun fetchAvailableModels() {
        val key = storage.getApiKey()
        if (key.isBlank()) {
            _uiState.update { it.copy(modelsError = "API key not set") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(modelsLoading = true, modelsError = null) }
            evalPipeline.fetchAvailableModels(key)
                .onSuccess { list ->
                    _uiState.update { it.copy(modelsLoading = false, availableModels = list) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(modelsLoading = false, modelsError = err.message) }
                }
        }
    }

    fun testEvalModel(modelId: String) {
        val key = storage.getApiKey()
        if (key.isBlank()) return
        viewModelScope.launch {
            val res = evalPipeline.testModel(key, modelId)
            _uiState.update { it.copy(testModelResult = res) }
        }
    }

    fun clearLocalData() {
        storage.clearLocalData()
        _uiState.update {
            it.copy(
                placementProfile = null,
                lastDebrief = null
            )
        }
        showToast("Local data cleared")
    }

    // -----------------------------------------------------------------------
    // Navigation Actions
    // -----------------------------------------------------------------------
    fun openSettings() {
        _uiState.update { it.copy(currentScreen = AppScreen.SETTINGS) }
    }

    fun navigateHome() {
        cancelEvalJobs()
        stopLiveSessionResources()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.HOME,
                showEndSessionDialog = false,
                showSkipPlacementDialog = false
            )
        }
    }

    fun openPlacement(fromSettings: Boolean) {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.PLACEMENT,
                placementOpenedFromSettings = fromSettings,
                placementStage = 0,
                threadState = ThreadVisualState.IDLE
            )
        }
    }

    fun openLastDebrief() {
        val last = _uiState.value.lastDebrief ?: return
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.DEBRIEF,
                debriefSummaryChip = "${last.modeLabel} · ${formatDurationShort(last.durationSec)}",
                debriefPane = DebriefPaneState.Loaded(last)
            )
        }
    }

    fun selectMode(mode: PracticeMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun setTopicInput(value: String) {
        _uiState.update { it.copy(topicInput = value) }
    }

    fun pickSampleTopic() {
        val topic = SAMPLE_TOPICS[topicCycleIndex % SAMPLE_TOPICS.size]
        topicCycleIndex++
        _uiState.update { it.copy(topicInput = topic) }
    }

    // -----------------------------------------------------------------------
    // Placement Flow
    // -----------------------------------------------------------------------
    fun advancePlacement(activity: Activity?) {
        val cur = _uiState.value.placementStage
        if (cur == 0) {
            _uiState.update { it.copy(placementStage = 1) }
            startLiveSession(
                activity = activity,
                systemInstruction = buildPlacementSystemPrompt(),
                openingTrigger = "Begin the Quick Check placement interview warmly with Stage 1.",
                navigateToLive = false
            )
        } else if (cur == 1) {
            _uiState.update { it.copy(placementStage = 2) }
        } else {
            stopLiveSessionResources()
            val transcript = sessionTranscript.toString().ifBlank { "Short warm-up check completed." }
            viewModelScope.launch {
                val res = evalPipeline.evaluatePlacement(
                    apiKey = storage.getApiKey(),
                    transcript = transcript,
                    primaryModelId = _uiState.value.settings.primaryEvalModelId,
                    fallbackModelId = _uiState.value.settings.fallbackEvalModelId,
                    onStageUpdate = {}
                )
                val profile = when (res) {
                    is EvalOutcome.Success -> res.value
                    is EvalOutcome.Failure -> PlacementProfile(
                        speakingLevel = "B1",
                        ideasDepth = "B2+",
                        primaryFocus = "Connect longer thoughts with fewer pauses"
                    )
                }
                storage.savePlacement(profile)
                _uiState.update {
                    it.copy(
                        placementProfile = profile,
                        placementStage = 3,
                        threadState = ThreadVisualState.IDLE
                    )
                }
            }
        }
    }

    fun skipPlacementToHome() {
        stopLiveSessionResources()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.HOME,
                showSkipPlacementDialog = false,
                threadState = ThreadVisualState.IDLE
            )
        }
        showToast("Skipped — level set to Unrated")
    }

    fun enterYouTalkFromPlacement() {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.HOME,
                placementOpenedFromSettings = false
            )
        }
        val p = _uiState.value.placementProfile
        if (p != null) {
            showToast("Baseline saved · ${p.speakingLevel} / ${p.ideasDepth}")
        }
    }

    fun handlePlacementBack() {
        if (_uiState.value.placementOpenedFromSettings) {
            stopLiveSessionResources()
            _uiState.update { it.copy(currentScreen = AppScreen.SETTINGS) }
        } else {
            _uiState.update { it.copy(showSkipPlacementDialog = true) }
        }
    }

    fun dismissSkipPlacementDialog() {
        _uiState.update { it.copy(showSkipPlacementDialog = false) }
    }

    // -----------------------------------------------------------------------
    // Live Room Flow
    // -----------------------------------------------------------------------
    fun startSpeakingSession(activity: Activity?) {
        val state = _uiState.value
        val resolvedTopic = state.topicInput.trim().ifEmpty { state.selectedMode.defaultTopic }
        _uiState.update {
            it.copy(
                activeTopic = resolvedTopic,
                currentScreen = AppScreen.LIVE_ROOM,
                isMuted = false,
                hintVisible = false,
                captionsVisible = state.settings.showTranscriptByDefault,
                drillRound = 0,
                drillRemainingSec = 240,
                lastCaptionSpeaker = "YouTalk",
                lastCaptionText = "Starting conversation on $resolvedTopic..."
            )
        }
        if (state.selectedMode == PracticeMode.DRILL) {
            startDrillTimer()
        }
        startLiveSession(
            activity = activity,
            systemInstruction = buildSessionSystemPrompt(state.selectedMode, resolvedTopic, state.placementProfile),
            openingTrigger = "Start the session now by speaking first with one brief, natural opening question about: $resolvedTopic",
            navigateToLive = true
        )
    }

    private fun startLiveSession(
        activity: Activity?,
        systemInstruction: String,
        openingTrigger: String,
        navigateToLive: Boolean
    ) {
        sessionTranscript.clear()
        liveStartedAtMs = System.currentTimeMillis()
        pendingOpeningTrigger = openingTrigger
        val settings = _uiState.value.settings
        _uiState.update { it.copy(threadState = ThreadVisualState.CONNECTING) }
        audioEngine.start(
            activity = activity,
            routeMode = settings.routeMode,
            gain = settings.outputGain,
            aec = settings.aecEnabled,
            ns = settings.nsEnabled,
            agc = settings.agcEnabled
        )
        startDiagnosticsPolling()
        liveClient.connect(
            apiKey = storage.getApiKey(),
            voiceName = settings.aiVoice,
            systemInstruction = systemInstruction
        )
    }

    private var pendingOpeningTrigger: String = ""

    override fun onStateChanged(wsState: String, closeCode: String?) {
        wsStateStr = wsState
        if (closeCode != null) wsCloseCodeStr = closeCode
        when (wsState) {
            "CONNECTING" -> _uiState.update { it.copy(threadState = ThreadVisualState.CONNECTING) }
            "SETUP" -> _uiState.update { it.copy(threadState = ThreadVisualState.STARTING) }
            "ERROR" -> _uiState.update { it.copy(threadState = ThreadVisualState.RECONNECTING) }
        }
    }

    override fun onSetupComplete() {
        _uiState.update { it.copy(threadState = ThreadVisualState.SPEAKING) }
        if (pendingOpeningTrigger.isNotBlank()) {
            liveClient.sendSpeakFirstPrompt(pendingOpeningTrigger)
            pendingOpeningTrigger = ""
        }
    }

    override fun onAiAudioChunk(pcm24kMono: ByteArray) {
        audioEngine.enqueueAiPcm(pcm24kMono)
        _uiState.update {
            if (it.isMuted) it else it.copy(threadState = ThreadVisualState.SPEAKING)
        }
    }

    override fun onTranscript(speaker: String, text: String) {
        sessionTranscript.append(speaker).append(": ").append(text).append('\n')
        _uiState.update {
            it.copy(lastCaptionSpeaker = speaker, lastCaptionText = text)
        }
    }

    override fun onInterrupted() {
        audioEngine.flushPlayback()
        _uiState.update {
            it.copy(threadState = if (it.isMuted) ThreadVisualState.MUTED else ThreadVisualState.LISTENING)
        }
    }

    override fun onError(message: String) {
        showToast(message)
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        audioEngine.setMuted(next)
        _uiState.update {
            it.copy(
                isMuted = next,
                threadState = if (next) ThreadVisualState.MUTED else ThreadVisualState.LISTENING
            )
        }
    }

    fun toggleCaptions() {
        _uiState.update {
            val open = !it.captionsVisible
            it.copy(captionsVisible = open, hintVisible = if (open) false else it.hintVisible)
        }
    }

    fun toggleHint() {
        _uiState.update {
            val open = !it.hintVisible
            val phrase = HINT_STARTERS[hintCycleIndex % HINT_STARTERS.size]
            if (open) hintCycleIndex++
            it.copy(
                hintVisible = open,
                captionsVisible = if (open) false else it.captionsVisible,
                hintEyebrow = "Natural Phrase",
                hintText = phrase
            )
        }
    }

    fun dismissHint() {
        _uiState.update { it.copy(hintVisible = false) }
    }

    fun nextDrillRound() {
        val nextRound = (_uiState.value.drillRound + 1) % 3
        val total = DRILL_TOTALS[nextRound]
        _uiState.update { it.copy(drillRound = nextRound, drillRemainingSec = total) }
        showToast("Switched to Round ${nextRound + 1} of 3")
    }

    private fun startDrillTimer() {
        drillTimerJob?.cancel()
        drillTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val s = _uiState.value
                if (s.isMuted || s.currentScreen != AppScreen.LIVE_ROOM) continue
                if (s.drillRemainingSec > 0) {
                    _uiState.update { it.copy(drillRemainingSec = it.drillRemainingSec - 1) }
                }
            }
        }
    }

    fun requestEndSessionDialog() {
        _uiState.update { it.copy(showEndSessionDialog = true) }
    }

    fun dismissEndSessionDialog() {
        _uiState.update { it.copy(showEndSessionDialog = false) }
    }

    fun endLiveAndDebrief() {
        val state = _uiState.value
        val elapsedSec = ((System.currentTimeMillis() - liveStartedAtMs) / 1000L).toInt().coerceAtLeast(0)
        stopLiveSessionResources()
        val transcript = sessionTranscript.toString().trim()
        storage.saveLastTranscript(transcript, state.selectedMode, state.activeTopic, elapsedSec)

        val chip = "${state.selectedMode.label} · ${formatDurationShort(elapsedSec)}"
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.DEBRIEF,
                showEndSessionDialog = false,
                debriefSummaryChip = chip
            )
        }
        if (elapsedSec < 5) {
            _uiState.update { it.copy(debriefPane = DebriefPaneState.ShortSession) }
            return
        }
        runDebriefEvaluation(forceTranscriptOnly = !state.settings.includeAudioInDebrief)
    }

    fun retryDebrief(forceTranscriptOnly: Boolean) {
        runDebriefEvaluation(forceTranscriptOnly = forceTranscriptOnly)
    }

    fun cancelDebriefAndGoHome() {
        cancelEvalJobs()
        _uiState.update { it.copy(currentScreen = AppScreen.HOME) }
    }

    fun practiceAgain(activity: Activity?, nextPrompt: String?) {
        val nextTopic = nextPrompt?.takeIf { it.isNotBlank() } ?: _uiState.value.activeTopic
        _uiState.update { it.copy(topicInput = nextTopic, selectedMode = PracticeMode.DEEP) }
        startSpeakingSession(activity)
    }

    private fun runDebriefEvaluation(forceTranscriptOnly: Boolean) {
        cancelEvalJobs()
        val persisted = storage.loadLastTranscript()
        val transcript = persisted?.transcript.orEmpty().ifBlank { sessionTranscript.toString() }
        val modeLabel = persisted?.mode?.label ?: _uiState.value.selectedMode.label
        val durationSec = persisted?.durationSec ?: 0
        val settings = _uiState.value.settings
        val includeAudio = if (forceTranscriptOnly) false else settings.includeAudioInDebrief

        _uiState.update { it.copy(debriefPane = DebriefPaneState.Loading("Preparing payload", 0)) }
        evalTickerJob = viewModelScope.launch {
            var sec = 0
            while (true) {
                delay(1000L)
                sec++
                _uiState.update { st ->
                    val pane = st.debriefPane
                    if (pane is DebriefPaneState.Loading) {
                        st.copy(debriefPane = pane.copy(elapsedSec = sec))
                    } else st
                }
            }
        }
        evalJob = viewModelScope.launch {
            val outcome = evalPipeline.evaluateDebrief(
                apiKey = storage.getApiKey(),
                transcript = transcript,
                modeLabel = modeLabel,
                durationSec = durationSec,
                primaryModelId = settings.primaryEvalModelId,
                fallbackModelId = settings.fallbackEvalModelId,
                includeAudio = includeAudio,
                onStageUpdate = { stage ->
                    _uiState.update { st ->
                        val pane = st.debriefPane
                        if (pane is DebriefPaneState.Loading) {
                            st.copy(debriefPane = pane.copy(stageText = stage))
                        } else st
                    }
                }
            )
            evalTickerJob?.cancel()
            when (outcome) {
                is EvalOutcome.Success -> {
                    storage.saveLastDebrief(outcome.value)
                    storage.clearLastTranscript()
                    _uiState.update {
                        it.copy(
                            lastDebrief = outcome.value,
                            debriefPane = DebriefPaneState.Loaded(outcome.value),
                            diagnostics = it.diagnostics.copy(
                                lastEvalHttp = outcome.httpCode.toString(),
                                lastEvalMs = outcome.elapsedMs,
                                lastEvalModel = outcome.modelUsed,
                                lastEvalAttempts = outcome.attempts
                            )
                        )
                    }
                }
                is EvalOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            debriefPane = DebriefPaneState.Error(outcome.failure),
                            diagnostics = it.diagnostics.copy(
                                lastEvalHttp = outcome.failure.httpCode?.toString() ?: "ERR",
                                lastEvalModel = outcome.failure.modelId,
                                lastEvalAttempts = outcome.failure.attempts.size
                            )
                        )
                    }
                }
            }
        }
    }

    private fun cancelEvalJobs() {
        evalJob?.cancel()
        evalTickerJob?.cancel()
        evalJob = null
        evalTickerJob = null
    }

    private fun startDiagnosticsPolling() {
        diagPollJob?.cancel()
        diagPollJob = viewModelScope.launch {
            while (true) {
                val t = audioEngine.snapshotTelemetry()
                val s = _uiState.value.settings
                _uiState.update {
                    it.copy(
                        diagnostics = it.diagnostics.copy(
                            primaryEvalModelId = s.primaryEvalModelId,
                            fallbackEvalModelId = s.fallbackEvalModelId,
                            routeName = t.routeLabel,
                            audioMode = t.audioMode,
                            isSpeakerphoneOn = t.isSpeakerphoneOn,
                            isBluetoothScoOn = t.isBluetoothScoOn,
                            scoState = t.scoState,
                            volumeText = t.volumeText,
                            aecOn = t.aecActive,
                            nsOn = t.nsActive,
                            agcOn = t.agcActive,
                            routeMode = s.routeMode,
                            outputGain = s.outputGain,
                            micRms = t.micRms,
                            micDb = t.micDb,
                            aiRms = t.aiRms,
                            aiDb = t.aiDb,
                            wsState = wsStateStr,
                            wsCloseCode = wsCloseCodeStr,
                            queueMs = t.queueMs,
                            underrunCount = t.underrunCount,
                            micFramesSent = t.micFramesSent
                        )
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopLiveSessionResources() {
        drillTimerJob?.cancel()
        diagPollJob?.cancel()
        liveClient.disconnect()
        audioEngine.stop()
    }

    override fun onCleared() {
        cancelEvalJobs()
        stopLiveSessionResources()
        super.onCleared()
    }

    private fun formatDurationShort(sec: Int): String = if (sec < 60) "${sec}s" else "${sec / 60}m"

    private fun buildPlacementSystemPrompt(): String = """
        You are YouTalk conducting a friendly, low-pressure 3-stage Quick Check placement interview.
        Assess active speaking level separately from ideas & vocabulary depth.
        Ask one short natural question at a time and let the learner speak >=70%.
        Zero scores, zero lecturing, zero filler praise.
    """.trimIndent()

    private fun buildSessionSystemPrompt(
        mode: PracticeMode,
        topic: String,
        profile: PlacementProfile?
    ): String {
        val levelNote = profile?.let { "User speaking baseline: ${it.speakingLevel}; ideas depth: ${it.ideasDepth}." }.orEmpty()
        val modeNote = when (mode) {
            PracticeMode.FREE -> "Relaxed natural conversation. Reply in 1-2 short sentences + 1 open follow-up question. Zero live grammar corrections unless asked."
            PracticeMode.DRILL -> "4/3/2 Fluency Drill across 3 rounds (4:00, 3:00, 2:00). Stay minimal while user speaks; offer only brief supportive nudges on long silence."
            PracticeMode.DEEP -> "Deep Topic exploration: probe reasons, trade-offs, and one gentle counter-argument calibrated to the user's active speaking level."
        }
        return "You are YouTalk (Swain's Output Hypothesis). User speaks >=70%. Topic: $topic. $levelNote $modeNote"
    }

    companion object {
        val DRILL_TOTALS = listOf(240, 180, 120)
    }
}
