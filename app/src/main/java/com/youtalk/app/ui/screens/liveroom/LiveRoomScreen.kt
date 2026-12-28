package com.youtalk.app.ui.screens.liveroom

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youtalk.app.AppContainer
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.core.drill.DrillState
import com.youtalk.app.core.drill.DrillTimer
import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.network.LiveEvent
import com.youtalk.app.network.LiveSessionConfig
import com.youtalk.app.network.LiveStatus
import com.youtalk.app.session.LiveSessionController
import com.youtalk.app.session.PendingSession
import com.youtalk.app.session.PendingSessionStore
import com.youtalk.app.session.SessionDraft
import androidx.compose.foundation.shape.CircleShape
import com.youtalk.app.ui.theme.YouTalkType
import androidx.compose.foundation.clickable
import com.youtalk.app.ui.components.MorphingThreadVisualizer
import com.youtalk.app.ui.components.ConnectionDot
import com.youtalk.app.ui.components.DockButton
import com.youtalk.app.ui.components.OrbMode
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SecondaryPill
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.TabularNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class LiveRoomViewModel(
    private val container: AppContainer,
    appContext: Context,
    private val mode: String,
    private val topic: String
) : ViewModel() {

    private val controller = LiveSessionController(appContext, container.liveClient, viewModelScope)

    /** Routing state for the diagnostics overlay. */
    val routeState = controller.routeState
    val playbackBufferedMs: Int get() = controller.playbackBufferedMs()
    val playbackUnderruns: Int get() = controller.playbackUnderruns()
    private val drillTimer = DrillTimer(GeminiConfig.DRILL_ROUND_MS)

    var status by mutableStateOf(LiveStatus.IDLE)
        private set
    var muted by mutableStateOf(false)
    var tooShort by mutableStateOf(false)
    var confirmEnd by mutableStateOf(false)
    var transcriptVisible by mutableStateOf(false)
        private set
    var drillState by mutableStateOf(DrillState())
        private set
    var elapsedSeconds by mutableStateOf(0)
        private set
    var hintVisible by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var ending by mutableStateOf(false)
        private set
    var diagnostics by mutableStateOf<com.youtalk.app.network.LiveDiagnostics?>(null)
        private set
    var modelSpeaking by mutableStateOf(false)
        private set
    var awaitingGreeting by mutableStateOf(false)
        private set
    var reconnectAttempt by mutableStateOf(0)
        private set
    var hintBusy by mutableStateOf(false)
        private set
    var activeTopic by mutableStateOf("")
        private set
    var roundFlash by mutableStateOf(0)
        private set
    private var lastRoundIndex = 0
    private var speakingJob: kotlinx.coroutines.Job? = null
    val transcriptLines: SnapshotStateList<String> = mutableStateListOf()
    val micLevel = controller.micLevel
    val playbackLevel = controller.playbackLevel

    val isDrill: Boolean get() = mode == "DRILL"

    init {
        viewModelScope.launch {
            controller.status.collectLatest { status = it }
        }
        viewModelScope.launch {
            controller.awaitingGreeting.collectLatest { awaitingGreeting = it }
        }
        viewModelScope.launch {
            controller.events.collectLatest { event ->
                when (event) {
                    is LiveEvent.Audio -> markSpeaking()
                    is LiveEvent.InputTranscript -> transcriptLines.add("You · ${event.text.trim()}")
                    is LiveEvent.OutputTranscript -> transcriptLines.add("YouTalk · ${event.text.trim()}")
                    is LiveEvent.Failed -> diagnostics = event.diagnostics
                    LiveEvent.TurnComplete, LiveEvent.Interrupted -> modelSpeaking = false
                    is LiveEvent.Reconnecting -> reconnectAttempt = event.attempt
                    is LiveEvent.InactivityPaused -> error = "Paused after a quiet spell. Tap Resume."
                    else -> Unit
                }
            }
        }
    }

    fun start(defaultShowTranscript: Boolean) {
        transcriptVisible = defaultShowTranscript
        error = null
        viewModelScope.launch {
            val prefs = container.prefs.current()
            val key = container.prefs.apiKey()
            if (key.isNullOrBlank()) {
                error = "No API key saved. Add one in Settings."
                return@launch
            }
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            val effectiveTopic = com.youtalk.app.core.session.SessionOpeners.resolveTopic(mode, topic)
            activeTopic = effectiveTopic
            val systemPrompt = when (mode) {
                "DRILL" -> Prompts.drill(profile, effectiveTopic, 0)
                "DEEP_TOPIC" -> Prompts.deepTopic(profile, effectiveTopic)
                else -> Prompts.freeTalk(profile, effectiveTopic)
            }
            val config = LiveSessionConfig(
                apiKey = key,
                systemPrompt = systemPrompt,
                voice = prefs.voice,
                languageCode = prefs.languageCode,
                thinkingLevel = if (mode == "DEEP_TOPIC") "MEDIUM" else null
            )
            val opener = com.youtalk.app.core.session.SessionOpeners.forMode(
                mode = mode,
                topic = effectiveTopic,
                ideasDepth = profile.ideasDepth
            )
            val started = controller.start(config, opener)
            if (!started) {
                error = "Couldn't start the microphone. Check the permission and try again."
                return@launch
            }
            if (isDrill) {
                drillTimer.start()
                drillState = drillTimer.state
                controller.sendContext(Prompts.contextDrillRound(0, effectiveTopic))
                viewModelScope.launch { runDrill(effectiveTopic) }
            }
            viewModelScope.launch {
                while (true) {
                    delay(1_000)
                    elapsedSeconds += 1
                }
            }
        }
    }

    private suspend fun runDrill(topic: String) {
        while (!drillTimer.isFinished) {
            delay(250)
            val state = drillTimer.tick(250)
            drillState = state
            if (state.roundIndex != lastRoundIndex) {
                lastRoundIndex = state.roundIndex
                roundFlash += 1
            }
            if (drillTimer.roundChanged && state.round != com.youtalk.app.core.drill.DrillRound.DONE) {
                controller.sendContext(Prompts.contextDrillRound(state.roundIndex, activeTopic))
            }
        }
    }

    private fun markSpeaking() {
        modelSpeaking = true
        speakingJob?.cancel()
        speakingJob = viewModelScope.launch {
            delay(700)
            modelSpeaking = false
        }
    }

    fun toggleMute() {
        muted = !muted
        controller.setMuted(muted)
        if (isDrill) {
            if (muted) drillTimer.pause() else drillTimer.resume()
            drillState = drillTimer.state
        }
    }

    fun toggleTranscript() {
        transcriptVisible = !transcriptVisible
    }

    fun requestHint() {
        if (hintBusy) return
        hintBusy = true
        viewModelScope.launch {
            val prefs = container.prefs.current()
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            controller.sendContext(Prompts.hint(profile))
            hintVisible = true
            hintBusy = false
            delay(3_500)
            hintVisible = false
        }
    }

    fun resumeAfterInactivity() {
        controller.resumeAfterInactivity()
        error = null
    }

    fun retryConnection() {
        diagnostics = null
        error = null
        controller.retryFreshSession()
    }

    fun end(onFinished: (Long) -> Unit) {
        if (ending) return
        ending = true
        viewModelScope.launch {
            drillTimer.stop()
            val audio = controller.stop()
            val transcript = controller.transcript()
            if (com.youtalk.app.core.session.SessionRules.isTooShortToDebrief(
                    elapsedSeconds = elapsedSeconds.toLong(),
                    transcriptChars = transcript.length,
                    hasAudio = audio != null
                )
            ) {
                ending = false
                tooShort = true
                return@launch
            }
            PendingSessionStore.pending = PendingSession(
                mode = mode,
                topic = topic,
                durationSeconds = elapsedSeconds,
                audioFile = audio,
                transcript = transcript
            )
            onFinished(-1L)
        }
    }

    fun abort() {
        controller.abort()
    }

    override fun onCleared() {
        controller.abort()
        super.onCleared()
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun LiveRoomScreen(
    container: AppContainer,
    mode: String,
    onFinished: (Long) -> Unit,
    onAbort: () -> Unit,
    onPracticeAgain: () -> Unit = {},
    preview: Boolean = false,
    showDiagnostics: Boolean = false
) {
    val colors = LocalYouTalkColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val topic = SessionDraft.topic
    val viewModel: LiveRoomViewModel = viewModel(
        factory = viewModelFactory {
            initializer { LiveRoomViewModel(container, context.applicationContext, mode, topic) }
        }
    )
    var started by remember { mutableStateOf(false) }
    var showTranscript by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && !started) {
            started = true
            viewModel.start(showTranscript)
        }
    }

    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(Unit) {
        showTranscript = container.prefs.current().showTranscriptDefault
        if (preview) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            started = true
            viewModel.start(showTranscript)
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.abort() }
    }

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(viewModel.roundFlash) {
        if (viewModel.roundFlash > 0) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        }
    }

    androidx.activity.compose.BackHandler(enabled = !viewModel.tooShort) {
        if (viewModel.ending) Unit else viewModel.confirmEnd = true
    }

    if (viewModel.confirmEnd) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.confirmEnd = false },
            title = { Text("End session?") },
            text = { Text("You can debrief right after, or keep talking.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                PrimaryPill(text = "End & Debrief", onClick = {
                    viewModel.confirmEnd = false
                    viewModel.end(onFinished)
                })
            },
            dismissButton = {
                SecondaryPill(text = "Keep talking", onClick = { viewModel.confirmEnd = false })
            }
        )
    }

    if (viewModel.tooShort) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.tooShort = false },
            title = { Text("Too short to debrief") },
            text = {
                Text(
                    "Speak for at least a few seconds and YouTalk will have something real to review.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                PrimaryPill(text = "Practice Again", onClick = {
                    viewModel.tooShort = false
                    onPracticeAgain()
                })
            },
            dismissButton = {
                SecondaryPill(text = "Back Home", onClick = {
                    viewModel.tooShort = false
                    onAbort()
                })
            }
        )
    }

    val caption = if (preview) {
        com.youtalk.app.DemoRoute.caption ?: "Listening"
    } else when {
        viewModel.status == LiveStatus.CONNECTING -> "Connecting…"
        viewModel.status == LiveStatus.RECONNECTING ->
            "Reconnecting (${viewModel.reconnectAttempt.coerceAtLeast(1)}/3)…"
        viewModel.status == LiveStatus.ERROR -> "Connection problem"
        viewModel.muted -> "Muted · Data paused"
        viewModel.awaitingGreeting -> "Starting conversation…"
        viewModel.modelSpeaking -> "Speaking"
        viewModel.status == LiveStatus.LIVE -> "Listening…"
        else -> "Connecting…"
    }

    val modeLabel = when (mode) {
        "DRILL" -> "4-3-2 Drill"
        "DEEP_TOPIC" -> "Deep Topic"
        else -> "Free Talk"
    }

    val accentColor = com.youtalk.app.core.theme.AccentColor.YELLOW
    val orbMode = if (preview) {
        when {
            com.youtalk.app.DemoRoute.caption?.startsWith("Muted") == true -> OrbMode.MUTED
            com.youtalk.app.DemoRoute.caption?.startsWith("Speaking") == true -> OrbMode.SPEAKING
            com.youtalk.app.DemoRoute.caption?.startsWith("Thinking") == true -> OrbMode.THINKING
            com.youtalk.app.DemoRoute.caption?.startsWith("Starting") == true -> OrbMode.STARTING
            com.youtalk.app.DemoRoute.caption?.startsWith("Reconnecting") == true -> OrbMode.RECONNECTING
            else -> OrbMode.LISTENING
        }
    } else when {
        viewModel.muted -> OrbMode.MUTED
        viewModel.modelSpeaking -> OrbMode.SPEAKING
        viewModel.status == LiveStatus.LIVE -> OrbMode.LISTENING
        viewModel.status == LiveStatus.RECONNECTING ||
            viewModel.status == LiveStatus.CONNECTING -> OrbMode.CONNECTING
        viewModel.status == LiveStatus.ERROR -> OrbMode.MUTED
        else -> OrbMode.IDLE
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // mode pill with a live status dot
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.pillInactive)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            // The dot reports connection state, so it is semantic:
                            // green = live, amber = reconnecting, red = error, dim = idle.
                            when {
                                preview -> when {
                                    com.youtalk.app.DemoRoute.caption?.startsWith("Muted") == true -> colors.textDim
                                    com.youtalk.app.DemoRoute.caption?.startsWith("Reconnecting") == true -> colors.amber
                                    else -> colors.success
                                }
                                viewModel.muted -> colors.textDim
                                viewModel.status == LiveStatus.LIVE -> colors.success
                                viewModel.status == LiveStatus.RECONNECTING -> colors.amber
                                viewModel.status == LiveStatus.ERROR -> colors.danger
                                else -> colors.textDim
                            }
                        )
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = modeLabel,
                    style = YouTalkType.placementHeader,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (viewModel.transcriptVisible) colors.accentSoft else colors.pillInactive)
                    .border(1.dp, colors.borderStrong, CircleShape)
                    .clickable { viewModel.toggleTranscript() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CC",
                    style = YouTalkType.microTag,
                    color = if (viewModel.transcriptVisible) colors.accentOnLight else colors.textSecondary
                )
            }
        }

        if (showDiagnostics) {
            com.youtalk.app.ui.components.DiagnosticsOverlay(
                router = viewModel.routeState.collectAsState().value,
                micLevel = viewModel.micLevel.collectAsState().value,
                aiLevel = viewModel.playbackLevel.collectAsState().value,
                socketState = viewModel.status.name,
                closeCode = 0,
                bufferedMs = viewModel.playbackBufferedMs,
                underruns = viewModel.playbackUnderruns,
                micFramesSent = 0,
                lastEval = container.debriefClient.lastEval,
                muted = viewModel.muted,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }

        // active resolved topic, muted
        val shownTopic = viewModel.activeTopic.ifBlank {
            if (preview) "A trip that did not go to plan" else ""
        }
        if (shownTopic.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = shownTopic,
                style = YouTalkType.body,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, colors.hairline, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        if (viewModel.activeTopic.isNotBlank()) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = viewModel.activeTopic,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset(y = 40.dp)
            ) {
                MorphingThreadVisualizer(
                    mode = orbMode,
                    accent = accentColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp),
                    rms = if (viewModel.modelSpeaking) viewModel.playbackLevel.value else viewModel.micLevel.value
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (viewModel.muted) colors.textSecondary else MaterialTheme.colorScheme.onBackground
                )
                if (viewModel.isDrill) {
                    Spacer(Modifier.height(14.dp))
                    com.youtalk.app.ui.components.DrillProgressBar(
                        roundIndex = viewModel.drillState.roundIndex,
                        remainingMs = viewModel.drillState.remainingMs,
                        totalMs = GeminiConfig.DRILL_ROUND_MS.getOrElse(viewModel.drillState.roundIndex) { 240_000L }
                    )
                }
                AnimatedVisibility(
                    visible = viewModel.hintVisible || viewModel.hintBusy,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(220))
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceVariant.copy(alpha = 0.7f))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (viewModel.hintBusy) "Getting a quick hint…" else "Hint sent — take it from here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = viewModel.transcriptVisible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(220))
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .padding(bottom = 10.dp)
            ) {
                items(viewModel.transcriptLines) { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
            }
        }

        viewModel.diagnostics?.let { diagnostic ->
            com.youtalk.app.ui.components.ConnectionErrorCard(
                diagnostics = diagnostic,
                onRetry = { viewModel.retryConnection() },
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        viewModel.error?.let { message ->
            Text(
                text = message,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
            if (message.contains("Paused", ignoreCase = true)) {
                SecondaryPill(
                    text = "Resume",
                    onClick = { viewModel.resumeAfterInactivity() },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockButton(
                label = if (viewModel.muted) "Unmute" else "Mute",
                onClick = { viewModel.toggleMute() },
                active = viewModel.muted
            ) {
                Icon(
                    imageVector = if (viewModel.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(21.dp)
                )
            }
            DockButton(
                label = "Hint",
                onClick = { viewModel.requestHint() },
                active = viewModel.hintVisible
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    modifier = Modifier.size(21.dp)
                )
            }
            DockButton(
                label = "End",
                onClick = { viewModel.end(onFinished) },
                danger = true
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "End session",
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
