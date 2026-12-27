package com.youtalk.app.core.theme

/**
 * Pure-Kotlin colour tokens (ARGB longs) so the palette is unit-testable off-device.
 * Every value here is copied verbatim from youtalk_prototype_v2_thread.html.
 * Compose colours are built from these in ui/theme/Theme.kt.
 */
enum class SurfaceTheme { DARK, WARM_PAPER }

enum class AccentColor { YELLOW, TEAL, COBALT, CORAL }

val AccentColor.label: String
    get() = when (this) {
        AccentColor.YELLOW -> "Solar Yellow"
        AccentColor.TEAL -> "Teal"
        AccentColor.COBALT -> "Cobalt Blue"
        AccentColor.CORAL -> "Warm Coral"
    }

data class SurfacePalette(
    val background: Long,
    val surface: Long,
    val surfaceElevated: Long,
    val border: Long,
    val borderStrong: Long,
    val textPrimary: Long,
    val textMuted: Long,
    val textDim: Long,
    val glass: Long,
    val pillInactive: Long,
    val shimmerA: Long,
    val shimmerB: Long,
    val toggleOff: Long,
    val danger: Long,
    val dangerSoft: Long,
    val success: Long,
    val amber: Long
)

data class AccentTokens(
    val primary: Long,
    val ink: Long,
    val textOnLight: Long,
    val soft: Long,
    val border: Long,
    val glow: Long
)

object Palette {

    private val dark = SurfacePalette(
        background = 0xFF0D0D10,
        surface = 0xFF17171C,
        surfaceElevated = 0xFF202027,
        border = 0x14FFFFFF,
        borderStrong = 0x24FFFFFF,
        textPrimary = 0xFFF4F4F6,
        textMuted = 0xFF9A9AA6,
        textDim = 0xFF666672,
        glass = 0xD617171C,
        pillInactive = 0x0DFFFFFF,
        shimmerA = 0xFF17171C,
        shimmerB = 0xFF26262F,
        toggleOff = 0x29FFFFFF,
        danger = 0xFFFF453A,
        dangerSoft = 0x24FF453A,
        success = 0xFF30D158,
        amber = 0xFFF59E0B
    )

    private val warmPaper = SurfacePalette(
        background = 0xFFF7F5F0,
        surface = 0xFFFFFFFF,
        surfaceElevated = 0xFFEFECE5,
        border = 0x14141414,
        borderStrong = 0x21141414,
        textPrimary = 0xFF171719,
        textMuted = 0xFF6B6B73,
        textDim = 0xFF9A9AA2,
        glass = 0xE0FFFFFF,
        pillInactive = 0x0B141414,
        shimmerA = 0xFFFFFFFF,
        shimmerB = 0xFFF2EFE7,
        toggleOff = 0xFFD4CEC2,
        danger = 0xFFFF453A,
        dangerSoft = 0x24FF453A,
        success = 0xFF30D158,
        amber = 0xFFF59E0B
    )

    private val darkAccents = mapOf(
        AccentColor.YELLOW to AccentTokens(0xFFFFD60A, 0xFF141414, 0xFFFFD60A, 0x24FFD60A, 0x57FFD60A, 0x3DFFD60A),
        AccentColor.TEAL to AccentTokens(0xFF2DD4BF, 0xFF062825, 0xFF2DD4BF, 0x242DD4BF, 0x572DD4BF, 0x3D2DD4BF),
        AccentColor.COBALT to AccentTokens(0xFF5EA0FF, 0xFF081B36, 0xFF5EA0FF, 0x245EA0FF, 0x575EA0FF, 0x3D5EA0FF),
        AccentColor.CORAL to AccentTokens(0xFFFF7A59, 0xFF220A04, 0xFFFF7A59, 0x26FF7A59, 0x59FF7A59, 0x40FF7A59)
    )

    private val paperAccents = mapOf(
        AccentColor.YELLOW to AccentTokens(0xFFFFD60A, 0xFF141414, 0xFF946E00, 0x29D9A700, 0x61D9A700, 0x38D9A700),
        AccentColor.TEAL to AccentTokens(0xFF0D9488, 0xFFFFFFFF, 0xFF0D9488, 0x1F0D9488, 0x520D9488, 0x330D9488),
        AccentColor.COBALT to AccentTokens(0xFF2563EB, 0xFFFFFFFF, 0xFF2563EB, 0x1C2563EB, 0x4D2563EB, 0x332563EB),
        AccentColor.CORAL to AccentTokens(0xFFD95338, 0xFFFFFFFF, 0xFFD95338, 0x1FD95338, 0x52D95338, 0x33D95338)
    )

    fun surface(theme: SurfaceTheme): SurfacePalette =
        when (theme) {
            SurfaceTheme.DARK -> dark
            SurfaceTheme.WARM_PAPER -> warmPaper
        }

    fun accent(theme: SurfaceTheme, accent: AccentColor): AccentTokens =
        when (theme) {
            SurfaceTheme.DARK -> darkAccents.getValue(accent)
            SurfaceTheme.WARM_PAPER -> paperAccents.getValue(accent)
        }

    fun combinations(): List<Pair<SurfaceTheme, AccentColor>> =
        SurfaceTheme.entries.flatMap { theme -> AccentColor.entries.map { accent -> theme to accent } }
}
