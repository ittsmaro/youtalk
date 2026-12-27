package com.youtalk.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.youtalk.app.AppContainer
import com.youtalk.app.core.prompts.Prompts
import com.youtalk.app.data.prefs.AppPrefs
import com.youtalk.app.session.SessionDraft
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SegmentedControl
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkType

data class TalkMode(val key: String, val label: String, val blurb: String, val tag: String)

val TALK_MODES = listOf(
    TalkMode("FREE_TALK", "Free Talk", "Relaxed chat to warm up & break hesitation.", "Low latency"),
    TalkMode("DRILL", "4/3/2 Drill", "Retell the same story: 4m → 3m → 2m.", "Fluency timer"),
    TalkMode("DEEP_TOPIC", "Deep Topic", "Nuanced debate with thoughtful pushback.", "Deep thinking")
)

/**
 * Home has no orb and no visualizer: the prototype's clean layout is the whole design.
 */
@Composable
fun HomeScreen(
    container: AppContainer,
    prefs: AppPrefs,
    onStartSpeaking: (String) -> Unit,
    onRedoPlacement: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val colors = LocalYouTalkColors.current
    var modeIndex by rememberSaveable { mutableStateOf(0) }
    var topic by rememberSaveable { mutableStateOf("") }
    val latestDebrief by container.sessions.latestDebrief.collectAsStateWithLifecycle(initialValue = null)
    val warmUp = remember(latestDebrief) { container.sessions.warmUpLine(latestDebrief) }
    val mode = TALK_MODES[modeIndex]
    com.youtalk.app.ui.components.DoubleBackToExit()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 22.dp)
            .padding(top = 8.dp, bottom = 26.dp)
    ) {
        // ---- header ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "YouTalk",
                style = YouTalkType.wordmark,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.pillInactive)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = prefs.levelLabel.takeIf { it.isNotBlank() && it != "Unrated" } ?: "B1 / B2+",
                    style = YouTalkType.cardLabel,
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.pillInactive)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    modifier = Modifier.size(18.dp),
                    tint = colors.textSecondary
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        Text(
            text = "Ready to speak?",
            style = YouTalkType.homeGreeting,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(Modifier.height(20.dp))

        // ---- mode switcher ----
        SegmentedControl(
            options = TALK_MODES.map { it.label },
            selectedIndex = modeIndex,
            onSelect = { modeIndex = it },
            accentActive = true
        )

        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = mode.blurb,
                style = YouTalkType.body.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = mode.tag,
                    style = YouTalkType.microTag,
                    color = colors.accentOnLight
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // ---- single-row topic input ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = topic,
                onValueChange = { topic = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp),
                singleLine = true,
                textStyle = YouTalkType.topicInput.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(colors.accent),
                decorationBox = { inner ->
                    Box {
                        if (topic.isBlank()) {
                            Text(
                                text = "What do you want to talk about?",
                                style = YouTalkType.topicInput.copy(fontSize = 12.5.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.pillInactive)
                    .border(1.dp, colors.borderStrong, CircleShape)
                    .clickable {
                        val options = Prompts.CURATED_TOPICS[mode.key].orEmpty()
                        if (options.isNotEmpty()) topic = options.random()
                    }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // the prototype's 4-point sparkle glyph
                androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
                    val s = size.minDimension / 24f
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(12 * s, 2 * s); lineTo(14.5f * s, 9.5f * s)
                        lineTo(22 * s, 12 * s); lineTo(14.5f * s, 14.5f * s)
                        lineTo(12 * s, 22 * s); lineTo(9.5f * s, 14.5f * s)
                        lineTo(2 * s, 12 * s); lineTo(9.5f * s, 9.5f * s)
                        close()
                    }
                    drawPath(path, color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Pick for me",
                    style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                )
            }
        }

        val warmUpText = warmUp ?: "Start with something small: what did you do today that you'd happily do again?"
        if (true) {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, colors.hairline, RoundedCornerShape(22.dp))
                    .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "WARM-UP PHRASE",
                            style = YouTalkType.cardLabel,
                            color = colors.textSecondary
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (warmUp != null) "Last debrief ›" else "First time ›",
                            style = YouTalkType.cardLabel,
                            color = colors.accentOnLight
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = warmUpText,
                        style = YouTalkType.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(18.dp))

        PrimaryPill(
            text = "Start Speaking  →",
            onClick = {
                SessionDraft.topic = topic.trim()
                onStartSpeaking(mode.key)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
