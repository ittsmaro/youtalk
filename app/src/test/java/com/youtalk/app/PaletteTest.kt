package com.youtalk.app

import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {

    @Test
    fun `every surface and accent combination is defined`() {
        assertEquals(2, SurfaceTheme.entries.size)
        assertEquals(4, AccentColor.entries.size)
        assertEquals(8, Palette.combinations().size)
        Palette.combinations().forEach { (theme, accent) ->
            val surface = Palette.surface(theme)
            val tokens = Palette.accent(theme, accent)
            assertTrue(surface.background != 0L)
            assertTrue(surface.surface != 0L)
            assertTrue(surface.textPrimary != 0L)
            assertTrue(tokens.primary != 0L)
            assertTrue(tokens.ink != 0L)
            assertTrue(tokens.textOnLight != 0L)
        }
    }

    @Test
    fun `surface tokens match the spec hex values`() {
        val dark = Palette.surface(SurfaceTheme.DARK)
        assertEquals(0xFF0D0D10L, dark.background)
        assertEquals(0xFF17171CL, dark.surface)
        assertEquals(0xFF202027L, dark.surfaceElevated)
        assertEquals(0xFFF4F4F6L, dark.textPrimary)
        assertEquals(0xFF9A9AA6L, dark.textMuted)
        assertEquals(0xFF666672L, dark.textDim)

        val paper = Palette.surface(SurfaceTheme.WARM_PAPER)
        assertEquals(0xFFF7F5F0L, paper.background)
        assertEquals(0xFFFFFFFFL, paper.surface)
        assertEquals(0xFFEFECE5L, paper.surfaceElevated)
        assertEquals(0xFF171719L, paper.textPrimary)
        assertEquals(0xFF6B6B73L, paper.textMuted)
        assertEquals(0xFF9A9AA2L, paper.textDim)
        assertNotEquals(dark.background, paper.background)
    }

    @Test
    fun `accent matrix matches the spec on both themes`() {
        val darkYellow = Palette.accent(SurfaceTheme.DARK, AccentColor.YELLOW)
        assertEquals(0xFFFFD60AL, darkYellow.primary)
        assertEquals(0xFF141414L, darkYellow.ink)
        assertEquals(0xFFFFD60AL, darkYellow.textOnLight)

        val paperYellow = Palette.accent(SurfaceTheme.WARM_PAPER, AccentColor.YELLOW)
        assertEquals(0xFFFFD60AL, paperYellow.primary)
        assertEquals(0xFF946E00L, paperYellow.textOnLight)

        assertEquals(0xFF2DD4BFL, Palette.accent(SurfaceTheme.DARK, AccentColor.TEAL).primary)
        assertEquals(0xFF5EA0FFL, Palette.accent(SurfaceTheme.DARK, AccentColor.COBALT).primary)
        assertEquals(0xFFFF7A59L, Palette.accent(SurfaceTheme.DARK, AccentColor.CORAL).primary)
        assertEquals(0xFF0D9488L, Palette.accent(SurfaceTheme.WARM_PAPER, AccentColor.TEAL).primary)
        assertEquals(0xFF2563EBL, Palette.accent(SurfaceTheme.WARM_PAPER, AccentColor.COBALT).primary)
        assertEquals(0xFFD95338L, Palette.accent(SurfaceTheme.WARM_PAPER, AccentColor.CORAL).primary)
    }
}
