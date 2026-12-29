package com.maro.youtalk.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.data.DebriefResult
import com.maro.youtalk.data.PlacementProfile
import com.maro.youtalk.data.PracticeMode
import com.maro.youtalk.ui.components.PrimaryGlowButton
import com.maro.youtalk.ui.components.WordmarkRow
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType

@Composable
fun HomeScreen(
    placementProfile: PlacementProfile?,
    selectedMode: PracticeMode,
    topicInput: String,
    lastDebrief: DebriefResult?,
    onLevelBadgeClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectMode: (PracticeMode) -> Unit,
    onTopicChange: (String) -> Unit,
    onPickForMe: () -> Unit,
    onLastDebriefClick: () -> Unit,
    onStartSpeaking: () -> Unit
) {
    val c = YouTalkTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 26.dp)
    ) {
        // Top Bar: Wordmark + Level badge + 36dp OUTLINED Settings gear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            WordmarkRow()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onLevelBadgeClick)
                ) {
                    Text(
                        text = buildAnnotatedString {
                            if (placementProfile != null) {
                                withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.Bold)) {
                                    append(placementProfile.speakingLevel)
                                }
                                withStyle(SpanStyle(color = c.textMuted, fontWeight = FontWeight.SemiBold)) {
                                    append(" / ${placementProfile.ideasDepth}")
                                }
                            } else {
                                withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.Bold)) {
                                    append("Unrated")
                                }
                            }
                        },
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(c.surface)
                        .border(1.dp, c.border, CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Open Settings",
                        tint = c.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Text(
            text = "Ready to speak?",
            style = YouTalkType.HomeGreeting,
            color = c.text
        )
        Spacer(Modifier.height(18.dp))

        // 3-Way Segmented Mode Switcher with sliding accent pill
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(c.surface)
                .border(1.dp, c.border, CircleShape)
                .padding(4.dp)
        ) {
            val segWidth = maxWidth / 3f
            val indicatorX by animateDpAsState(
                targetValue = segWidth * selectedMode.ordinal,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                label = "segX"
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorX)
                    .width(segWidth)
                    .fillMaxHeight()
                    .background(c.accent, CircleShape)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                PracticeMode.entries.forEach { mode ->
                    val active = mode == selectedMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable { onSelectMode(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = YouTalkType.Segmented,
                            color = if (active) c.accentInk else c.textMuted
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedMode.description,
                fontSize = 12.sp,
                color = c.textMuted,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = selectedMode.tag,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.accentText,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(20.dp))

        // Single-row topic input + Pick for me spark pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(c.surface)
                .border(1.dp, c.border, RoundedCornerShape(22.dp))
                .padding(start = 17.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (topicInput.isEmpty()) {
                    Text(
                        text = "What do you want to talk about?",
                        style = YouTalkType.TopicInput,
                        color = c.textDim,
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = topicInput,
                    onValueChange = onTopicChange,
                    singleLine = true,
                    textStyle = YouTalkType.TopicInput.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.pillInactive)
                    .border(1.dp, c.borderStrong, CircleShape)
                    .clickable(onClick = onPickForMe)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = c.text,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Pick for me",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.text
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // WARM-UP PHRASE left-accent card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(c.surface)
                .border(1.dp, c.border, RoundedCornerShape(22.dp))
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(82.dp)
                    .background(c.accent)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WARM-UP PHRASE",
                        style = YouTalkType.CardLabel,
                        color = c.textMuted
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onLastDebriefClick),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Last debrief",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accentText
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = c.accentText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val newPhrase = lastDebrief?.warmUpNew ?: "“take a step back”"
                val oldPhrase = lastDebrief?.warmUpOld ?: "“stop thinking”"
                Text(
                    text = buildAnnotatedString {
                        append("Try using: ")
                        withStyle(SpanStyle(color = c.accentText, fontWeight = FontWeight.Bold)) {
                            append(newPhrase)
                        }
                        append(" instead of ")
                        withStyle(SpanStyle(color = c.textDim, textDecoration = TextDecoration.LineThrough)) {
                            append(oldPhrase)
                        }
                    },
                    style = YouTalkType.BodyMedium,
                    color = c.text
                )
            }
        }

        Spacer(Modifier.weight(1f))

        PrimaryGlowButton(
            text = "Start Speaking",
            onClick = onStartSpeaking,
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = c.accentInk,
                    modifier = Modifier.size(18.dp)
                )
            }
        )
    }
}
