package com.maro.youtalk.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.data.PLACEMENT_STAGES
import com.maro.youtalk.data.PlacementProfile
import com.maro.youtalk.data.ThreadVisualState
import com.maro.youtalk.ui.components.MorphingThreadVisualizer
import com.maro.youtalk.ui.components.PrimaryGlowButton
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType

@Composable
fun PlacementScreen(
    stageIndex: Int,
    threadState: ThreadVisualState,
    profile: PlacementProfile?,
    micLevelProvider: () -> Float,
    aiLevelProvider: () -> Float,
    onActionClick: () -> Unit,
    onSkip: () -> Unit,
    onEnterYouTalk: () -> Unit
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick Check",
                style = YouTalkType.PlacementHeader,
                color = c.text
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { idx ->
                    val isActive = idx == stageIndex && stageIndex < 3
                    val isDone = idx < stageIndex
                    val dotW by animateDpAsState(
                        targetValue = if (isActive) 22.dp else 6.dp,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                        label = "pDot"
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(dotW)
                            .background(
                                color = when {
                                    isActive -> c.accent
                                    isDone -> c.accent.copy(alpha = 0.42f)
                                    else -> c.borderStrong
                                },
                                shape = CircleShape
                            )
                    )
                }
            }
            Text(
                text = "Skip",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textMuted,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSkip)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        if (stageIndex < 3) {
            val info = PLACEMENT_STAGES[stageIndex.coerceIn(0, 2)]
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                ) {
                    Text(
                        text = info.pill,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accentText,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                MorphingThreadVisualizer(
                    state = threadState,
                    micLevelProvider = micLevelProvider,
                    aiLevelProvider = aiLevelProvider,
                    height = 112.dp,
                    scale = 0.90f
                )
                Text(
                    text = if (threadState == ThreadVisualState.IDLE) "Ready when you are" else threadState.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textMuted
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = info.cue,
                    style = YouTalkType.PlacementCue,
                    color = c.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = info.sub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = c.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
            PrimaryGlowButton(
                text = when (stageIndex) {
                    0 -> "Start Check"
                    2 -> "Finish Check"
                    else -> "Next Stage"
                },
                onClick = onActionClick
            )
        } else {
            val res = profile ?: PlacementProfile(
                speakingLevel = "B1",
                ideasDepth = "B2+",
                primaryFocus = "Connect longer thoughts with fewer pauses"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(c.accentSoft, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = c.accentText,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Your baseline is set",
                    style = YouTalkType.ScreenTitle,
                    color = c.text
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "YouTalk adapted its pace and depth to fit you.",
                    style = YouTalkType.Body,
                    color = c.textMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox(
                    label = "SPEAKING LEVEL",
                    value = res.speakingLevel,
                    sub = "Tunes AI pace & fluency drills",
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    label = "IDEAS & VOCAB",
                    value = res.ideasDepth,
                    sub = "Keeps Deep Topic rich & sharp",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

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
                        .height(84.dp)
                        .background(c.accent)
                )
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("PRIMARY FOCUS", style = YouTalkType.CardLabel, color = c.textMuted)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "“${res.primaryFocus}”",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.text,
                        lineHeight = 21.sp
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            PrimaryGlowButton(text = "Enter YouTalk", onClick = onEnterYouTalk)
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    val c = YouTalkTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, style = YouTalkType.CardLabel, color = c.textMuted)
        Text(value, style = YouTalkType.PlacementMetric, color = c.accentText)
        Text(sub, fontSize = 11.5.sp, lineHeight = 16.sp, color = c.textMuted)
    }
}
