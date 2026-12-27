package com.youtalk.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme

/**
 * The token set of youtalk_prototype_v2_thread.html, in Compose colours. The older names
 * (hairline, textSecondary, accentOnLight, surfaceVariant) are kept as aliases so every screen
 * reads the new matrix without a rename churn: hairline = border, textSecondary = textMuted,
 * accentOnLight = accentText, surfaceVariant = surfaceElevated.
 */
@Immutable
data class YouTalkExtraColors(
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentOnLight: Color,
    val surfaceVariant: Color,
    val borderStrong: Color,
    val textDim: Color,
    val glass: Color,
    val pillInactive: Color,
    val shimmerA: Color,
    val shimmerB: Color,
    val toggleOff: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
    val amber: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val accentGlow: Color
)

val LocalSurfaceTheme = staticCompositionLocalOf { SurfaceTheme.DARK }

val LocalYouTalkColors = staticCompositionLocalOf {
    YouTalkExtraColors(
        hairline = Color(0x14FFFFFF),
        textPrimary = Color(0xFFF4F4F6),
        textSecondary = Color(0xFF9A9AA6),
        accent = Color(0xFFFFD60A),
        onAccent = Color(0xFF141414),
        accentOnLight = Color(0xFFFFD60A),
        surfaceVariant = Color(0xFF202027),
        borderStrong = Color(0x24FFFFFF),
        textDim = Color(0xFF666672),
        glass = Color(0xD617171C),
        pillInactive = Color(0x0DFFFFFF),
        shimmerA = Color(0xFF17171C),
        shimmerB = Color(0xFF26262F),
        toggleOff = Color(0x29FFFFFF),
        danger = Color(0xFFFF453A),
        dangerSoft = Color(0x24FF453A),
        success = Color(0xFF30D158),
        amber = Color(0xFFF59E0B),
        accentSoft = Color(0x24FFD60A),
        accentBorder = Color(0x57FFD60A),
        accentGlow = Color(0x3DFFD60A)
    )
}

/** EaseOutExpo, the prototype's single motion curve. */
val YouTalkEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private const val GLIDE_MS = 450

/**
 * Two surface themes x four accents. Every surface and accent token glides over 450 ms so the
 * whole UI RGB-lerps together when the user switches theme or swatch.
 */
@Composable
fun YouTalkTheme(
    theme: SurfaceTheme,
    accent: AccentColor,
    content: @Composable () -> Unit
) {
    val surface = Palette.surface(theme)
    val tokens = Palette.accent(theme, accent)
    val spec = tween<Color>(durationMillis = GLIDE_MS, easing = YouTalkEasing)

    val background = animateColorAsState(Color(surface.background), spec, label = "background").value
    val card = animateColorAsState(Color(surface.surface), spec, label = "surface").value
    val elevated = animateColorAsState(Color(surface.surfaceElevated), spec, label = "elevated").value
    val border = animateColorAsState(Color(surface.border), spec, label = "border").value
    val borderStrong = animateColorAsState(Color(surface.borderStrong), spec, label = "borderStrong").value
    val textPrimary = animateColorAsState(Color(surface.textPrimary), spec, label = "textPrimary").value
    val textMuted = animateColorAsState(Color(surface.textMuted), spec, label = "textMuted").value
    val textDim = animateColorAsState(Color(surface.textDim), spec, label = "textDim").value
    val primary = animateColorAsState(Color(tokens.primary), spec, label = "primary").value
    val ink = animateColorAsState(Color(tokens.ink), spec, label = "ink").value
    val accentText = animateColorAsState(Color(tokens.textOnLight), spec, label = "accentText").value

    val base = if (theme == SurfaceTheme.DARK) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = primary,
        onPrimary = ink,
        background = background,
        onBackground = textPrimary,
        surface = card,
        onSurface = textPrimary,
        surfaceVariant = elevated,
        onSurfaceVariant = textMuted,
        outline = border,
        outlineVariant = border,
        secondary = primary,
        onSecondary = ink,
        error = Color(surface.danger),
        onError = Color(0xFF1A0E0C)
    )

    CompositionLocalProvider(
        LocalSurfaceTheme provides theme,
        LocalYouTalkColors provides YouTalkExtraColors(
            hairline = border,
            textPrimary = textPrimary,
            textSecondary = textMuted,
            accent = primary,
            onAccent = ink,
            accentOnLight = accentText,
            surfaceVariant = elevated,
            borderStrong = borderStrong,
            textDim = textDim,
            glass = Color(surface.glass),
            pillInactive = Color(surface.pillInactive),
            shimmerA = Color(surface.shimmerA),
            shimmerB = Color(surface.shimmerB),
            toggleOff = Color(surface.toggleOff),
            danger = Color(surface.danger),
            dangerSoft = Color(surface.dangerSoft),
            success = Color(surface.success),
            amber = Color(surface.amber),
            accentSoft = Color(tokens.soft),
            accentBorder = Color(tokens.border),
            accentGlow = Color(tokens.glow)
        )
    ) {
        MaterialTheme(colorScheme = scheme, typography = YouTalkTypography, content = content)
    }
}

/** Accent colour that stays readable on the current surface. */
@Composable
fun readableAccent(theme: SurfaceTheme): Color {
    val colors = LocalYouTalkColors.current
    return if (theme == SurfaceTheme.WARM_PAPER) colors.accentOnLight else colors.accent
}
