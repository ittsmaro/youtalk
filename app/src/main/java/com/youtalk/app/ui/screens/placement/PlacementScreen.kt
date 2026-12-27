package com.youtalk.app.ui.screens.placement

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.youtalk.app.core.drill.DrillTimer
import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.data.model.PlacementResult
import com.youtalk.app.network.LiveEvent
import com.youtalk.app.network.LiveSessionConfig
import com.youtalk.app.network.LiveStatus
import com.youtalk.app.session.LiveSessionController
import com.youtalk.app.ui.components.MorphingThreadVisualizer
import com.youtalk.app.ui.components.CardLabel
import com.youtalk.app.ui.components.CenteredHint
import com.youtalk.app.ui.components.ConnectionDot
import com.youtalk.app.ui.components.OrbMode
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SecondaryPill
import com.youtalk.app.ui.components.SectionCard
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkEasing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class PlacementViewModel(
    private val container: AppContainer,
    appContext: Context
) : ViewModel() {

    private val controller = LiveSessionController(appContext, container.liveClient, viewModelScope)

    var stage by mutableStateOf(1)
        private set
    var running by mutableStateOf(false)
        private set
    var generating by mutableStateOf(false)
        private set
    var remainingMs by mutableStateOf(GeminiConfig.PLACEMENT_STAGE_ONE_MS)
        private set
    var result by mutableStateOf<PlacementResult?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var muted by mutableStateOf(false)
        private set
    var liveStatus by mutableStateOf(LiveStatus.IDLE)
        private set
    var resultNote by mutableStateOf<String?>(null)
        private set
    var diagnostics by mutableStateOf<com.youtalk.app.network.LiveDiagnostics?>(null)
        private set
    var evalFailure by mutableStateOf<String?>(null)
        private set
    var evalStage by mutableStateOf("Finalizing audio")
        private set

    val micLevel = controller.micLevel
    val playbackLevel = controller.playbackLevel

    init {
        viewModelScope.launch {
            controller.events.collectLatest { event ->
                when (event) {
                    is LiveEvent.Failed -> {
                        diagnostics = event.diagnostics
                        running = false
                        generating = false
                    }
                    is LiveEvent.InactivityPaused -> error = "Paused after a quiet spell. Tap Resume."
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            controller.status.collectLatest { liveStatus = it }
        }
    }

    fun start() {
        if (running || generating) return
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
            val config = LiveSessionConfig(
                apiKey = key,
                systemPrompt = Prompts.placement(profile, 1),
                voice = prefs.voice,
                languageCode = prefs.languageCode,
                thinkingLevel = null
            )
            val started = controller.start(
                config,
                com.youtalk.app.core.session.SessionOpeners.PLACEMENT
            )
            if (!started) {
                error = "Couldn't start the microphone. Check the permission and try again."
                return@launch
            }
            running = true
            muted = false
            stage = 1
            runStages()
        }
    }

    private suspend fun runStages() {
        val durations = listOf(
            GeminiConfig.PLACEMENT_STAGE_ONE_MS,
            GeminiConfig.PLACEMENT_STAGE_TWO_MS,
            GeminiConfig.PLACEMENT_STAGE_THREE_MS
        )
        for (index in durations.indices) {
            if (!running) return
            stage = index + 1
            if (index == 1) controller.sendContext(Prompts.CONTEXT_PLACEMENT_STAGE_2)
            if (index == 2) controller.sendContext(Prompts.CONTEXT_PLACEMENT_STAGE_3)
            var left = durations[index]
            remainingMs = left
            while (left > 0L && running) {
                delay(200)
                left -= 200
                remainingMs = left.coerceAtLeast(0L)
            }
        }
        if (running) finishCheck()
    }

    fun toggleMute() {
        muted = !muted
        controller.setMuted(muted)
    }

    fun finishCheck() {
        if (generating) return
        running = false
        generating = true
        viewModelScope.launch {
            val audio = controller.stop()
            val transcript = controller.transcript()
            val prefs = container.prefs.current()
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            val key = container.prefs.apiKey()
            evalStage = "Sending evaluation request"
            val analysed = if (key.isNullOrBlank()) {
                null
            } else {
                kotlinx.coroutines.withTimeoutOrNull(com.youtalk.app.core.session.SessionRules.EVAL_TIMEOUT_MS) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            container.debriefClient.placement(key, profile, audio, transcript)
                        }.getOrNull()
                    }
                }
            }
            runCatching { audio?.delete() }
            if (analysed != null) {
                result = analysed
                resultNote = null
                evalFailure = null
            } else {
                val client = container.debriefClient
                evalFailure = buildString {
                    append("Evaluation didn't finish · ")
                    append(if (client.lastHttpCode != 0) "HTTP ${client.lastHttpCode}" else "no response within 30 s")
                    if (client.lastError.isNotBlank()) append(" · ${client.lastError}")
                }
            }
            generating = false
        }
    }

    fun skip(onEnterApp: () -> Unit) {
        viewModelScope.launch {
            controller.abort()
            container.prefs.markPlacementSkipped()
            onEnterApp()
        }
    }

    fun accept(onEnterApp: () -> Unit) {
        val value = result ?: return
        viewModelScope.launch {
            container.prefs.savePlacement(value)
            onEnterApp()
        }
    }

    fun resumeAfterInactivity() {
        controller.resumeAfterInactivity()
        error = null
    }

    fun retryEvaluation() {
        evalFailure = null
        generating = true
        viewModelScope.launch {
            val prefs = container.prefs.current()
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            val key = container.prefs.apiKey() ?: return@launch
            val analysed = kotlinx.coroutines.withTimeoutOrNull(com.youtalk.app.core.session.SessionRules.EVAL_TIMEOUT_MS) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { container.debriefClient.placement(key, profile, null, "") }.getOrNull()
                }
            }
            if (analysed != null) {
                result = analysed
                evalFailure = null
            } else {
                evalFailure = "Evaluation still failed · try again or skip to Home"
            }
            generating = false
        }
    }

    fun retryConnection() {
        diagnostics = null
        error = null
        controller.retryFreshSession()
    }

    fun onPermissionDenied() {
        error = "YouTalk needs the microphone to hear you. Allow it in Android settings, then try again."
    }

    override fun onCleared() {
        controller.abort()
        super.onCleared()
    }
}

@Composable
fun PlacementScreen(
    container: AppContainer,
    onEnterApp: () -> Unit,
    fromSettings: Boolean = false,
    onBack: () -> Unit = {}
) {
    val colors = LocalYouTalkColors.current
    val context = LocalContext.current
    val viewModel: PlacementViewModel = viewModel(
        factory = viewModelFactory {
            initializer { PlacementViewModel(container, context.applicationContext) }
        }
    )

    var confirmSkip by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler {
        if (fromSettings) onBack() else confirmSkip = true
    }
    if (confirmSkip) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmSkip = false },
            title = { Text("Skip placement?") },
            text = { Text("The check sets your level and ideas depth. You can retake it from Settings later.") },
            confirmButton = {
                PrimaryPill(text = "Continue check", onClick = { confirmSkip = false })
            },
            dismissButton = {
                SecondaryPill(text = "Skip to Home", onClick = {
                    confirmSkip = false
                    onEnterApp()
                })
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.start() else viewModel.onPermissionDenied()
    }

    fun ensurePermissionThenStart() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.start() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val stageLabel = when (viewModel.stage) {
        1 -> "Warm-up"
        2 -> "Story & Opinion"
        else -> "Deep Challenge"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Quick Check",
                style = com.youtalk.app.ui.theme.YouTalkType.placementHeader,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in 1..3) {
                    val active = index == viewModel.stage
                    val done = index < viewModel.stage
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 22.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> colors.accent
                                    done -> colors.accent.copy(alpha = 0.42f)
                                    else -> colors.borderStrong
                                }
                            )
                    )
                }
            }
            Text(
                text = "Skip",
                style = com.youtalk.app.ui.theme.YouTalkType.secondaryButton,
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { viewModel.skip(onEnterApp) }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.pillInactive)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (viewModel.result == null) {
                            "Stage ${viewModel.stage} of 3 · $stageLabel"
                        } else "Your starting point",
                        style = com.youtalk.app.ui.theme.YouTalkType.cardLabel,
                        color = if (viewModel.result == null) colors.accentOnLight else colors.textSecondary
                    )
                }
                Spacer(Modifier.height(14.dp))
                MorphingThreadVisualizer(
                    mode = when {
                        viewModel.result != null -> OrbMode.IDLE
                        viewModel.running -> OrbMode.LISTENING
                        viewModel.generating -> OrbMode.THINKING
                        viewModel.diagnostics != null -> OrbMode.CONNECTING
                        else -> OrbMode.IDLE
                    },
                    accent = com.youtalk.app.core.theme.AccentColor.YELLOW,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp),
                    rms = viewModel.micLevel.value
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = when {
                        viewModel.result != null -> ""
                        viewModel.running -> "Listening"
                        viewModel.generating -> "Thinking"
                        else -> "Ready when you are"
                    },
                    style = com.youtalk.app.ui.theme.YouTalkType.body,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        viewModel.result != null -> "Your baseline is set"
                        viewModel.stage == 1 -> "“Walk me through what a relaxing evening looks like for you.”"
                        viewModel.stage == 2 -> "“Tell me about a small decision that turned out better than you expected.”"
                        else -> "“Some say social media brings us closer; others say lonelier. Where do you stand?”"
                    },
                    style = if (viewModel.result != null) com.youtalk.app.ui.theme.YouTalkType.screenTitle
                    else com.youtalk.app.ui.theme.YouTalkType.placementCue,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                if (viewModel.result == null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Speak naturally for about a minute. No grammar tricks — just a real chat.",
                        style = com.youtalk.app.ui.theme.YouTalkType.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (viewModel.running) {
                    ConnectionDot(
                        label = when (viewModel.liveStatus) {
                            LiveStatus.LIVE -> "Live · ${DrillTimer.format(viewModel.remainingMs)} left"
                            LiveStatus.RECONNECTING -> "Reconnecting"
                            LiveStatus.PAUSED -> "Paused"
                            else -> "Connecting"
                        },
                        active = viewModel.liveStatus == LiveStatus.LIVE
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = viewModel.result != null,
            enter = fadeIn(tween(320, easing = YouTalkEasing)) +
                slideInVertically(tween(320, easing = YouTalkEasing)) { it / 8 }
        ) {
            Column {
                val result = viewModel.result
                if (result != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("SPEAKING LEVEL", result.speakingLevel, Modifier.weight(1f))
                        MetricCard("IDEAS & VOCAB", result.ideasDepth, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, colors.hairline, RoundedCornerShape(22.dp))
                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(colors.accent)
                        )
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "PRIMARY FOCUS",
                                style = com.youtalk.app.ui.theme.YouTalkType.cardLabel,
                                color = colors.textSecondary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = result.primaryFocus,
                                style = com.youtalk.app.ui.theme.YouTalkType.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            viewModel.resultNote?.let { note ->
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = note,
                                    style = com.youtalk.app.ui.theme.YouTalkType.body,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryPill(
                        text = "Enter YouTalk",
                        onClick = { viewModel.accept(onEnterApp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (viewModel.result == null) {
            when {
                viewModel.generating -> CenteredHint("Listening back to your check…")
                viewModel.running -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SecondaryPill(
                        text = if (viewModel.muted) "Unmute" else "Mute",
                        onClick = { viewModel.toggleMute() },
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryPill(
                        text = "Finish",
                        onClick = { viewModel.finishCheck() },
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> PrimaryPill(
                    text = if (viewModel.error != null) "Try again" else "Start Check",
                    onClick = { ensurePermissionThenStart() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            viewModel.evalFailure?.let { message ->
                Spacer(Modifier.height(12.dp))
                SectionCard {
                    CardLabel(text = "Evaluation error")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryPill(
                            text = "Retry",
                            onClick = { viewModel.retryEvaluation() },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryPill(
                            text = "Skip to Home",
                            onClick = { viewModel.skip(onEnterApp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            viewModel.diagnostics?.let { diagnostic ->
                Spacer(Modifier.height(12.dp))
                com.youtalk.app.ui.components.ConnectionErrorCard(
                    diagnostics = diagnostic,
                    onRetry = { viewModel.retryConnection() }
                )
            }
            viewModel.error?.let { message ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                if (message.contains("Paused", ignoreCase = true)) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryPill(
                        text = "Resume",
                        onClick = { viewModel.resumeAfterInactivity() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ResultRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalYouTalkColors.current.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = LocalYouTalkColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, colors.hairline, RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Text(
            text = label,
            style = com.youtalk.app.ui.theme.YouTalkType.cardLabel,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = com.youtalk.app.ui.theme.YouTalkType.metricValue,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
