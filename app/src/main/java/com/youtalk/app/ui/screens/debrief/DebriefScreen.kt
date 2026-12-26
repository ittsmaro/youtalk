package com.youtalk.app.ui.screens.debrief

import androidx.compose.animation.core.tween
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.youtalk.app.session.PendingSession
import com.youtalk.app.session.PendingSessionStore
import com.youtalk.app.ui.components.AudioReactiveOrb
import com.youtalk.app.ui.components.CardLabel
import com.youtalk.app.ui.components.CenteredHint
import com.youtalk.app.ui.components.OrbState
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SecondaryPill
import com.youtalk.app.ui.components.SectionCard
import com.youtalk.app.ui.components.StaggeredReveal
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.TabularNumbers
import kotlinx.coroutines.launch

class DebriefViewModel(
    private val container: AppContainer,
    private val debriefId: Long
) : ViewModel() {

    var loading by mutableStateOf(true)
        private set
    var failed by mutableStateOf(false)
        private set
    var entity by mutableStateOf<DebriefEntity?>(null)
        private set
    var corrections by mutableStateOf<List<Correction>>(emptyList())
        private set
    var vocab by mutableStateOf<List<VocabUpgrade>>(emptyList())
        private set
    private var session: PendingSession? = PendingSessionStore.take()

    init {
        if (session != null) {
            generate()
        } else {
            loadExisting()
        }
    }

    private fun loadExisting() {
        viewModelScope.launch {
            val loaded = container.sessions.byId(debriefId)
            entity = loaded
            corrections = container.sessions.correctionsOf(loaded)
            vocab = container.sessions.vocabOf(loaded)
            loading = false
            failed = loaded == null
        }
    }

    fun generate() {
        val current = session ?: return
        viewModelScope.launch {
            loading = true
            failed = false
            val prefs = container.prefs.current()
            val profile = Prompts.Profile(
                speakingLevel = prefs.speakingLevel.ifBlank { "B1" },
                ideasDepth = prefs.ideasDepth.ifBlank { "B2" },
                primaryFocus = prefs.primaryFocus
            )
            val key = container.prefs.apiKey()
            var report = if (key.isNullOrBlank()) {
                null
            } else {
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
            if (report == null && !key.isNullOrBlank() && current.transcript.isNotBlank()) {
                report = container.debriefClient.debrief(
                    apiKey = key,
                    profile = profile,
                    mode = current.mode,
                    topic = current.topic,
                    durationSeconds = current.durationSeconds,
                    audioFile = null,
                    transcript = current.transcript
                )
            }
            current.audioFile?.delete()
            if (report == null) {
                failed = true
                loading = false
                return@launch
            }
            val id = container.sessions.saveDebrief(
                mode = current.mode,
                topic = current.topic,
                durationSeconds = current.durationSeconds,
                report = report
            )
            val saved = container.sessions.byId(id)
            entity = saved
            corrections = container.sessions.correctionsOf(saved)
            vocab = container.sessions.vocabOf(saved)
            session = null
            loading = false
        }
    }

    fun retry() {
        if (session == null) {
            loadExisting()
        } else {
            generate()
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
    val context = LocalContext.current
    val viewModel: DebriefViewModel = viewModel(
        factory = viewModelFactory {
            initializer { DebriefViewModel(container, debriefId) }
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Debrief",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(18.dp))

        if (viewModel.loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AudioReactiveOrb(
                        state = OrbState.THINKING,
                        accent = colors.accent,
                        modifier = Modifier.size(140.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    CenteredHint("Writing your debrief…")
                }
            }
            Spacer(Modifier.height(14.dp))
            SkeletonCard()
            Spacer(Modifier.height(12.dp))
            SkeletonCard()
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        if (viewModel.failed) {
            SectionCard {
                CardLabel(text = "Debrief")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "We couldn't analyse this session. Nothing was scored and nothing was saved.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(14.dp))
                PrimaryPill(
                    text = "Retry Debrief",
                    onClick = { viewModel.retry() },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                SecondaryPill(
                    text = "Back Home",
                    onClick = onBackHome,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        val entity = viewModel.entity
        var index = 0

        StaggeredReveal(index++) {
            SectionCard {
                CardLabel(text = "Session Snapshot")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = entity?.snapshot.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MetaText("Mode", modeLabel(entity?.mode))
                    MetaText(
                        "Duration",
                        formatDuration(entity?.durationSeconds ?: 0),
                        tabular = true
                    )
                }
                if (!entity?.topic.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = entity?.topic.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (viewModel.corrections.isNotEmpty()) {
            StaggeredReveal(index++) {
                SectionCard {
                    CardLabel(text = "Key Moments to Polish")
                    Spacer(Modifier.height(12.dp))
                    viewModel.corrections.forEachIndexed { itemIndex, item ->
                        if (itemIndex > 0) Spacer(Modifier.height(14.dp))
                        Text(
                            text = "You said",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                        Text(
                            text = item.youSaid,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "More natural",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                        Text(
                            text = item.moreNatural,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (item.why.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = item.why,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (viewModel.vocab.isNotEmpty()) {
            StaggeredReveal(index++) {
                SectionCard {
                    CardLabel(text = "Vocabulary Upgrades")
                    Spacer(Modifier.height(12.dp))
                    viewModel.vocab.forEachIndexed { itemIndex, item ->
                        if (itemIndex > 0) Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.simpleWord,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "  →  ",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.accent
                            )
                            Text(
                                text = item.upgrade,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (item.example.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = item.example,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        StaggeredReveal(index++) {
            SectionCard {
                CardLabel(text = "Next Session Prompt")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = entity?.nextPrompt.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        PrimaryPill(
            text = "Practice Next",
            onClick = onPracticeNext,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        SecondaryPill(
            text = "Back Home",
            onClick = onBackHome,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun MetaText(label: String, value: String, tabular: Boolean = false) {
    val colors = LocalYouTalkColors.current
    Column {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = if (tabular) {
                MaterialTheme.typography.titleSmall.merge(TabularNumbers)
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SkeletonCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(20.dp))
            .padding(2.dp)
            .then(
                Modifier.fillMaxSize()
            )
    ) {
        SectionCard {
            Spacer(Modifier.height(6.dp))
            CenteredHint("…")
        }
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
