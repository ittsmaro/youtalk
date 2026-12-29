package com.maro.youtalk.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.data.DebriefPaneState
import com.maro.youtalk.data.ThreadVisualState
import com.maro.youtalk.ui.components.MorphingThreadVisualizer
import com.maro.youtalk.ui.components.PrimaryGlowButton
import com.maro.youtalk.ui.components.SecondaryPillButton
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType

@Composable
fun DebriefScreen(
    summaryChip: String,
    paneState: DebriefPaneState,
    onDone: () -> Unit,
    onPracticeAgain: (String?) -> Unit,
    onRetry: () -> Unit,
    onTryTranscriptOnly: () -> Unit,
    onCopyError: (String) -> Unit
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
                .padding(top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = "Session Complete",
                style = YouTalkType.ScreenTitle,
                color = c.text
            )
            Text(
                text = summaryChip,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = c.accentText,
                style = YouTalkType.CardLabel.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }

        when (paneState) {
            is DebriefPaneState.Loading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MorphingThreadVisualizer(
                        state = ThreadVisualState.THINKING,
                        micLevelProvider = { 0f },
                        aiLevelProvider = { 0f },
                        height = 56.dp,
                        scale = 0.80f
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Analyzing your speaking...",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${paneState.stageText} · ${paneState.elapsedSec}s",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.textMuted,
                        style = YouTalkType.Body.copy(fontFeatureSettings = "tnum"),
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(10.dp))
                ShimmerSkeletonCard(0.34f, 0.92f, 0.72f)
                Spacer(Modifier.height(10.dp))
                ShimmerSkeletonCard(0.40f, 0.86f, 0.60f)
                Spacer(Modifier.height(10.dp))
                ShimmerSkeletonCard(0.46f, 0.78f, null)
            }

            is DebriefPaneState.Loaded -> {
                val res = paneState.result
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("KEY MOMENTS", style = YouTalkType.SectionTitle, color = c.textMuted)
                    res.keyMoments.forEachIndexed { idx, moment ->
                        var expanded by remember { mutableStateOf(idx == 0) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.surface)
                                .border(1.dp, c.border, RoundedCornerShape(18.dp))
                                .clickable { expanded = !expanded }
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(if (expanded) 96.dp else 64.dp)
                                    .background(c.accent)
                            )
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
                                // Visible strikethrough on original spoken phrase
                                Text(
                                    text = "“${moment.originalPhrase}”",
                                    fontSize = 12.sp,
                                    color = c.textDim,
                                    textDecoration = TextDecoration.LineThrough
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "“${moment.naturalPhrasing}”",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.text
                                )
                                AnimatedVisibility(visible = expanded) {
                                    Text(
                                        text = moment.reason,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = c.textMuted,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("VOCAB UPGRADE (+1 LEVEL)", style = YouTalkType.SectionTitle, color = c.textMuted)
                    res.vocabUpgrades.forEach { v ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.surface)
                                .border(1.dp, c.border, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("“${v.basicPhrase}”", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = c.textMuted)
                            Text(v.upgradedPhrase, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = c.accentText)
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.accentSoft)
                            .border(1.dp, c.accentBorder, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text("NEXT SESSION PROMPT", style = YouTalkType.MicroTag, color = c.accentText)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = res.nextSessionPrompt,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 20.sp,
                            color = c.text
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryPillButton(text = "Done", onClick = onDone, modifier = Modifier.weight(1f))
                    PrimaryGlowButton(
                        text = "Practice Again",
                        onClick = { onPracticeAgain(res.nextSessionPrompt) },
                        height = 52.dp,
                        modifier = Modifier.weight(1.25f)
                    )
                }
            }

            is DebriefPaneState.Error -> {
                val f = paneState.failure
                Spacer(Modifier.weight(1f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(c.surface)
                        .border(1.dp, c.danger.copy(alpha = 0.30f), RoundedCornerShape(22.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (f.httpCode != null) "HTTP ${f.httpCode} · ${f.stage}" else f.readableError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.danger,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.dangerSoft)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DiagLine("Stage", f.stage)
                        DiagLine("HTTP", f.httpCode?.toString() ?: "N/A")
                        DiagLine("Error", f.readableError)
                        DiagLine("Model", f.modelId)
                        DiagLine("Key", "${f.redactedKey} (redacted)")
                        f.attempts.forEach { a ->
                            DiagLine(
                                "Attempt #${a.attemptNumber}",
                                "${a.modelId} · ${a.mode} · http=${a.httpCode ?: "N/A"} · ${a.elapsedMs}ms"
                            )
                        }
                    }
                    PrimaryGlowButton(text = "Retry Debrief", onClick = onRetry, height = 46.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SecondaryPillButton(
                            text = "Try Transcript-Only",
                            onClick = onTryTranscriptOnly,
                            height = 42.dp,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryPillButton(
                            text = "Copy Error",
                            onClick = { onCopyError(f.toDiagnosticReport()) },
                            height = 42.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "Back Home",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textMuted,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(CircleShape)
                            .clickable(onClick = onDone)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
            }

            is DebriefPaneState.ShortSession -> {
                Spacer(Modifier.weight(1f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(c.accentSoft, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = c.accentText,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text("Too short to debrief", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = c.text)
                    Text(
                        "Speak for at least a few seconds so YouTalk can review your phrasing and pacing.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = c.textMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SecondaryPillButton(text = "Back Home", onClick = onDone, height = 46.dp, modifier = Modifier.weight(1f))
                        PrimaryGlowButton(
                            text = "Practice Again",
                            onClick = { onPracticeAgain(null) },
                            height = 46.dp,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DiagLine(key: String, value: String) {
    val c = YouTalkTheme.colors
    Text(
        text = "$key: $value",
        fontFamily = FontFamily.Monospace,
        fontSize = 10.5.sp,
        lineHeight = 15.sp,
        color = c.text
    )
}

@Composable
private fun ShimmerSkeletonCard(w1: Float, w2: Float, w3: Float?) {
    val c = YouTalkTheme.colors
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(tween(1350, easing = LinearEasing), RepeatMode.Restart),
        label = "shift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(c.shimmerA, c.shimmerB, c.shimmerA),
        start = Offset(shift - 300f, 0f),
        end = Offset(shift, 0f)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth(w1).height(9.dp).clip(CircleShape).background(brush))
        Box(modifier = Modifier.fillMaxWidth(w2).height(12.dp).clip(CircleShape).background(brush))
        if (w3 != null) {
            Box(modifier = Modifier.fillMaxWidth(w3).height(12.dp).clip(CircleShape).background(brush))
        }
    }
}
