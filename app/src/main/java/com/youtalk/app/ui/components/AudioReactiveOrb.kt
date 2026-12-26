package com.youtalk.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.isActive
import androidx.compose.runtime.withFrameNanos

enum class OrbState { IDLE, LISTENING, SPEAKING, THINKING }

/**
 * 60 fps audio-reactive orb drawn entirely inside a single Canvas.
 * The frame clock writes two Float states that are read only in the draw phase, so the orb
 * never triggers a Compose recomposition while it animates.
 * Android 10-safe: layered radial gradients instead of RenderEffect blur.
 */
@Composable
fun AudioReactiveOrb(
    state: OrbState,
    accent: Color,
    modifier: Modifier = Modifier,
    level: () -> Float = { 0f },
    progress: Float? = null
) {
    val phase = remember { mutableFloatStateOf(0f) }
    val smoothLevel = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state) {
        var lastFrame = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (lastFrame != 0L) {
                    val dt = ((now - lastFrame).coerceAtLeast(0L)) / 1_000_000_000f
                    phase.floatValue += dt
                    val target = level().coerceIn(0f, 1f)
                    smoothLevel.floatValue += (target - smoothLevel.floatValue) * 0.18f
                }
                lastFrame = now
            }
        }
    }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = phase.floatValue
            val amp = smoothLevel.floatValue
            val center = Offset(size.width / 2f, size.height / 2f)
            val base = size.minDimension * 0.26f

            val breath = when (state) {
                OrbState.IDLE -> 1f + 0.035f * sin(t * 1.1f)
                OrbState.LISTENING -> 1f + 0.10f * amp + 0.02f * sin(t * 2.4f)
                OrbState.SPEAKING -> 1f + 0.16f * amp + 0.03f * sin(t * 3.6f)
                OrbState.THINKING -> 1f + 0.05f * sin(t * 0.9f)
            }
            val radius = base * breath

            // Atmospheric glow: three stacked radial gradients.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.30f), Color.Transparent),
                    center = center,
                    radius = radius * 2.6f
                ),
                radius = radius * 2.6f,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.45f), Color.Transparent),
                    center = center,
                    radius = radius * 1.55f
                ),
                radius = radius * 1.55f,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.95f),
                        accent.copy(alpha = 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            // Harmonic breathing rings.
            val rings = if (state == OrbState.SPEAKING) 3 else 2
            for (i in 0 until rings) {
                val wobble = sin(t * (1.6f + i * 0.7f) + i) * (0.05f + amp * 0.12f)
                val ringRadius = radius * (1.18f + i * 0.16f + wobble)
                drawCircle(
                    color = accent.copy(alpha = (0.30f - i * 0.07f).coerceAtLeast(0.06f)),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = (2.2f - i * 0.5f).dp.toPx())
                )
            }

            if (state == OrbState.THINKING) {
                rotate(degrees = (t * 120f) % 360f, pivot = center) {
                    drawArc(
                        color = accent.copy(alpha = 0.85f),
                        startAngle = 0f,
                        sweepAngle = 78f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius * 1.3f, center.y - radius * 1.3f),
                        size = Size(radius * 2.6f, radius * 2.6f),
                        style = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            if (progress != null) {
                val arcSize = radius * 2.85f
                drawArc(
                    color = accent.copy(alpha = 0.16f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcSize / 2f, center.y - arcSize / 2f),
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(center.x - arcSize / 2f, center.y - arcSize / 2f),
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Inner core highlight.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.20f + amp * 0.25f), Color.Transparent),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.3f),
                    radius = radius * 0.75f
                ),
                radius = radius * 0.75f,
                center = center
            )
        }
    }
}

/** Convenience: 0..1 progress for a round timer. */
fun roundProgress(remainingMs: Long, totalMs: Long): Float {
    if (totalMs <= 0L) return 0f
    val fraction = remainingMs.toFloat() / totalMs.toFloat()
    return (1f - fraction).coerceIn(0f, 1f)
}

private fun Double.toFloatPi(): Float = (this / PI).toFloat()
