package com.whale.app.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.whale.app.domain.model.AppSettings
import com.whale.app.ui.theme.monet.PaletteStyle
import com.whale.app.ui.theme.monet.hct.Hct

val PaletteStyles: List<PaletteStyle> = listOf(
    PaletteStyle.TonalSpot,
    PaletteStyle.Spritz,
    PaletteStyle.FruitSalad,
    PaletteStyle.Vibrant,
    PaletteStyle.Monochrome,
)
const val STYLE_TONAL_SPOT = 0
const val STYLE_MONOCHROME = 4

fun paletteStyleAt(index: Int): PaletteStyle = PaletteStyles.getOrElse(index) { PaletteStyle.TonalSpot }

val LocalSeedColor = compositionLocalOf { AppSettings.DEFAULT_SEED_COLOR }
val LocalPaletteStyleIndex = compositionLocalOf { 0 }
val LocalDynamicColorSwitch = compositionLocalOf { false }
val LocalDarkTheme = compositionLocalOf { false }
val LocalHighContrast = compositionLocalOf { false }

/** Seal's seed list for the Look & feel pager: HCT hues 140,175,210,245,280,315,350,35,70,105 at chroma 40, tone 40. */
val ThemeSeedColors: List<Color> = ((4..10) + (1..3)).map { it * 35.0 }.map { Color(Hct.from(it, 40.0, 40.0).toInt()) }
