package com.youtalk.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.OrbPalette
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme
import com.youtalk.app.ui.theme.LocalSurfaceTheme
import com.youtalk.app.ui.theme.YouTalkEasing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.isActive

enum class OrbMode { IDLE, LISTENING, SPEAKING, THINKING, CONNECTING, MUTED }

private fun lerp(from: Float, to: Float, t: Float) = from + (to - from) * t

/**
 * Direct Compose port of the fluid orb in youtalk_prototype_v2.html.
 *
 * Warm luminous layers (no muddy olive): wide ambient bloom, two counter-rotating organic blobs,
 * expanding harmonic wave halos while listening/speaking, tapered orbital arcs while
 * thinking/connecting, and a tactile spherical core with a top-left highlight.
 *
 * Everything animates in a single Canvas draw phase driven by withFrameNanos, so it runs at the
 * display refresh rate without recomposing the screen.
 */
@Composable
fun AudioReactiveOrb(
    mode: OrbMode,
    accent: AccentColor,
    modifier: Modifier = Modifier,
    theme: SurfaceTheme? = null,
    micLevel: () -> Float = { 0f },
    playbackLevel: () -> Float = { 0f },
    progress: Float? = null
) {
    val palette = Palette.orb(accent)
    val glide = tween<Color>(durationMillis = 450, easing = YouTalkEasing)
    val hi by animateColorAsState(Color(palette.hi), glide, label = "orbHi")
    val mid by animateColorAsState(Color(palette.mid), glide, label = "orbMid")
    val edge by animateColorAsState(Color(palette.edge), glide, label = "orbEdge")
    val halo by animateColorAsState(Color(palette.halo), glide, label = "orbHalo")
    val isLight = (theme ?: LocalSurfaceTheme.current) == SurfaceTheme.WARM_PAPER

    val time = remember { mutableFloatStateOf(0f) }
    val energy = remember { mutableFloatStateOf(0.22f) }
    val scale = remember { mutableFloatStateOf(1f) }
    val think = remember { mutableFloatStateOf(0f) }
    val conn = remember { mutableFloatStateOf(0f) }
    val mute = remember { mutableFloatStateOf(0f) }
    val level = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(mode) {
        var last = 0L
        var smoothLevel = 0f
        while (isActive) {
            withFrameNanos { now ->
                if (last == 0L) {
                    last = now
                } else {
                    val dt = ((now - last).coerceAtLeast(0L)) / 1_000_000_000f
                    last = now
                    val target = when (mode) {
                        OrbMode.LISTENING -> micLevel()
                        OrbMode.SPEAKING -> playbackLevel()
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    // Asymmetric smoothing: fast attack, gentle decay.
                    val coeff = if (target > smoothLevel) 0.35f else 0.10f
                    smoothLevel = (smoothLevel + (target - smoothLevel) * coeff).coerceIn(0f, 1f)
                    level.floatValue = smoothLevel

                    var tEnergy = 0.18f
                    var tScale = 1f
                    var tSpeed = 1f
                    var tThink = 0f
                    var tConn = 0f
                    var tMute = 0f
                    when (mode) {
                        OrbMode.IDLE -> {
                            tEnergy = 0.20f + 0.08f * sin(time.floatValue * 1.4f)
                            tScale = 1f + 0.04f * sin(time.floatValue * 1.1f)
                            tSpeed = 1.05f
                        }
                        OrbMode.LISTENING -> {
                            tEnergy = 0.26f + smoothLevel * 0.78f + 0.12f * sin(time.floatValue * 3.1f)
                            tScale = 0.98f + smoothLevel * 0.12f
                            tSpeed = 1.4f + smoothLevel * 1.4f
                        }
                        OrbMode.SPEAKING -> {
                            val syllable = abs(sin(time.floatValue * 3.4f) * cos(time.floatValue * 1.9f))
                            tEnergy = 0.42f + smoothLevel * 0.75f + syllable * 0.45f
                            tScale = 1.02f + smoothLevel * 0.14f + syllable * 0.05f
                            tSpeed = 2.0f + smoothLevel * 1.5f
                        }
                        OrbMode.THINKING -> {
                            tEnergy = 0.22f
                            tScale = 0.90f
                            tSpeed = 1.65f
                            tThink = 1f
                        }
                        OrbMode.CONNECTING -> {
                            tEnergy = 0.20f + 0.10f * sin(time.floatValue * 2.2f)
                            tScale = 0.92f
                            tSpeed = 1.45f
                            tConn = 1f
                        }
                        OrbMode.MUTED -> {
                            tEnergy = 0.08f
                            tScale = 0.87f
                            tSpeed = 0.45f
                            tMute = 1f
                        }
                    }
                    energy.floatValue = lerp(energy.floatValue, tEnergy, 0.09f)
                    scale.floatValue = lerp(scale.floatValue, tScale, 0.08f)
                    think.floatValue = lerp(think.floatValue, tThink, 0.08f)
                    conn.floatValue = lerp(conn.floatValue, tConn, 0.08f)
                    mute.floatValue = lerp(mute.floatValue, tMute, 0.08f)
                    time.floatValue += dt * tSpeed
                }
            }
        }
    }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Reading these frame states inside the draw lambda is what invalidates only draw.
            val t = time.floatValue
            val e = energy.floatValue
            val s = scale.floatValue
            val rms = level.floatValue
            val dim = 1f - mute.floatValue * 0.58f
            drawFluidOrb(
                mode = mode,
                t = t,
                energy = e,
                scale = s,
                rms = rms,
                dim = dim,
                thinkAlpha = think.floatValue,
                connAlpha = conn.floatValue,
                isLight = isLight,
                hi = hi,
                mid = mid,
                edge = edge,
                halo = halo
            )
            if (progress != null) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val arcRadius = min(size.width, size.height) * 0.44f
                drawArc(
                    color = mid.copy(alpha = 0.16f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = androidx.compose.ui.geometry.Size(arcRadius * 2, arcRadius * 2),
                    style = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = mid,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = androidx.compose.ui.geometry.Size(arcRadius * 2, arcRadius * 2),
                    style = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

private fun DrawScope.drawFluidOrb(
    mode: OrbMode,
    t: Float,
    energy: Float,
    scale: Float,
    rms: Float,
    dim: Float,
    thinkAlpha: Float,
    connAlpha: Float,
    isLight: Boolean,
    hi: Color,
    mid: Color,
    edge: Color,
    halo: Color
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val cx = w / 2f
    val cy = h / 2f
    val minSide = min(w, h)
    val baseR = minSide * 0.275f * scale

    fun organicPath(radius: Float, amp: Float, phaseT: Float, phase: Float): Path {
        val steps = 84
        val path = Path()
        for (i in 0..steps) {
            val ang = (i.toFloat() / steps) * (PI.toFloat() * 2f)
            val h1 = sin(3f * ang + phaseT + phase) * 0.55f
            val h2 = sin(5f * ang - phaseT * 1.3f + phase * 0.7f) * 0.30f
            val h3 = cos(2f * ang + phaseT * 0.8f) * 0.15f
            val r = radius + (h1 + h2 + h3) * amp
            val x = cx + cos(ang) * r
            val y = cy + sin(ang) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    // 1. Wide soft ambient bloom (never olive).
    val bloomR = minSide * 0.495f
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to halo.copy(alpha = (if (isLight) 0.34f else 0.36f) * dim),
                0.42f to edge.copy(alpha = (if (isLight) 0.12f else 0.16f) * dim),
                0.76f to edge.copy(alpha = 0.03f * dim),
                1.0f to edge.copy(alpha = 0f)
            ),
            center = Offset(cx, cy),
            radius = bloomR
        ),
        radius = bloomR,
        center = Offset(cx, cy)
    )

    // 2. Two counter-rotating organic blobs.
    val blobAmp = (2.6f + energy * (minSide * 0.052f)) * dim
    drawPath(
        path = organicPath(baseR * 1.18f, blobAmp * 1.15f, t * 0.9f, 0.6f),
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to mid.copy(alpha = 0.22f * dim),
                0.65f to edge.copy(alpha = 0.14f * dim),
                1.0f to edge.copy(alpha = 0f)
            ),
            center = Offset(cx, cy),
            radius = baseR * 1.38f
        )
    )
    drawPath(
        path = organicPath(baseR * 1.07f, blobAmp * 0.88f, -t * 1.15f, 2.1f),
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to hi.copy(alpha = 0.24f * dim),
                0.58f to mid.copy(alpha = 0.22f * dim),
                1.0f to edge.copy(alpha = 0f)
            ),
            center = Offset(cx, cy),
            radius = baseR * 1.24f
        )
    )

    // 3. Expanding harmonic wave halos while listening / speaking.
    if (mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING) {
        val waves = if (mode == OrbMode.SPEAKING) 2 else 1
        for (i in 0 until waves) {
            val prog = ((t * 0.42f + i * 0.5f) % 1f)
            val r = baseR * (1.06f + prog * (0.48f + rms * 0.18f))
            val alpha = (1f - prog) * (0.28f + energy * 0.18f) * dim
            drawPath(
                path = organicPath(r, blobAmp * 0.55f, t * 1.3f, i * 1.8f),
                color = mid.copy(alpha = alpha.coerceIn(0f, 1f)),
                style = Stroke(width = 1.6f.dp.toPx() * (1f - prog * 0.4f))
            )
        }
    }

    // 4. Tapered rotating orbital arcs while thinking / connecting.
    val arcAlpha = maxOf(thinkAlpha, connAlpha * 0.85f)
    if (arcAlpha > 0.02f) {
        rotate(degrees = (t * 1.45f) * (180f / PI.toFloat()), pivot = Offset(cx, cy)) {
            drawArc(
                color = mid.copy(alpha = 0.86f * arcAlpha),
                startAngle = 0f,
                sweepAngle = 180f * (if (connAlpha > 0.4f) 0.52f else 0.72f),
                useCenter = false,
                topLeft = Offset(cx - baseR * 1.42f, cy - baseR * 1.42f),
                size = androidx.compose.ui.geometry.Size(baseR * 2.84f, baseR * 2.84f),
                style = Stroke(width = 2.6f.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = if (isLight) {
                    Color(0xFF17171A).copy(alpha = 0.26f * arcAlpha)
                } else {
                    Color(0xFFF5F5F7).copy(alpha = 0.34f * arcAlpha)
                },
                startAngle = 180f,
                sweepAngle = 180f * 0.36f,
                useCenter = false,
                topLeft = Offset(cx - baseR * 1.42f, cy - baseR * 1.42f),
                size = androidx.compose.ui.geometry.Size(baseR * 2.84f, baseR * 2.84f),
                style = Stroke(width = 1.8f.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    // 5. Tactile luminous core with a top-left highlight.
    val coreAmp = (1.1f + energy * (minSide * 0.022f)) * dim
    val corePath = organicPath(baseR, coreAmp, t * 1.15f, 0.2f)
    val coreCenter = Offset(cx - baseR * 0.30f, cy - baseR * 0.32f)
    val coreBrush = if (mode == OrbMode.MUTED) {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to (if (isLight) Color(0xFFE6E2D9) else Color(0xFF4E4E5A)),
                0.55f to (if (isLight) Color(0xFFCFCAC0) else Color(0xFF31313A)),
                1.0f to (if (isLight) Color(0xFFB7B2A8) else Color(0xFF1E1E24))
            ),
            center = coreCenter,
            radius = baseR * 1.12f
        )
    } else {
        Brush.radialGradient(
            colorStops = arrayOf(0.0f to hi, 0.42f to mid, 1.0f to edge),
            center = coreCenter,
            radius = baseR * 1.12f
        )
    }
    drawPath(path = corePath, brush = coreBrush)
}

/** Convenience: 0..1 progress for a round timer. */
fun roundProgress(remainingMs: Long, totalMs: Long): Float {
    if (totalMs <= 0L) return 0f
    val fraction = remainingMs.toFloat() / totalMs.toFloat()
    return (1f - fraction).coerceIn(0f, 1f)
}
