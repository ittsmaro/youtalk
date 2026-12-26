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
            val tokens = Palette.accent(accent)
            assertTrue(surface.background != 0L)
            assertTrue(surface.surface != 0L)
            assertTrue(surface.textPrimary != 0L)
            assertTrue(tokens.primary != 0L)
            assertTrue(tokens.onPrimary != 0L)
            assertTrue(tokens.textOnLight != 0L)
        }
    }

    @Test
    fun `default accent matches the spec hex values`() {
        val yellow = Palette.accent(AccentColor.YELLOW)
        assertEquals(0xFFFFD60AL, yellow.primary)
        assertEquals(0xFF141414L, yellow.onPrimary)
        assertEquals(0xFF8F7300L, yellow.textOnLight)
        val dark = Palette.surface(SurfaceTheme.DARK)
        assertEquals(0xFF0D0D0FL, dark.background)
        assertEquals(0xFF17171AL, dark.surface)
        val paper = Palette.surface(SurfaceTheme.WARM_PAPER)
        assertEquals(0xFFF6F3ECL, paper.background)
        assertNotEquals(dark.background, paper.background)
    }
}
