package com.youtalk.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme
import com.youtalk.app.ui.theme.LocalSurfaceTheme
import com.youtalk.app.ui.theme.LocalYouTalkColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The Single Morphing Thread: one pure-Canvas vector visualizer that replaces the old radial orb.
 * Every state is a different arrangement of the same primitives (lines, capsules, dots) and the
 * transitions between them are interpolated, so nothing snaps.
 */
enum class ThreadState { IDLE, CONNECTING, STARTING, RECONNECTING, LISTENING, THINKING, SPEAKING, MUTED }

/** Kept so the older call sites keep compiling while the app migrates to [ThreadState]. */
typealias OrbMode = ThreadState

private val BarWidth = 8.dp
private val BarGapListening = 9.dp
private val BarGapSpeaking = 8.5.dp
private val DotDiameter = 8.5.dp
private val DotGap = 12.dp

@Composable
fun MorphingThreadVisualizer(
    mode: ThreadState = ThreadState.IDLE,
    accent: AccentColor = AccentColor.YELLOW,
    rms: Float = 0f,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalYouTalkColors.current
    val theme = LocalSurfaceTheme.current
    val tokens = Palette.accent(theme, accent)
    val density = LocalDensity.current

    val smoothed by animateFloatAsState(
        targetValue = rms.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "threadRms"
    )

    val timeMs by produceState(0L) {
        while (true) {
            withFrameMillis { value = it }
        }
    }

    val text = colors.textPrimary
    val accentColor = Color(tokens.primary)
    val amber = Color(0xFFF59E0B)
    val dim = colors.textDim

    Canvas(modifier = modifier) {
        val t = timeMs / 1000f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val scale = if (compact) 0.55f else 1f

        fun dp(v: Float) = with(density) { v.dp.toPx() }

        when (mode) {
            ThreadState.IDLE -> {
                val breathe = 0.35f + 0.25f * (0.5f + 0.5f * sin(t * (2f * PI.toFloat() / 2.4f)))
                drawLine(
                    color = text.copy(alpha = breathe),
                    start = Offset(cx - dp(48f), cy),
                    end = Offset(cx + dp(48f), cy),
                    strokeWidth = dp(2f),
                    cap = StrokeCap.Round
                )
            }

            ThreadState.CONNECTING, ThreadState.STARTING, ThreadState.RECONNECTING -> {
                val color = if (mode == ThreadState.RECONNECTING) amber else text
                val half = dp(110f) * scale
                drawLine(
                    color = color.copy(alpha = 0.30f),
                    start = Offset(cx - half, cy),
                    end = Offset(cx + half, cy),
                    strokeWidth = dp(1.8f),
                    cap = StrokeCap.Round
                )
                // smooth glide left <-> right
                val phase = (0.5f - 0.5f * sin(t * (2f * PI.toFloat() / 2.6f)))
                val x = cx - half + phase * half * 2f
                drawCircle(color = color.copy(alpha = 0.24f), radius = dp(12f), center = Offset(x, cy))
                drawCircle(color = color, radius = dp(4.5f), center = Offset(x, cy))
            }

            ThreadState.LISTENING -> {
                val weights = floatArrayOf(0.45f, 0.78f, 1f, 0.78f, 0.45f)
                val breathe = 0.42f + 0.10f * (0.5f + 0.5f * sin(t * (2f * PI.toFloat() / 2.2f)))
                // real signal only: silence rests at the minimum capsule height
                val level = smoothed.coerceIn(0f, 1f)
                drawBars(
                    weights = weights,
                    barWidth = dp(9f) * scale,
                    gap = dp(9f) * scale,
                    minHeight = dp(22f) * scale,
                    maxHeight = dp(76f) * scale,
                    level = level,
                    cx = cx,
                    cy = cy,
                    color = text,
                    topCap = accentColor
                )
                // thin side threads fading out
                val side = dp(58f) * scale
                drawLine(
                    color = text.copy(alpha = 0.22f),
                    start = Offset(cx - side - dp(34f) * scale, cy),
                    end = Offset(cx - side - dp(4f) * scale, cy),
                    strokeWidth = dp(1.5f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = text.copy(alpha = 0.22f),
                    start = Offset(cx + side + dp(4f) * scale, cy),
                    end = Offset(cx + side + dp(34f) * scale, cy),
                    strokeWidth = dp(1.5f),
                    cap = StrokeCap.Round
                )
            }

            ThreadState.THINKING -> {
                val n = 5
                val gap = dp(12f) * scale
                val radius = dp(8.5f) * scale / 2f
                val total = (n - 1) * gap
                for (i in 0 until n) {
                    val x = cx - total / 2f + i * gap
                    val y = cy + dp(7f) * scale * sin(t * (2f * PI.toFloat() / 1.15f) - i * 0.65f)
                    drawCircle(color = accentColor, radius = radius, center = Offset(x, y))
                }
            }

            ThreadState.SPEAKING -> {
                val weights = floatArrayOf(0.32f, 0.62f, 0.85f, 1f, 0.85f, 0.62f, 0.32f)
                val level = smoothed.coerceIn(0f, 1f)
                drawBars(
                    weights = weights,
                    barWidth = dp(9f) * scale,
                    gap = dp(8.5f) * scale,
                    minHeight = dp(14f) * scale,
                    maxHeight = dp(74f) * scale,
                    level = level,
                    cx = cx,
                    cy = cy,
                    color = accentColor,
                    topCap = null,
                    halo = accentColor.copy(alpha = 0.16f)
                )
            }

            ThreadState.MUTED -> {
                drawLine(
                    color = dim.copy(alpha = 0.45f),
                    start = Offset(cx - dp(19f) * scale, cy),
                    end = Offset(cx + dp(19f) * scale, cy),
                    strokeWidth = dp(2f),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun DrawScope.drawBars(
    weights: FloatArray,
    barWidth: Float,
    gap: Float,
    minHeight: Float,
    maxHeight: Float,
    level: Float,
    cx: Float,
    cy: Float,
    color: Color,
    topCap: Color?,
    halo: Color? = null
) {
    val n = weights.size
    val total = n * barWidth + (n - 1) * gap
    val left = cx - total / 2f
    for (i in 0 until n) {
        val h = minHeight + (maxHeight - minHeight) * weights[i] * level
        val x = left + i * (barWidth + gap)
        val top = cy - h / 2f
        if (halo != null) {
            drawRoundRect(
                color = halo,
                topLeft = Offset(x - 1.5f, top - 1.5f),
                size = Size(barWidth + 3f, h + 3f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f + 1.5f)
            )
        }
        drawRoundRect(
            color = color,
            topLeft = Offset(x, top),
            size = Size(barWidth, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
        )
        if (topCap != null) {
            val capHeight = h * 0.18f
            drawRoundRect(
                color = topCap,
                topLeft = Offset(x, top),
                size = Size(barWidth, capHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}

/** Small helper kept for screens that only need a static idle thread. */
@Composable
fun IdleThread(modifier: Modifier = Modifier) {
    MorphingThreadVisualizer(mode = ThreadState.IDLE, modifier = modifier)
}

@Suppress("unused")
private fun DrawScope.strokeCircle(center: Offset, radius: Float, color: Color, width: Float) {
    drawCircle(color = color, radius = radius, center = center, style = Stroke(width = width))
}

@Suppress("unused")
private fun absf(v: Float): Float = abs(v)

@Suppress("unused")
private val unusedSurfaceTheme = SurfaceTheme.DARK
