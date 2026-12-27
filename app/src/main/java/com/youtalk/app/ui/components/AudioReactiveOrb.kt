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
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme
import com.youtalk.app.ui.theme.LocalSurfaceTheme
import com.youtalk.app.ui.theme.YouTalkEasing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.isActive

enum class OrbMode { IDLE, LISTENING, SPEAKING, THINKING, CONNECTING, MUTED }

private fun lerp(from: Float, to: Float, t: Float) = from + (to - from) * t

/**
 * Luminous ambient-light orb — v1.0.3.
 *
 * Deliberately NOT a glossy 3D marble: there is no white specular dot and no hard opaque rim.
 * Four soft layers dissolve into the background:
 *   1. a wide ambient aura fading to transparent,
 *   2. two/three translucent breathing organic lobes,
 *   3. a feathered luminous core that ends at alpha 0,
 *   4. one or two hair-thin harmonic wave rings (or a single sweeping arc while thinking).
 *
 * Everything is drawn from two frame-clock floats read inside the Canvas draw lambda, so the orb
 * animates at display refresh rate without recomposing the screen.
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
    val deep by animateColorAsState(Color(palette.edge), glide, label = "orbDeep")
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
        var smooth = 0f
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
                    val coeff = if (target > smooth) 0.35f else 0.10f
                    smooth = (smooth + (target - smooth) * coeff).coerceIn(0f, 1f)
                    level.floatValue = smooth

                    var tEnergy = 0.18f
                    var tScale = 1f
                    var tSpeed = 1f
                    var tThink = 0f
                    var tConn = 0f
                    var tMute = 0f
                    when (mode) {
                        OrbMode.IDLE -> {
                            tEnergy = 0.18f + 0.05f * sin(time.floatValue * 1.1f)
                            tScale = 1f + 0.025f * sin(time.floatValue * 0.9f)
                            tSpeed = 0.9f
                        }
                        OrbMode.LISTENING -> {
                            tEnergy = 0.26f + smooth * 0.78f + 0.10f * sin(time.floatValue * 3.1f)
                            tScale = 0.98f + smooth * 0.12f
                            tSpeed = 1.4f + smooth * 1.4f
                        }
                        OrbMode.SPEAKING -> {
                            tEnergy = 0.42f + smooth * 0.75f
                            tScale = 1.02f + smooth * 0.14f
                            tSpeed = 2.0f + smooth * 1.5f
                        }
                        OrbMode.THINKING -> {
                            tEnergy = 0.22f
                            tScale = 0.94f
                            tSpeed = 1.5f
                            tThink = 1f
                        }
                        OrbMode.CONNECTING -> {
                            tEnergy = 0.18f + 0.06f * sin(time.floatValue * 2.0f)
                            tScale = 0.94f
                            tSpeed = 1.3f
                            tConn = 1f
                        }
                        OrbMode.MUTED -> {
                            tEnergy = 0.06f
                            tScale = 0.90f
                            tSpeed = 0.4f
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
            val t = time.floatValue
            val rms = level.floatValue
            val dim = 1f - mute.floatValue * 0.55f
            drawAmbientOrb(
                mode = mode,
                t = t,
                energy = energy.floatValue,
                scale = scale.floatValue,
                rms = rms,
                dim = dim,
                thinkAlpha = think.floatValue,
                connAlpha = conn.floatValue,
                isLight = isLight,
                hi = hi,
                mid = mid,
                deep = deep,
                halo = halo
            )
            if (progress != null) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val arcRadius = min(size.width, size.height) * 0.44f
                drawArc(
                    color = mid.copy(alpha = 0.12f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = androidx.compose.ui.geometry.Size(arcRadius * 2, arcRadius * 2),
                    style = Stroke(width = 1.2f.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = mid.copy(alpha = 0.85f),
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = androidx.compose.ui.geometry.Size(arcRadius * 2, arcRadius * 2),
                    style = Stroke(width = 1.4f.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}

private fun DrawScope.drawAmbientOrb(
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
    deep: Color,
    halo: Color
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val cx = w / 2f
    val cy = h / 2f
    val minSide = min(w, h)

    fun organic(radius: Float, amp: Float, phaseT: Float, phase: Float): Path {
        val steps = 72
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

    // 1. Outer ambient aura — dissolves into the background, zero hard rim.
    val auraRadius = minSide * 0.5f
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to halo.copy(alpha = (0.22f + rms * 0.14f) * dim),
                0.55f to mid.copy(alpha = 0.06f * dim),
                1.0f to Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = auraRadius
        ),
        radius = auraRadius,
        center = Offset(cx, cy)
    )

    // 2. Translucent breathing organic lobes (no wireframe borders).
    val lobeBase = minSide * 0.30f * scale
    val expansion = rms * 18f
    val lobes = if (mode == OrbMode.SPEAKING) 3 else 2
    for (i in 0 until lobes) {
        val phase = i * 2.1f
        val drift = if (i % 2 == 0) 1f else -1f
        val radius = lobeBase * (1f + i * 0.14f) + expansion * (0.6f + i * 0.2f)
        val path = organic(radius, 4f + energy * 10f + expansion * 0.4f, t * drift * (0.85f + i * 0.15f), phase)
        val alpha = (0.30f - i * 0.04f).coerceAtLeast(0.18f) * dim
        drawPath(
            path = path,
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to (if (i == 0) mid else hi).copy(alpha = alpha),
                    0.62f to mid.copy(alpha = alpha * 0.55f),
                    1.0f to Color.Transparent
                ),
                center = Offset(
                    cx + sin(t * 0.6f + phase) * 6f,
                    cy + cos(t * 0.5f + phase) * 6f
                ),
                radius = radius * 1.25f
            )
        )
    }

    // 3. Feathered luminous core — ends at alpha 0, so the sphere melts into the background.
    val coreRadius = minSide * 0.33f * (1f + rms * 0.22f) * scale
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to hi.copy(alpha = (if (isLight) 0.92f else 1f) * dim),
                0.48f to mid.copy(alpha = 0.96f * dim),
                0.78f to deep.copy(alpha = 0.70f * dim),
                1.0f to deep.copy(alpha = 0f)
            ),
            center = Offset(cx, cy),
            radius = coreRadius
        ),
        radius = coreRadius,
        center = Offset(cx, cy)
    )

    // 4. Hair-thin harmonic rings while listening/speaking, one sweeping arc while thinking.
    if (mode == OrbMode.LISTENING || mode == OrbMode.SPEAKING) {
        val rings = if (mode == OrbMode.SPEAKING) 2 else 1
        for (i in 0 until rings) {
            val prog = ((t * 0.30f + i * 0.5f) % 1f)
            val r = coreRadius * (1.05f + prog * (0.42f + rms * 0.20f))
            val alpha = ((1f - prog) * (0.22f + rms * 0.16f)).coerceIn(0f, 0.38f) * dim
            drawPath(
                path = organic(r, 3f + energy * 6f, t * 1.2f, i * 1.7f),
                color = mid.copy(alpha = alpha),
                style = Stroke(width = 1.2f.dp.toPx())
            )
        }
    }

    val arcAlpha = maxOf(thinkAlpha, connAlpha * 0.8f)
    if (arcAlpha > 0.02f) {
        rotate(degrees = (t * 40f), pivot = Offset(cx, cy)) {
            drawArc(
                color = mid.copy(alpha = 0.55f * arcAlpha),
                startAngle = 0f,
                sweepAngle = 96f,
                useCenter = false,
                topLeft = Offset(cx - coreRadius * 1.18f, cy - coreRadius * 1.18f),
                size = androidx.compose.ui.geometry.Size(coreRadius * 2.36f, coreRadius * 2.36f),
                style = Stroke(width = 1.3f.dp.toPx(), cap = StrokeCap.Round)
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
