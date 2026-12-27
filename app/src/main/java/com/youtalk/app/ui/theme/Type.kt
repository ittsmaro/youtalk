package com.youtalk.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.youtalk.app.R

/** Inter, bundled offline as static TTFs (SIL OFL 1.1). No downloadable fonts. */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold)
)

/** Tabular numerals so live timers never jitter horizontally. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

/**
 * The exact type tokens of youtalk_prototype_v2_thread.html, one named style per element.
 * Sizes in sp, tracking in em, line heights as the prototype's multipliers.
 */
object YouTalkType {

    val wordmark = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp, letterSpacing = (-0.04).em, lineHeight = 22.sp
    )

    val homeGreeting = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 29.sp, letterSpacing = (-0.035).em, lineHeight = (29 * 1.15f).sp
    )

    val metricValue = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp, letterSpacing = (-0.035).em, lineHeight = (30 * 1.1f).sp
    )

    val apiHeadline = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp, letterSpacing = (-0.03).em, lineHeight = 31.sp
    )

    val screenTitle = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp, letterSpacing = (-0.03).em, lineHeight = 29.sp
    )

    val placementCue = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = 19.5.sp, letterSpacing = (-0.025).em, lineHeight = (19.5 * 1.38f).sp
    )

    val settingsHeader = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp, letterSpacing = (-0.02).em
    )

    val primaryCta = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp, letterSpacing = (-0.015).em
    )

    val secondaryButton = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp
    )

    val liveState = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, letterSpacing = (-0.01).em
    )

    val placementHeader = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = 14.sp, letterSpacing = (-0.015).em
    )

    val topicInput = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Medium,
        fontSize = 14.sp
    )

    val body = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp, lineHeight = (13.5 * 1.48f).sp
    )

    val bodyMedium = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp, lineHeight = (13.5 * 1.48f).sp
    )

    val segmented = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = 12.5.sp
    )

    val sectionTitle = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = 11.sp, letterSpacing = 0.05.em
    )

    val cardLabel = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp, letterSpacing = 0.05.em
    )

    val microTag = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = 10.sp, letterSpacing = 0.05.em
    )

    val timer = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp, fontFeatureSettings = "tnum"
    )
}

val YouTalkTypography = Typography(
    displayLarge = YouTalkType.homeGreeting,
    displayMedium = YouTalkType.apiHeadline,
    displaySmall = YouTalkType.screenTitle,
    headlineLarge = YouTalkType.apiHeadline,
    headlineMedium = YouTalkType.screenTitle,
    headlineSmall = YouTalkType.placementCue,
    titleLarge = YouTalkType.settingsHeader,
    titleMedium = YouTalkType.primaryCta,
    titleSmall = YouTalkType.secondaryButton,
    bodyLarge = YouTalkType.bodyMedium,
    bodyMedium = YouTalkType.body,
    bodySmall = YouTalkType.body,
    labelLarge = YouTalkType.segmented,
    labelMedium = YouTalkType.cardLabel,
    labelSmall = YouTalkType.microTag
)
