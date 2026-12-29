package com.maro.youtalk.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.data.AudioRouteMode
import com.maro.youtalk.data.LiveDiagnosticsSnapshot
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType
import java.util.Locale

@Composable
fun WordmarkRow(modifier: Modifier = Modifier) {
    val c = YouTalkTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "YouTalk",
            style = YouTalkType.Wordmark,
            color = c.text
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(c.accent, CircleShape)
        )
    }
}

@Composable
fun PrimaryGlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 54.dp,
    trailing: (@Composable () -> Unit)? = null
) {
    val c = YouTalkTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = c.accentGlow,
                spotColor = c.accentGlow
            )
            .clip(CircleShape)
            .background(c.accent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = text,
                style = YouTalkType.PrimaryCta,
                color = c.accentInk
            )
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun SecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    trailing: (@Composable () -> Unit)? = null
) {
    val c = YouTalkTheme.colors
    Surface(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = c.surface,
        border = BorderStroke(1.dp, c.borderStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = text,
                style = YouTalkType.SecondaryButton,
                color = c.text
            )
            if (trailing != null) {
                Spacer(Modifier.width(7.dp))
                trailing()
            }
        }
    }
}

@Composable
fun YouTalkToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = YouTalkTheme.colors
    val trackColor by animateColorAsState(
        if (checked) c.accent else c.toggleOff,
        label = "toggleTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "thumbOffset"
    )
    Box(
        modifier = modifier
            .width(44.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .background(Color.White, CircleShape)
        )
    }
}

@Composable
fun DiagnosticsOverlayCard(
    snapshot: LiveDiagnosticsSnapshot,
    onCopy: (String) -> Unit,
    onToggleRouteMode: () -> Unit,
    onToggleAec: () -> Unit,
    onToggleNs: () -> Unit,
    onToggleAgc: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = YouTalkTheme.colors
    val reportText = buildString {
        appendLine("Live: ${snapshot.liveModelId} | Eval: ${snapshot.primaryEvalModelId} (fb: ${snapshot.fallbackEvalModelId.ifBlank { "none" }})")
        appendLine("Route: ${snapshot.routeName} | mode=${snapshot.audioMode} | spk=${snapshot.isSpeakerphoneOn} | sco=${snapshot.isBluetoothScoOn} (${snapshot.scoState}) | vol=${snapshot.volumeText}")
        appendLine("FX: AEC=${snapshot.aecOn} NS=${snapshot.nsOn} AGC=${snapshot.agcOn} | Mode=${snapshot.routeMode.label} | Gain=${String.format(Locale.US, "%.2fx", snapshot.outputGain)}")
        appendLine("Mic: ${String.format(Locale.US, "%.2f", snapshot.micRms)} (${String.format(Locale.US, "%.0f dB", snapshot.micDb)}) | AI: ${String.format(Locale.US, "%.2f", snapshot.aiRms)} (${String.format(Locale.US, "%.0f dB", snapshot.aiDb)}) | WS=${snapshot.wsState}/${snapshot.wsCloseCode}")
        appendLine("Playback: q=${snapshot.queueMs}ms | underruns=${snapshot.underrunCount} | micFrames=${snapshot.micFramesSent}")
        appendLine("Last Eval: HTTP=${snapshot.lastEvalHttp} | ${snapshot.lastEvalMs}ms | ${snapshot.lastEvalModel} | attempts=${snapshot.lastEvalAttempts}")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, c.borderStrong, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = c.surfaceElevated.copy(alpha = 0.94f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "LIVE DIAGNOSTICS",
                    style = YouTalkType.MicroTag,
                    color = c.accentText
                )
                Text(
                    "Copy Diagnostics",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.accentText,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(c.accentSoft)
                        .clickable { onCopy(reportText) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = reportText.trimEnd(),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                lineHeight = 13.sp,
                color = c.text
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DiagChip("AEC ${if (snapshot.aecOn) "ON" else "OFF"}", snapshot.aecOn, onToggleAec)
                DiagChip("NS ${if (snapshot.nsOn) "ON" else "OFF"}", snapshot.nsOn, onToggleNs)
                DiagChip("AGC ${if (snapshot.agcOn) "ON" else "OFF"}", snapshot.agcOn, onToggleAgc)
                DiagChip(
                    if (snapshot.routeMode == AudioRouteMode.CALL_SCO) "SCO" else "A2DP",
                    true,
                    onToggleRouteMode
                )
            }
        }
    }
}

@Composable
private fun DiagChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = YouTalkTheme.colors
    Text(
        text = label,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        color = if (active) c.accentText else c.textMuted,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) c.accentSoft else c.pillInactive)
            .border(1.dp, if (active) c.accentBorder else c.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}
