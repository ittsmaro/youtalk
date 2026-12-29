package com.maro.youtalk.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.maro.youtalk.R
import com.maro.youtalk.data.AccentKey
import com.maro.youtalk.data.SurfaceTheme

val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Offline static Inter font family (SIL OFL 1.1).
 * Place static TTF files in app/src/main/res/font/.
 */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold)
)

object YouTalkType {
    val Wordmark = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        letterSpacing = (-0.04).em
    )
    val HomeGreeting = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 29.sp,
        lineHeight = (29 * 1.15f).sp,
        letterSpacing = (-0.035).em
    )
    val PlacementMetric = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = (30 * 1.1f).sp,
        letterSpacing = (-0.035).em,
        fontFeatureSettings = "tnum"
    )
    val SetupHeadline = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        letterSpacing = (-0.03).em
    )
    val ScreenTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        letterSpacing = (-0.03).em
    )
    val PlacementCue = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.5.sp,
        lineHeight = (19.5 * 1.38f).sp,
        letterSpacing = (-0.025).em
    )
    val SettingsHeader = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
        letterSpacing = (-0.02).em
    )
    val PrimaryCta = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp,
        letterSpacing = (-0.015).em
    )
    val SecondaryButton = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp
    )
    val LiveState = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = (-0.01).em
    )
    val PlacementHeader = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        letterSpacing = (-0.015).em
    )
    val TopicInput = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp
    )
    val Body = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = (13.5 * 1.48f).sp
    )
    val BodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = (13.5 * 1.48f).sp
    )
    val Segmented = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.5.sp
    )
    val SectionTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 0.05.em
    )
    val CardLabel = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        letterSpacing = 0.05.em
    )
    val MicroTag = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 0.05.em
    )
}

@Immutable
data class YouTalkPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val borderStrong: Color,
    val text: Color,
    val textMuted: Color,
    val textDim: Color,
    val glass: Color,
    val pillInactive: Color,
    val shimmerA: Color,
    val shimmerB: Color,
    val toggleOff: Color,
    val accent: Color,
    val accentInk: Color,
    val accentText: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val accentGlow: Color,
    val danger: Color = Color(0xFFFF453A),
    val dangerSoft: Color = Color(0x24FF453A),
    val success: Color = Color(0xFF30D158),
    val amber: Color = Color(0xFFF59E0B)
)

private data class AccentTokens(
    val accent: Color,
    val ink: Color,
    val text: Color,
    val soft: Color,
    val border: Color,
    val glow: Color
)

fun paletteFor(theme: SurfaceTheme, accent: AccentKey): YouTalkPalette {
    val isDark = theme == SurfaceTheme.DARK
    return if (isDark) {
        val tok = when (accent) {
            AccentKey.YELLOW -> AccentTokens(
                Color(0xFFFFD60A), Color(0xFF141414), Color(0xFFFFD60A),
                Color(0x24FFD60A), Color(0x57FFD60A), Color(0x3DFFD60A)
            )
            AccentKey.TEAL -> AccentTokens(
                Color(0xFF2DD4BF), Color(0xFF062825), Color(0xFF2DD4BF),
                Color(0x242DD4BF), Color(0x572DD4BF), Color(0x3D2DD4BF)
            )
            AccentKey.BLUE -> AccentTokens(
                Color(0xFF5EA0FF), Color(0xFF081B36), Color(0xFF5EA0FF),
                Color(0x245EA0FF), Color(0x575EA0FF), Color(0x3D5EA0FF)
            )
            AccentKey.CORAL -> AccentTokens(
                Color(0xFFFF7A59), Color(0xFF220A04), Color(0xFFFF7A59),
                Color(0x26FF7A59), Color(0x59FF7A59), Color(0x40FF7A59)
            )
        }
        YouTalkPalette(
            isDark = true,
            bg = Color(0xFF0D0D10),
            surface = Color(0xFF17171C),
            surfaceElevated = Color(0xFF202027),
            border = Color(0x14FFFFFF),
            borderStrong = Color(0x24FFFFFF),
            text = Color(0xFFF4F4F6),
            textMuted = Color(0xFF9A9AA6),
            textDim = Color(0xFF666672),
            glass = Color(0xD617171C),
            pillInactive = Color(0x0DFFFFFF),
            shimmerA = Color(0xFF17171C),
            shimmerB = Color(0xFF26262F),
            toggleOff = Color(0x29FFFFFF),
            accent = tok.accent,
            accentInk = tok.ink,
            accentText = tok.text,
            accentSoft = tok.soft,
            accentBorder = tok.border,
            accentGlow = tok.glow
        )
    } else {
        val tok = when (accent) {
            AccentKey.YELLOW -> AccentTokens(
                Color(0xFFFFD60A), Color(0xFF141414), Color(0xFF946E00),
                Color(0x29D9A700), Color(0x61D9A700), Color(0x38D9A700)
            )
            AccentKey.TEAL -> AccentTokens(
                Color(0xFF0D9488), Color(0xFFFFFFFF), Color(0xFF0D9488),
                Color(0x1F0D9488), Color(0x520D9488), Color(0x330D9488)
            )
            AccentKey.BLUE -> AccentTokens(
                Color(0xFF2563EB), Color(0xFFFFFFFF), Color(0xFF2563EB),
                Color(0x1C2563EB), Color(0x4D2563EB), Color(0x332563EB)
            )
            AccentKey.CORAL -> AccentTokens(
                Color(0xFFD95338), Color(0xFFFFFFFF), Color(0xFFD95338),
                Color(0x1FD95338), Color(0x52D95338), Color(0x33D95338)
            )
        }
        YouTalkPalette(
            isDark = false,
            bg = Color(0xFFF7F5F0),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFEFECE5),
            border = Color(0x14141414),
            borderStrong = Color(0x21141414),
            text = Color(0xFF171719),
            textMuted = Color(0xFF6B6B73),
            textDim = Color(0xFF9A9AA2),
            glass = Color(0xE0FFFFFF),
            pillInactive = Color(0x0C141414),
            shimmerA = Color(0xFFFFFFFF),
            shimmerB = Color(0xFFF2EFE7),
            toggleOff = Color(0xFFD4CEC2),
            accent = tok.accent,
            accentInk = tok.ink,
            accentText = tok.text,
            accentSoft = tok.soft,
            accentBorder = tok.border,
            accentGlow = tok.glow
        )
    }
}

val LocalYouTalkPalette = staticCompositionLocalOf { paletteFor(SurfaceTheme.DARK, AccentKey.YELLOW) }

object YouTalkTheme {
    val colors: YouTalkPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalYouTalkPalette.current
}

@Composable
fun YouTalkTheme(
    surfaceTheme: SurfaceTheme,
    accentKey: AccentKey,
    content: @Composable () -> Unit
) {
    val raw = paletteFor(surfaceTheme, accentKey)
    val animSpec = tween<Color>(durationMillis = 440, easing = EaseOutExpo)
    val animated = raw.copy(
        bg = animateColorAsState(raw.bg, animSpec, label = "bg").value,
        surface = animateColorAsState(raw.surface, animSpec, label = "surface").value,
        surfaceElevated = animateColorAsState(raw.surfaceElevated, animSpec, label = "surfaceElevated").value,
        text = animateColorAsState(raw.text, animSpec, label = "text").value,
        textMuted = animateColorAsState(raw.textMuted, animSpec, label = "textMuted").value,
        textDim = animateColorAsState(raw.textDim, animSpec, label = "textDim").value,
        accent = animateColorAsState(raw.accent, animSpec, label = "accent").value,
        accentInk = animateColorAsState(raw.accentInk, animSpec, label = "accentInk").value,
        accentText = animateColorAsState(raw.accentText, animSpec, label = "accentText").value,
        accentSoft = animateColorAsState(raw.accentSoft, animSpec, label = "accentSoft").value,
        accentBorder = animateColorAsState(raw.accentBorder, animSpec, label = "accentBorder").value,
        accentGlow = animateColorAsState(raw.accentGlow, animSpec, label = "accentGlow").value
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = raw.bg.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = raw.bg.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            val useLightBars = !raw.isDark
            controller.isAppearanceLightStatusBars = useLightBars
            controller.isAppearanceLightNavigationBars = useLightBars
        }
    }

    val colorScheme = if (raw.isDark) {
        darkColorScheme(
            primary = animated.accent,
            onPrimary = animated.accentInk,
            background = animated.bg,
            onBackground = animated.text,
            surface = animated.surface,
            onSurface = animated.text,
            error = animated.danger
        )
    } else {
        lightColorScheme(
            primary = animated.accent,
            onPrimary = animated.accentInk,
            background = animated.bg,
            onBackground = animated.text,
            surface = animated.surface,
            onSurface = animated.text,
            error = animated.danger
        )
    }

    CompositionLocalProvider(LocalYouTalkPalette provides animated) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
