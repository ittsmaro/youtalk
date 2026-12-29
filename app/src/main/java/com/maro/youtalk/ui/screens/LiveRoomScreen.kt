package com.maro.youtalk.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.data.LiveDiagnosticsSnapshot
import com.maro.youtalk.data.PracticeMode
import com.maro.youtalk.data.ThreadVisualState
import com.maro.youtalk.ui.components.DiagnosticsOverlayCard
import com.maro.youtalk.ui.components.MorphingThreadVisualizer
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType
import java.util.Locale

@Composable
fun LiveRoomScreen(
    mode: PracticeMode,
    activeTopic: String,
    threadState: ThreadVisualState,
    isMuted: Boolean,
    captionsVisible: Boolean,
    captionSpeaker: String,
    captionText: String,
    hintVisible: Boolean,
    hintEyebrow: String,
    hintText: String,
    drillRound: Int,
    drillRemainingSec: Int,
    showDiagnostics: Boolean,
    diagnostics: LiveDiagnosticsSnapshot,
    showEndDialog: Boolean,
    micLevelProvider: () -> Float,
    aiLevelProvider: () -> Float,
    onToggleCaptions: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleHint: () -> Unit,
    onDismissHint: () -> Unit,
    onNextDrillRound: () -> Unit,
    onEndClick: () -> Unit,
    onDismissEndDialog: () -> Unit,
    onConfirmEndAndDebrief: () -> Unit,
    onCopyDiagnostics: (String) -> Unit,
    onToggleRouteMode: () -> Unit,
    onToggleAec: () -> Unit,
    onToggleNs: () -> Unit,
    onToggleAgc: () -> Unit
) {
    val c = YouTalkTheme.colors
    val dotColor = when {
        isMuted -> c.textDim
        threadState == ThreadVisualState.RECONNECTING -> c.amber
        else -> c.success
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar: Mode pill with semantic dot + single CC toggle button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = c.surface,
                border = BorderStroke(1.dp, c.border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(dotColor, CircleShape)
                    )
                    Text(
                        text = mode.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(if (captionsVisible) c.accentSoft else c.surface)
                    .border(
                        1.dp,
                        if (captionsVisible) c.accentBorder else c.border,
                        CircleShape
                    )
                    .clickable(onClick = onToggleCaptions),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CC",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (captionsVisible) c.accentText else c.textMuted
                )
            }
        }

        // High-contrast active topic pill (especially legible in Warm Paper)
        Surface(
            shape = CircleShape,
            color = c.surfaceElevated,
            border = BorderStroke(1.dp, c.borderStrong),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Text(
                text = activeTopic,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        if (showDiagnostics) {
            Spacer(Modifier.height(8.dp))
            DiagnosticsOverlayCard(
                snapshot = diagnostics,
                onCopy = onCopyDiagnostics,
                onToggleRouteMode = onToggleRouteMode,
                onToggleAec = onToggleAec,
                onToggleNs = onToggleNs,
                onToggleAgc = onToggleAgc
            )
        }

        // Center hero: Single Morphing Thread + state caption + optional 4/3/2 horizontal bar
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            MorphingThreadVisualizer(
                state = if (isMuted) ThreadVisualState.MUTED else threadState,
                micLevelProvider = micLevelProvider,
                aiLevelProvider = aiLevelProvider,
                height = 112.dp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (isMuted) ThreadVisualState.MUTED.label else threadState.label,
                style = YouTalkType.LiveState,
                color = c.textMuted
            )

            if (mode == PracticeMode.DRILL) {
                Spacer(Modifier.height(18.dp))
                val totals = listOf(240, 180, 120)
                val total = totals.getOrElse(drillRound) { 240 }
                val progress = (drillRemainingSec.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val mm = drillRemainingSec / 60
                val ss = drillRemainingSec % 60
                val formatted = String.format(Locale.US, "%02d:%02d", mm, ss)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(16.dp))
                        .clickable(onClick = onNextDrillRound)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Round ${drillRound + 1} of 3",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.text
                        )
                        Text(
                            text = formatted,
                            style = YouTalkType.PlacementHeader.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = c.accentText
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(c.pillInactive)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(c.accent)
                        )
                    }
                }
            }
        }

        // Mutually exclusive floating Caption or Hint card
        AnimatedVisibility(visible = captionsVisible && !hintVisible, enter = fadeIn(), exit = fadeOut()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.glass)
                    .border(1.dp, c.borderStrong, RoundedCornerShape(20.dp))
                    .padding(horizontal = 15.dp, vertical = 12.dp)
            ) {
                Text(
                    text = captionSpeaker.uppercase(Locale.US),
                    style = YouTalkType.MicroTag,
                    color = c.accentText
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = captionText,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = c.text
                )
            }
        }

        AnimatedVisibility(visible = hintVisible, enter = fadeIn(), exit = fadeOut()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surfaceElevated)
                    .border(1.dp, c.accentBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(hintEyebrow.uppercase(Locale.US), style = YouTalkType.MicroTag, color = c.accentText)
                    Spacer(Modifier.height(2.dp))
                    Text(hintText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(c.pillInactive)
                        .clickable(onClick = onDismissHint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close hint", tint = c.textMuted, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Strictly 3 circular 60dp bottom controls: Mute, Hint, End
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleControl(
                label = if (isMuted) "Unmute" else "Mute",
                bg = if (isMuted) c.surfaceElevated else c.surface,
                border = if (isMuted) c.accentBorder else c.borderStrong,
                tint = if (isMuted) c.accentText else c.text,
                onClick = onToggleMute
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = "Mute",
                    modifier = Modifier.size(22.dp)
                )
            }
            CircleControl(
                label = "Hint",
                bg = if (hintVisible) c.accentSoft else c.surface,
                border = if (hintVisible) c.accentBorder else c.borderStrong,
                tint = if (hintVisible) c.accentText else c.text,
                onClick = onToggleHint
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = "Hint",
                    modifier = Modifier.size(22.dp)
                )
            }
            CircleControl(
                label = "End",
                bg = c.dangerSoft,
                border = c.danger.copy(alpha = 0.32f),
                tint = c.danger,
                onClick = onEndClick
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = "End session",
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    if (showEndDialog) {
        AlertDialog(
            onDismissRequest = onDismissEndDialog,
            containerColor = c.surface,
            titleContentColor = c.text,
            textContentColor = c.textMuted,
            title = { Text("End session?", fontWeight = FontWeight.Bold) },
            text = { Text("Your speaking transcript will be analyzed for your debrief.") },
            confirmButton = {
                TextButton(onClick = onConfirmEndAndDebrief) {
                    Text("End & Debrief", color = c.accentText, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissEndDialog) {
                    Text("Keep talking", color = c.textMuted)
                }
            }
        )
    }
}

@Composable
private fun CircleControl(
    label: String,
    bg: Color,
    border: Color,
    tint: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val c = YouTalkTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
            shape = CircleShape,
            color = bg,
            border = BorderStroke(1.dp, border),
            contentColor = tint
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
    }
}
