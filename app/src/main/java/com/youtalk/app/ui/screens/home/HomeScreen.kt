package com.youtalk.app.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youtalk.app.AppContainer
import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.data.prefs.AppPrefs
import com.youtalk.app.session.SessionDraft
import com.youtalk.app.ui.components.AudioReactiveOrb
import com.youtalk.app.ui.components.CardLabel
import com.youtalk.app.ui.components.Chip
import com.youtalk.app.ui.components.Divider
import com.youtalk.app.ui.components.OrbMode
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SectionCard
import com.youtalk.app.ui.screens.settings.SettingsBottomSheet
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkEasing

data class TalkMode(val key: String, val label: String)

val TALK_MODES = listOf(
    TalkMode("FREE_TALK", "Free Talk"),
    TalkMode("DRILL", "4-3-2 Drill"),
    TalkMode("DEEP_TOPIC", "Deep Topic")
)

@Composable
fun HomeScreen(
    container: AppContainer,
    prefs: AppPrefs,
    onStartSpeaking: (String) -> Unit,
    onRedoPlacement: () -> Unit
) {
    val colors = LocalYouTalkColors.current
    var modeIndex by rememberSaveable { mutableStateOf(0) }
    var topic by rememberSaveable { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val latestDebrief by container.sessions.latestDebrief.collectAsStateWithLifecycle(initialValue = null)
    val warmUp = remember(latestDebrief) { container.sessions.warmUpLine(latestDebrief) }
    val mode = TALK_MODES[modeIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YouTalk",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = prefs.levelLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    modifier = Modifier.size(22.dp),
                    tint = colors.textSecondary
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        AudioReactiveOrb(
            mode = OrbMode.IDLE,
            accent = prefs.accent,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(152.dp)
        )

        Spacer(Modifier.height(20.dp))

        ModeSelector(
            selectedIndex = modeIndex,
            onSelect = { modeIndex = it }
        )

        Spacer(Modifier.height(18.dp))

        val paper = com.youtalk.app.ui.theme.LocalSurfaceTheme.current ==
            com.youtalk.app.core.theme.SurfaceTheme.WARM_PAPER
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = if (paper) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF17171A)
        ) {
        androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            androidx.compose.foundation.text.BasicTextField(
                value = topic,
                onValueChange = { topic = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 30.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
                decorationBox = { innerTextField ->
                    Box {
                        if (topic.isBlank()) {
                            Text(
                                text = "What do you want to talk about?",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                        }
                        innerTextField()
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Chip(
                    text = "Pick for me",
                    selected = false,
                    onClick = {
                        val options = Prompts.CURATED_TOPICS[mode.key].orEmpty()
                        if (options.isNotEmpty()) topic = options.random()
                    }
                )
            }
        }
        }

        if (warmUp != null) {
            Spacer(Modifier.height(18.dp))
            SectionCard {
                CardLabel(text = "Warm-up")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = warmUp,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "From your last session",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(Modifier.height(26.dp))
        PrimaryPill(
            text = "Start Speaking",
            onClick = {
                SessionDraft.mode = mode.key
                SessionDraft.topic = topic.trim()
                onStartSpeaking(mode.key)
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = when (mode.key) {
                "DRILL" -> "Four minutes, then three, then two — same topic, smoother each time."
                "DEEP_TOPIC" -> "A sharper conversation: reasons, trade-offs and one counter-argument."
                else -> "A relaxed chat that keeps you talking."
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(28.dp))
    }

    if (showSettings) {
        SettingsBottomSheet(
            container = container,
            prefs = prefs,
            onDismiss = { showSettings = false },
            onRedoPlacement = {
                showSettings = false
                onRedoPlacement()
            }
        )
    }
}

@Composable
private fun ModeSelector(selectedIndex: Int, onSelect: (Int) -> Unit) {
    com.youtalk.app.ui.components.SegmentedControl(
        options = TALK_MODES.map { it.label },
        selectedIndex = selectedIndex,
        onSelect = onSelect
    )
}

@Composable
private fun LegacyModeSelector(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors = LocalYouTalkColors.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(colors.surfaceVariant)
            .padding(4.dp)
    ) {
        val segment = maxWidth / 3
        val indicatorOffset by animateDpAsState(
            targetValue = segment * selectedIndex,
            animationSpec = tween(280, easing = YouTalkEasing),
            label = "modeIndicator"
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segment)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.accent.copy(alpha = 0.18f))
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            TALK_MODES.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.textSecondary,
                    animationSpec = tween(280, easing = YouTalkEasing),
                    label = "modeText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor
                    )
                }
            }
        }
    }
}
