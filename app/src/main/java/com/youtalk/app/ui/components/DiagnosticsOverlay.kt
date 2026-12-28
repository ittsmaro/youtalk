package com.youtalk.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youtalk.app.audio.RouteMode
import com.youtalk.app.audio.RouterState
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.network.EvalResult
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkType

/**
 * The live overlay the spec asks for: real values, no decoration.
 *
 * It prints the literal model ids, the route the platform actually took, the effect states,
 * the two signal levels, the playback queue and the last evaluation attempt by attempt, and it
 * can copy the whole thing so a tester can paste it into a message.
 */
@Composable
fun DiagnosticsOverlay(
    router: RouterState,
    micLevel: Float,
    aiLevel: Float,
    socketState: String,
    closeCode: Int,
    bufferedMs: Int,
    underruns: Int,
    micFramesSent: Int,
    lastEval: EvalResult?,
    muted: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalYouTalkColors.current
    val clipboard = LocalClipboardManager.current
    val text = buildString {
        appendLine("Live: ${GeminiConfig.LIVE_MODEL_ID} · Eval: ${GeminiConfig.EVAL_MODEL_ID}")
        appendLine("Route: ${router.route} · ${router.mode} · mode=${router.audioMode}")
        appendLine("spk=${router.speakerOn} sco=${router.scoOn} scoState=${router.scoState} vol=${router.volume}/${router.volumeMax}")
        appendLine("Signal: mic=${fmt(micLevel)} ai=${fmt(aiLevel)}${if (muted) " (muted)" else ""}")
        appendLine("WS: $socketState${if (closeCode != 0) " · close=$closeCode" else ""}")
        appendLine("Playback: queue=${bufferedMs}ms underruns=$underruns frames=$micFramesSent")
        appendLine(
            "Last eval: " + (
                lastEval?.let { "${it.status} · ${it.attempts.lastOrNull()?.elapsedMs ?: 0}ms · ${it.modelUsed ?: "-"} · attempts=${it.attempts.size}" }
                    ?: "none yet"
                )
        )
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.glass)
            .border(1.dp, colors.hairline, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        text.trimEnd().lines().forEach { line ->
            Text(
                text = line,
                style = YouTalkType.body.copy(fontSize = 9.sp),
                color = colors.textSecondary
            )
        }
        Row(
            modifier = Modifier
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { clipboard.setText(AnnotatedString(text)) }
                .background(colors.pillInactive)
                .border(1.dp, colors.hairline, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Copy Diagnostics",
                style = YouTalkType.body.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(0.dp)
            )
        }
    }
}

private fun fmt(value: Float): String = String.format("%.2f", value)
