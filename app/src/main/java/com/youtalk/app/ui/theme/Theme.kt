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

@Immutable
data class YouTalkExtraColors(
    val hairline: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentOnLight: Color,
    val surfaceVariant: Color
)

val LocalSurfaceTheme = staticCompositionLocalOf { SurfaceTheme.DARK }

val LocalYouTalkColors = staticCompositionLocalOf {
    YouTalkExtraColors(
        hairline = Color(0xFF2A2A2F),
        textSecondary = Color(0xFF9A9AA3),
        accent = Color(0xFFFFD60A),
        onAccent = Color(0xFF141414),
        accentOnLight = Color(0xFF8F7300),
        surfaceVariant = Color(0xFF202024)
    )
}

val YouTalkEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private const val GLIDE_MS = 450

/**
 * Two surface themes x four accents. Every surface and accent token glides over 450 ms so the
 * whole UI (and the orb) RGB-lerps together when the user switches theme or swatch.
 */
@Composable
fun YouTalkTheme(
    theme: SurfaceTheme,
    accent: AccentColor,
    content: @Composable () -> Unit
) {
    val surface = Palette.surface(theme)
    val tokens = Palette.accent(accent)
    val spec = tween<Color>(durationMillis = GLIDE_MS, easing = YouTalkEasing)

    val background = animateColorAsState(Color(surface.background), spec, label = "background").value
    val card = animateColorAsState(Color(surface.surface), spec, label = "surface").value
    val variant = animateColorAsState(Color(surface.surfaceVariant), spec, label = "variant").value
    val hairline = animateColorAsState(Color(surface.hairline), spec, label = "hairline").value
    val textPrimary = animateColorAsState(Color(surface.textPrimary), spec, label = "textPrimary").value
    val textSecondary = animateColorAsState(Color(surface.textSecondary), spec, label = "textSecondary").value
    val primary = animateColorAsState(Color(tokens.primary), spec, label = "primary").value
    val onPrimary = animateColorAsState(Color(tokens.onPrimary), spec, label = "onPrimary").value
    val accentOnLight = animateColorAsState(Color(tokens.textOnLight), spec, label = "textOnLight").value

    val base = if (theme == SurfaceTheme.DARK) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = primary,
        onPrimary = onPrimary,
        background = background,
        onBackground = textPrimary,
        surface = card,
        onSurface = textPrimary,
        surfaceVariant = variant,
        onSurfaceVariant = textSecondary,
        outline = hairline,
        outlineVariant = hairline,
        secondary = primary,
        onSecondary = onPrimary,
        error = Color(0xFFFF6B57),
        onError = Color(0xFF1A0E0C)
    )

    CompositionLocalProvider(
        LocalSurfaceTheme provides theme,
        LocalYouTalkColors provides YouTalkExtraColors(
            hairline = hairline,
            textSecondary = textSecondary,
            accent = primary,
            onAccent = onPrimary,
            accentOnLight = accentOnLight,
            surfaceVariant = variant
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
