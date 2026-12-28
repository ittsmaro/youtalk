package com.youtalk.app.ui.screens.debrief

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youtalk.app.AppContainer
import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.data.local.DebriefEntity
import com.youtalk.app.data.model.Correction
import com.youtalk.app.data.model.VocabUpgrade
import com.youtalk.app.network.Redactor
import com.youtalk.app.session.PendingSession
import com.youtalk.app.session.PendingSessionStore
import com.youtalk.app.ui.components.MorphingThreadVisualizer
import com.youtalk.app.ui.components.CardLabel
import com.youtalk.app.ui.components.CenteredHint
import com.youtalk.app.ui.components.OrbMode
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SecondaryPill
import com.youtalk.app.ui.components.SectionCard
import com.youtalk.app.ui.components.StaggeredReveal
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.TabularNumbers
import com.youtalk.app.ui.theme.YouTalkType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class DebriefStage(val label: String) {
    FINALIZING("Finalizing audio"),
    REQUEST("Sending request"),
    WAITING("Waiting for response"),
    READING("Reading body"),
    PARSING("Parsing JSON"),
    SAVING("Saving to database"),
    DONE("Done")
}

data class DebriefFailure(
    val stage: DebriefStage,
    val httpCode: Int = 0,
    val httpBody: String = "",
    val exception: String = "",
    val diagnostic: String = ""
) {
    fun headline(): String = when {
        httpCode != 0 -> "${stage.label} · HTTP $httpCode"
        exception.isNotBlank() -> "${stage.label} · $exception"
        else -> "${stage.label} · no response from Gemini"
    }

    fun render(): String = buildString {
        appendLine("YouTalk debrief diagnostic")
        appendLine("Stage: ${stage.label}")
        if (httpCode != 0) appendLine("HTTP: $httpCode")
        if (httpBody.isNotBlank()) appendLine("Body: $httpBody")
        if (exception.isNotBlank()) appendLine("Exception: $exception")
        if (diagnostic.isNotBlank()) { appendLine(); append(diagnostic) }
    }
}

class DebriefViewModel(
    private val container: AppContainer,
    private val debriefId: Long
) : ViewModel() {

    var loading by mutableStateOf(true)
        private set
    var failure by mutableStateOf<DebriefFailure?>(null)
        private set
    var tooShort by mutableStateOf(false)
        private set
    var stage by mutableStateOf(DebriefStage.FINALIZING)
        private set
    var elapsedSeconds by mutableStateOf(0)
        private set
    var entity by mutableStateOf<DebriefEntity?>(null)
        private set
    var corrections by mutableStateOf<List<Correction>>(emptyList())
        private set
    var vocab by mutableStateOf<List<VocabUpgrade>>(emptyList())
        private set

    private var session: PendingSession? = PendingSessionStore.take()
    private var workJob: kotlinx.coroutines.Job? = null

    /** Leaving the screen cancels the in-flight HTTP call and stops the elapsed ticker. */
    fun cancelWork() {
        workJob?.cancel()
        loading = false
    }

    init {
        if (com.youtalk.app.BuildConfig.DEBUG && com.youtalk.app.DemoRoute.debrief != null) {
            applyDemo(com.youtalk.app.DemoRoute.debrief!!)
        } else if (session != null) {
            generate()
        } else {
            loadExisting()
        }
    }

    /** Screenshot harness only: renders a pane without a key or a real session. */
    private fun applyDemo(kind: String) {
        when (kind) {
            "short" -> {
                loading = false
                tooShort = true
            }
            "error" -> {
                loading = false
                failure = DebriefFailure(
                    stage = DebriefStage.WAITING,
                    httpCode = 404,
                    exception = "HTTP 404 Model not found"
                )
            }
            "loading" -> {
                loading = true
                stage = DebriefStage.WAITING
                viewModelScope.launch {
                    while (loading) {
                        kotlinx.coroutines.delay(1_000)
                        elapsedSeconds += 1
                    }
                }
            }
            else -> {
                loading = false
                entity = DebriefEntity(
                    id = -1L,
                    mode = "FREE_TALK",
                    topic = "A trip that did not go to plan",
                    durationSeconds = 187,
                    snapshot = "You kept the story moving and stayed easy to follow. Two phrases came out more formal than they needed to be.",
                    nextPrompt = "Tell me about a time you changed your mind about something small."
                )
                corrections = listOf(
                    Correction(
                        youSaid = "I was very much tired at that moment.",
                        moreNatural = "I was pretty wiped out at that point.",
                        why = "Native speakers reach for a lighter phrase here."
                    ),
                    Correction(
                        youSaid = "We discussed about the plan.",
                        moreNatural = "We talked through the plan.",
                        why = "We say discuss without about."
                    )
                )
                vocab = listOf(
                    VocabUpgrade("very big", "huge", "The queue was huge."),
                    VocabUpgrade("good idea", "solid call", "Splitting early was a solid call.")
                )
            }
        }
    }

    /** "Free Talk · 3:07" for the header chip, empty when nothing is known yet. */
    fun chipLabel(): String {
        val mode = entity?.mode ?: session?.mode ?: return ""
        val seconds = entity?.durationSeconds ?: session?.durationSeconds ?: 0
        val label = when (mode) {
            "FREE_TALK" -> "Free Talk"
            "DRILL" -> "4/3/2 Drill"
            "DEEP_TOPIC" -> "Deep Topic"
            else -> mode
        }
        return if (seconds > 0) "%s · %d:%02d".format(label, seconds / 60, seconds % 60) else label
    }

    private fun loadExisting() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { container.sessions.byId(debriefId) }
            entity = loaded
            corrections = container.sessions.correctionsOf(loaded)
            vocab = container.sessions.vocabOf(loaded)
            loading = false
            if (loaded == null) {
                failure = DebriefFailure(DebriefStage.DONE, exception = "Debrief not found")
            }
        }
    }

    fun generate() {
        val current = session ?: return
        if (com.youtalk.app.core.session.SessionRules.isTooShort(current.durationSeconds, current.transcript)) {
            tooShort = true
            loading = false
            return
        }
        workJob = viewModelScope.launch {
            loading = true
            failure = null
            elapsedSeconds = 0
            stage = DebriefStage.FINALIZING
            val ticker = launch {
                while (loading) {
                    kotlinx.coroutines.delay(1_000)
                    elapsedSeconds += 1
                }
            }
            val prefs = container.prefs.current()
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            val key = container.prefs.apiKey()
            if (key.isNullOrBlank()) {
                loading = false
                failure = DebriefFailure(DebriefStage.REQUEST, exception = "No API key saved")
                return@launch
            }
            stage = DebriefStage.REQUEST
            val outcome = withTimeoutOrNull(com.youtalk.app.core.session.SessionRules.TRANSCRIPT_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        container.debriefClient.debrief(
                            apiKey = key,
                            profile = profile,
                            mode = current.mode,
                            topic = current.topic,
                            durationSeconds = current.durationSeconds,
                            audioFile = current.audioFile,
                            transcript = current.transcript
                        )
                    }
                }
            }
            ticker.cancel()
            val report = outcome?.getOrNull()
            if (report == null) {
                // The stage comes from the evaluator's own record: a 503 stops at
                // "Waiting for response" and never claims to be parsing.
                val client = container.debriefClient
                val eval = client.lastEval
                stage = when (eval?.stage) {
                    com.youtalk.app.network.EvalStage.PREPARING -> DebriefStage.REQUEST
                    com.youtalk.app.network.EvalStage.SENDING -> DebriefStage.REQUEST
                    com.youtalk.app.network.EvalStage.WAITING -> DebriefStage.WAITING
                    com.youtalk.app.network.EvalStage.READING -> DebriefStage.READING
                    com.youtalk.app.network.EvalStage.PARSING -> DebriefStage.PARSING
                    null -> if (outcome == null) DebriefStage.WAITING else DebriefStage.READING
                }
                val exception = when {
                    outcome == null -> "Timed out waiting for Gemini"
                    eval != null -> eval.status
                    else -> client.lastError
                }
                failure = DebriefFailure(
                    stage = stage,
                    httpCode = eval?.attempts?.lastOrNull()?.httpCode ?: 0,
                    httpBody = Redactor.redact(eval?.attempts?.lastOrNull()?.bodySnippet.orEmpty(), key).orEmpty(),
                    exception = exception.orEmpty(),
                    diagnostic = eval?.diagnosticText(
                        versionName = com.youtalk.app.BuildConfig.VERSION_NAME,
                        sdkInt = android.os.Build.VERSION.SDK_INT,
                        fallbackModel = client.fallbackModel
                    ).orEmpty()
                )
                runCatching { current.audioFile?.delete() }
                loading = false
                return@launch
            }
            stage = DebriefStage.SAVING
            val id = withContext(Dispatchers.IO) {
                runCatching {
                    container.sessions.saveDebrief(
                        mode = current.mode,
                        topic = current.topic,
                        durationSeconds = current.durationSeconds,
                        report = report
                    )
                }.getOrNull()
            }
            runCatching { current.audioFile?.delete() }
            if (id == null) {
                failure = DebriefFailure(stage, exception = "Could not save the debrief locally")
                loading = false
                return@launch
            }
            val saved = withContext(Dispatchers.IO) { container.sessions.byId(id) }
            entity = saved
            corrections = container.sessions.correctionsOf(saved)
            vocab = container.sessions.vocabOf(saved)
            session = null
            stage = DebriefStage.DONE
            loading = false
        }
    }

    fun retry() {
        tooShort = false
        if (session == null) loadExisting() else generate()
    }

    /** Retry without the audio attachment, straight from the transcript. */
    fun retryTranscriptOnly() {
        val current = session ?: return
        viewModelScope.launch {
            loading = true
            failure = null
            elapsedSeconds = 0
            stage = DebriefStage.REQUEST
            val prefs = container.prefs.current()
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            val key = container.prefs.apiKey()
            if (key.isNullOrBlank()) {
                loading = false
                failure = DebriefFailure(DebriefStage.REQUEST, exception = "No API key saved")
                return@launch
            }
            val outcome = withTimeoutOrNull(com.youtalk.app.core.session.SessionRules.TRANSCRIPT_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        container.debriefClient.debrief(
                            apiKey = key,
                            profile = profile,
                            mode = current.mode,
                            topic = current.topic,
                            durationSeconds = current.durationSeconds,
                            audioFile = null,
                            transcript = current.transcript
                        )
                    }
                }
            }
            val report = outcome?.getOrNull()
            if (report == null) {
                val client = container.debriefClient
                val eval = client.lastEval
                failure = DebriefFailure(
                    stage = DebriefStage.READING,
                    httpCode = eval?.attempts?.lastOrNull()?.httpCode ?: 0,
                    httpBody = Redactor.redact(
                        eval?.attempts?.lastOrNull()?.bodySnippet.orEmpty(), key
                    ).orEmpty(),
                    exception = eval?.status ?: "No response from Gemini",
                    diagnostic = eval?.diagnosticText(
                        versionName = com.youtalk.app.BuildConfig.VERSION_NAME,
                        sdkInt = android.os.Build.VERSION.SDK_INT,
                        fallbackModel = client.fallbackModel
                    ).orEmpty()
                )
                loading = false
                return@launch
            }
            val id = withContext(Dispatchers.IO) {
                runCatching {
                    container.sessions.saveDebrief(
                        mode = current.mode,
                        topic = current.topic,
                        durationSeconds = current.durationSeconds,
                        report = report
                    )
                }.getOrNull()
            }
            runCatching { current.audioFile?.delete() }
            if (id != null) {
                val saved = withContext(Dispatchers.IO) { container.sessions.byId(id) }
                entity = saved
                corrections = container.sessions.correctionsOf(saved)
                vocab = container.sessions.vocabOf(saved)
                session = null
                failure = null
            } else {
                failure = DebriefFailure(DebriefStage.SAVING, exception = "Could not save the debrief locally")
            }
            loading = false
        }
    }
}

@Composable
fun DebriefScreen(
    container: AppContainer,
    debriefId: Long,
    onPracticeNext: () -> Unit,
    onBackHome: () -> Unit
) {
    val colors = LocalYouTalkColors.current
    val clipboard = LocalClipboardManager.current
    val viewModel: DebriefViewModel = viewModel(
        factory = viewModelFactory { initializer { DebriefViewModel(container, debriefId) } }
    )
    androidx.activity.compose.BackHandler {
        viewModel.cancelWork()
        onBackHome()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Session Complete",
                style = YouTalkType.screenTitle,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.weight(1f))
            val chip = viewModel.chipLabel()
            if (chip.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.pillInactive)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = chip,
                        style = YouTalkType.cardLabel.merge(TabularNumbers),
                        color = colors.textSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (viewModel.loading) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MorphingThreadVisualizer(
                    mode = com.youtalk.app.ui.components.ThreadState.THINKING,
                    accent = com.youtalk.app.core.theme.AccentColor.YELLOW,
                    compact = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Analyzing your speaking…",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${viewModel.stage.label} · ${viewModel.elapsedSeconds}s",
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                    color = colors.textSecondary,
                    softWrap = true,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(16.dp))
            ShimmerCard()
            Spacer(Modifier.height(12.dp))
            ShimmerCard()
            Spacer(Modifier.height(12.dp))
            ShimmerCard()
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        if (viewModel.tooShort) {
            SectionCard {
                CardLabel(text = "Session")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Session was too short to debrief — speak for at least a few seconds and try again.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(14.dp))
                PrimaryPill(text = "Back Home", onClick = onBackHome, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        val failure = viewModel.failure
        if (failure != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Debrief didn't finish",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = failure.headline(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (failure.httpBody.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = failure.httpBody,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryPill(
                        text = "Retry Debrief",
                        onClick = { viewModel.retry() },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryPill(
                        text = "Try Transcript-Only",
                        onClick = { viewModel.retryTranscriptOnly() },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryPill(
                        text = "Copy Error",
                        onClick = { clipboard.setText(AnnotatedString(failure.render())) },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryPill(
                        text = "Back Home",
                        onClick = onBackHome,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        val entity = viewModel.entity
        var index = 0

        // The prototype goes straight to Key Moments: mode and duration live in the header chip.
        if (viewModel.corrections.isNotEmpty()) {
            // Key Moments: one card per moment, with the learner's words quoted on top.
            StaggeredReveal(index++) {
                CardLabel(text = "Key Moments")
            }
            viewModel.corrections.forEach { item ->
                Spacer(Modifier.height(10.dp))
                StaggeredReveal(index++) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, colors.hairline, RoundedCornerShape(18.dp))
                            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(colors.accent)
                            )
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "“${item.youSaid}”",
                                    style = YouTalkType.body,
                                    color = colors.textDim,
                                    textDecoration = TextDecoration.LineThrough
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "“${item.moreNatural}”",
                                    style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (item.why.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = item.why,
                                        style = YouTalkType.body,
                                        color = colors.textDim
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (viewModel.vocab.isNotEmpty()) {
            StaggeredReveal(index++) {
                CardLabel(text = "Vocab Upgrade (+1 Level)")
            }
            Spacer(Modifier.height(10.dp))
            viewModel.vocab.forEach { item ->
                StaggeredReveal(index++) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, colors.hairline, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.simpleWord,
                            style = YouTalkType.body,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = item.upgrade,
                            style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accentOnLight
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
        }

        StaggeredReveal(index++) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accentBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "NEXT SESSION PROMPT",
                    style = YouTalkType.cardLabel,
                    color = colors.accentOnLight
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = entity?.nextPrompt.orEmpty(),
                    style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryPill(text = "Done", onClick = onBackHome, modifier = Modifier.weight(1f))
            PrimaryPill(text = "Practice Again", onClick = onPracticeNext, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(28.dp))
    }
}

/** Animated diagonal shimmer, ported from the prototype's .shimmer-bar. */
@Composable
private fun ShimmerCard() {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_450), RepeatMode.Restart),
        label = "shimmerShift"
    )
    val isLight = com.youtalk.app.ui.theme.LocalSurfaceTheme.current ==
        com.youtalk.app.core.theme.SurfaceTheme.WARM_PAPER
    val base = if (isLight) Color(0xFFEFEAE0) else Color(0xFF17171A)
    val highlight = if (isLight) Color(0xFFFAF8F3) else Color(0xFF24242A)
    SectionCard {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.42f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(shimmerBrush(base, highlight, shift))
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(shimmerBrush(base, highlight, shift))
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(shimmerBrush(base, highlight, shift))
            )
        }
    }
}

private fun shimmerBrush(base: Color, highlight: Color, shift: Float): Brush {
    val start = -0.6f + shift * 1.6f
    return Brush.linearGradient(
        colorStops = arrayOf(
            (start - 0.25f).coerceIn(0f, 1f) to base,
            start.coerceIn(0f, 1f) to highlight,
            (start + 0.25f).coerceIn(0f, 1f) to base
        ),
        start = androidx.compose.ui.geometry.Offset.Zero,
        end = androidx.compose.ui.geometry.Offset(900f, 60f)
    )
}

@Composable
private fun MetaText(label: String, value: String, tabular: Boolean = false) {
    val colors = LocalYouTalkColors.current
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        Text(
            text = value,
            style = if (tabular) MaterialTheme.typography.titleSmall.merge(TabularNumbers)
            else MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun modeLabel(mode: String?): String = when (mode) {
    "DRILL" -> "4-3-2 Drill"
    "DEEP_TOPIC" -> "Deep Topic"
    "PLACEMENT" -> "Placement"
    else -> "Free Talk"
}

private fun formatDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "%d:%02d".format(safe / 60, safe % 60)
}
