package com.youtalk.app.core.theme

/**
 * Pure-Kotlin colour tokens (ARGB longs) so the palette is unit-testable off-device.
 * Compose colours are built from these in ui/theme/Theme.kt.
 */
enum class SurfaceTheme { DARK, WARM_PAPER }

enum class AccentColor { YELLOW, TEAL, COBALT, CORAL }

data class SurfacePalette(
    val background: Long,
    val surface: Long,
    val surfaceVariant: Long,
    val hairline: Long,
    val textPrimary: Long,
    val textSecondary: Long
)

/** Warm highlight -> pure mid -> warm rich edge + halo, from youtalk_prototype_v2.html. */
data class OrbPalette(
    val hi: Long,
    val mid: Long,
    val edge: Long,
    val halo: Long
)

data class AccentTokens(
    val primary: Long,
    val onPrimary: Long,
    val textOnLight: Long
)

object Palette {

    private val dark = SurfacePalette(
        background = 0xFF0D0D0F,
        surface = 0xFF17171A,
        surfaceVariant = 0xFF202024,
        hairline = 0xFF2A2A2F,
        textPrimary = 0xFFF5F5F7,
        textSecondary = 0xFF9A9AA3
    )

    private val warmPaper = SurfacePalette(
        background = 0xFFF6F3EC,
        surface = 0xFFFFFFFF,
        surfaceVariant = 0xFFEDE8DD,
        hairline = 0xFFE3DDD0,
        textPrimary = 0xFF17171A,
        textSecondary = 0xFF66625A
    )

    private val accents = mapOf(
        AccentColor.YELLOW to AccentTokens(0xFFFFD60A, 0xFF141414, 0xFF8F7300),
        AccentColor.TEAL to AccentTokens(0xFF2EC4B6, 0xFF0A1A18, 0xFF0F766E),
        AccentColor.COBALT to AccentTokens(0xFF3B82F6, 0xFFFFFFFF, 0xFF1D4ED8),
        AccentColor.CORAL to AccentTokens(0xFFFF6B57, 0xFF1A0E0C, 0xFFC2412E)
    )

    private val orbPalettes = mapOf(
        AccentColor.YELLOW to OrbPalette(0xFFFFF8CC, 0xFFFFD60A, 0xFFFF9F0A, 0xFFFFBE0B),
        AccentColor.TEAL to OrbPalette(0xFFCCFAF5, 0xFF2EC4B6, 0xFF0D9488, 0xFF2EC4B6),
        AccentColor.COBALT to OrbPalette(0xFFDBEAFE, 0xFF3B82F6, 0xFF6366F1, 0xFF3B82F6),
        AccentColor.CORAL to OrbPalette(0xFFFFE2DA, 0xFFFF6B57, 0xFFF43F5E, 0xFFFF6B57)
    )

    fun orb(accent: AccentColor): OrbPalette = orbPalettes.getValue(accent)

    fun surface(theme: SurfaceTheme): SurfacePalette =
        when (theme) {
            SurfaceTheme.DARK -> dark
            SurfaceTheme.WARM_PAPER -> warmPaper
        }

    fun accent(accent: AccentColor): AccentTokens = accents.getValue(accent)

    fun combinations(): List<Pair<SurfaceTheme, AccentColor>> =
        SurfaceTheme.entries.flatMap { theme -> AccentColor.entries.map { accent -> theme to accent } }
}
