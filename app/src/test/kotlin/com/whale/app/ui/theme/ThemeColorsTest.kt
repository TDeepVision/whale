package com.whale.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.whale.app.domain.model.AppSettings
import com.whale.app.ui.theme.monet.PaletteStyle
import com.whale.app.ui.theme.monet.TonalPalettes.Companion.toTonalPalettes
import com.whale.app.ui.theme.monet.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ThemeColorsTest {
    @Test
    fun `seed list has ten hues in seal order`() {
        val hues = listOf(140.0, 175.0, 210.0, 245.0, 280.0, 315.0, 350.0, 35.0, 70.0, 105.0)

        assertEquals(10, ThemeSeedColors.size)
        ThemeSeedColors.forEachIndexed { i, color ->
            assertTrue(abs(Hct.fromInt(color.toArgb()).hue - hues[i]) <= 2.0)
        }
    }

    @Test
    fun `palette style index out of range falls back to tonal spot`() {
        assertTrue(paletteStyleAt(99) === PaletteStyle.TonalSpot)
        assertTrue(paletteStyleAt(-1) === PaletteStyle.TonalSpot)
        assertTrue(paletteStyleAt(4) === PaletteStyle.Monochrome)
    }

    @Test
    fun `tonal palettes are deterministic`() {
        val first = Color(AppSettings.DEFAULT_SEED_COLOR).toTonalPalettes(PaletteStyle.TonalSpot)
        val second = Color(AppSettings.DEFAULT_SEED_COLOR).toTonalPalettes(PaletteStyle.TonalSpot)

        assertEquals(first.accent1(40.0), second.accent1(40.0))
    }

    @Test
    fun `monochrome palette is grey`() {
        val color = Color.Black.toTonalPalettes(PaletteStyle.Monochrome).accent1(40.0)

        assertTrue(abs(color.red - color.green) <= 0.02f)
        assertTrue(abs(color.green - color.blue) <= 0.02f)
        assertTrue(abs(color.red - color.blue) <= 0.02f)
    }
}
