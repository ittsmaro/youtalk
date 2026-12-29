package com.maro.youtalk.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maro.youtalk.data.ThreadVisualState
import com.maro.youtalk.ui.theme.EaseOutExpo
import com.maro.youtalk.ui.theme.YouTalkTheme
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Single Morphing Thread visualizer built purely with Compose Canvas vector primitives.
 * Zero circular orbs, zero bitmaps, zero fake breathing/sine loops on Listening/Speaking bars.
 * Listening and Speaking capsule heights are driven strictly by real dBFS-mapped RMS levels.
 */
@Composable
fun MorphingThreadVisualizer(
    state: ThreadVisualState,
    micLevelProvider: () -> Float,
    aiLevelProvider: () -> Float,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
    scale: Float = 1.0f
) {
    val colors = YouTalkTheme.colors
    val accent by animateColorAsState(colors.accent, tween(360, easing = EaseOutExpo), label = "threadAccent")
    val fg = colors.text
    val muted = colors.textMuted
    val dim = colors.textDim
    val borderStrong = colors.borderStrong
    val amber = colors.amber

    val morphSpec = tween<Float>(durationMillis = 320, easing = EaseOutExpo)
    val wIdle by animateFloatAsState(if (state == ThreadVisualState.IDLE) 1f else 0f, morphSpec, label = "wIdle")
    val wConn by animateFloatAsState(
        if (state == ThreadVisualState.CONNECTING || state == ThreadVisualState.STARTING || state == ThreadVisualState.RECONNECTING) 1f else 0f,
        morphSpec, label = "wConn"
    )
    val wListen by animateFloatAsState(if (state == ThreadVisualState.LISTENING) 1f else 0f, morphSpec, label = "wListen")
    val wThink by animateFloatAsState(if (state == ThreadVisualState.THINKING) 1f else 0f, morphSpec, label = "wThink")
    val wSpeak by animateFloatAsState(if (state == ThreadVisualState.SPEAKING) 1f else 0f, morphSpec, label = "wSpeak")
    val wMuted by animateFloatAsState(if (state == ThreadVisualState.MUTED) 1f else 0f, morphSpec, label = "wMuted")

    var phaseSec by remember { mutableFloatStateOf(0f) }
    var micLevel by remember { mutableFloatStateOf(0f) }
    var aiLevel by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phaseSec += dt
                }
                lastNanos = now
                micLevel = micLevelProvider().coerceIn(0f, 1f)
                aiLevel = aiLevelProvider().coerceIn(0f, 1f)
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val dp = density

        // 1. IDLE: calm thin horizontal line (96dp, 2dp stroke)
        if (wIdle > 0.01f) {
            val halfW = (96f * scale * dp) / 2f
            drawLine(
                color = muted.copy(alpha = 0.42f * wIdle),
                start = Offset(cx - halfW, cy),
                end = Offset(cx + halfW, cy),
                strokeWidth = 2f * dp,
                cap = StrokeCap.Round
            )
        }

        // 2. CONNECTING / STARTING / RECONNECTING: continuous thread + gliding glowing dot
        if (wConn > 0.01f) {
            val halfW = (220f * scale * dp) / 2f
            val isReconnect = state == ThreadVisualState.RECONNECTING
            val dotColor = if (isReconnect) amber else fg
            drawLine(
                color = borderStrong.copy(alpha = 0.9f * wConn),
                start = Offset(cx - halfW, cy),
                end = Offset(cx + halfW, cy),
                strokeWidth = 1.8f * dp,
                cap = StrokeCap.Round
            )
            val travel = sin(phaseSec * 2.4f) * (halfW * 0.80f)
            val px = cx + travel
            drawCircle(
                color = dotColor.copy(alpha = 0.24f * wConn),
                radius = 12f * scale * dp,
                center = Offset(px, cy)
            )
            drawCircle(
                color = dotColor.copy(alpha = wConn),
                radius = 4.5f * scale * dp,
                center = Offset(px, cy)
            )
        }

        // 3. LISTENING: 5 symmetrical neutral capsules with subtle accent top-cap (~18%) + side threads
        // Driven strictly by real micLevel (rests at 14dp when signal ~0)
        if (wListen > 0.01f) {
            val barW = 8f * scale * dp
            val gap = 9f * scale * dp
            val weights = floatArrayOf(0.45f, 0.78f, 1.0f, 0.78f, 0.45f)
            val clusterW = weights.size * barW + (weights.size - 1) * gap
            val minH = 14f * scale * dp
            val maxH = 68f * scale * dp
            val sideGap = 12f * scale * dp
            val sideLen = 58f * scale * dp

            // Left & right fading horizontal threads
            val lEnd = cx - clusterW / 2f - sideGap
            val lStart = max(0f, lEnd - sideLen)
            if (lEnd > lStart) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, muted.copy(alpha = 0.35f * wListen)),
                        startX = lStart,
                        endX = lEnd
                    ),
                    start = Offset(lStart, cy),
                    end = Offset(lEnd, cy),
                    strokeWidth = 1.5f * dp,
                    cap = StrokeCap.Round
                )
            }
            val rStart = cx + clusterW / 2f + sideGap
            val rEnd = (rStart + sideLen).coerceAtMost(size.width)
            if (rEnd > rStart) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(muted.copy(alpha = 0.35f * wListen), Color.Transparent),
                        startX = rStart,
                        endX = rEnd
                    ),
                    start = Offset(rStart, cy),
                    end = Offset(rEnd, cy),
                    strokeWidth = 1.5f * dp,
                    cap = StrokeCap.Round
                )
            }

            for (i in weights.indices) {
                val x = cx - clusterW / 2f + i * (barW + gap)
                val barH = (minH + (maxH - minH) * micLevel * weights[i]) * wListen
                val top = cy - barH / 2f
                val corner = CornerRadius(barW / 2f, barW / 2f)

                drawRoundRect(
                    color = fg.copy(alpha = 0.94f * wListen),
                    topLeft = Offset(x, top),
                    size = Size(barW, barH),
                    cornerRadius = corner
                )
                val capH = (barH * 0.18f).coerceAtLeast(3f * dp)
                drawRoundRect(
                    color = accent.copy(alpha = 0.92f * wListen),
                    topLeft = Offset(x, top),
                    size = Size(barW, capH),
                    cornerRadius = corner
                )
            }
        }

        // 4. THINKING: 5 smooth undulating accent dots (1.15s loop, ±7dp amplitude, 0.65 rad step)
        if (wThink > 0.01f) {
            val count = 5
            val diam = 8.5f * scale * dp
            val radius = diam / 2f
            val gap = 12f * scale * dp
            val totalW = count * diam + (count - 1) * gap
            val ampY = 7f * scale * dp
            val omega = (2.0 * PI / 1.15).toFloat()

            for (i in 0 until count) {
                val x = cx - totalW / 2f + radius + i * (diam + gap)
                val wave = sin(phaseSec * omega - i * 0.65f)
                val y = cy + wave * ampY
                val alpha = (0.68f + 0.32f * ((wave + 1f) / 2f)) * wThink
                drawCircle(
                    color = accent.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(x, y)
                )
            }
        }

        // 5. SPEAKING: 7 symmetrical accent capsules with soft halo (16% alpha)
        // Driven strictly by real aiLevel from AudioTrack playback thread
        if (wSpeak > 0.01f) {
            val barW = 8f * scale * dp
            val gap = 8.5f * scale * dp
            val weights = floatArrayOf(0.32f, 0.62f, 0.85f, 1.0f, 0.85f, 0.62f, 0.32f)
            val clusterW = weights.size * barW + (weights.size - 1) * gap
            val minH = 14f * scale * dp
            val maxH = 74f * scale * dp

            for (i in weights.indices) {
                val x = cx - clusterW / 2f + i * (barW + gap)
                val barH = (minH + (maxH - minH) * aiLevel * weights[i]) * wSpeak
                val top = cy - barH / 2f
                val corner = CornerRadius(barW / 2f, barW / 2f)

                drawRoundRect(
                    color = accent.copy(alpha = 0.16f * wSpeak),
                    topLeft = Offset(x - 3f * dp, top - 3f * dp),
                    size = Size(barW + 6f * dp, barH + 6f * dp),
                    cornerRadius = CornerRadius((barW + 6f * dp) / 2f, (barW + 6f * dp) / 2f)
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.96f * wSpeak),
                    topLeft = Offset(x, top),
                    size = Size(barW, barH),
                    cornerRadius = corner
                )
            }
        }

        // 6. MUTED / PAUSED: one short flat dim dash (38dp, 2dp stroke, 45% alpha)
        if (wMuted > 0.01f) {
            val halfW = (38f * scale * dp) / 2f
            drawLine(
                color = dim.copy(alpha = 0.45f * wMuted),
                start = Offset(cx - halfW, cy),
                end = Offset(cx + halfW, cy),
                strokeWidth = 2f * dp,
                cap = StrokeCap.Round
            )
        }
    }
}
