// Adapted from Seal's color module (GPL-3.0), https://github.com/JunkFood02/Seal/tree/main/color
package com.whale.app.ui.theme.monet

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/** The Material 3 color roles of [palettes]. */
fun colorScheme(palettes: TonalPalettes, dark: Boolean): ColorScheme = with(palettes) {
    if (dark) darkScheme(accent1, accent2, accent3, neutral1, neutral2) else lightScheme(accent1, accent2, accent3, neutral1, neutral2)
}

private fun lightScheme(a1: Tones, a2: Tones, a3: Tones, n1: Tones, n2: Tones) = lightColorScheme(
    background = n1(98.0),
    inverseOnSurface = n1(95.0),
    inversePrimary = a1(80.0),
    inverseSurface = n1(20.0),
    onBackground = n1(10.0),
    onPrimary = a1(100.0),
    onPrimaryContainer = a1(10.0),
    onSecondary = a2(100.0),
    onSecondaryContainer = a2(10.0),
    onSurface = n1(10.0),
    onSurfaceVariant = n2(30.0),
    onTertiary = a3(100.0),
    onTertiaryContainer = a3(10.0),
    outline = n2(50.0),
    outlineVariant = n2(80.0),
    primary = a1(40.0),
    primaryContainer = a1(90.0),
    secondary = a2(40.0),
    secondaryContainer = a2(90.0),
    surface = n1(98.0),
    surfaceVariant = n2(90.0),
    tertiary = a3(40.0),
    tertiaryContainer = a3(90.0),
    surfaceBright = n1(98.0),
    surfaceDim = n1(87.0),
    surfaceContainerLowest = n1(100.0),
    surfaceContainerLow = n1(96.0),
    surfaceContainer = n1(94.0),
    surfaceContainerHigh = n1(92.0),
    surfaceContainerHighest = n1(90.0),
)

private fun darkScheme(a1: Tones, a2: Tones, a3: Tones, n1: Tones, n2: Tones) = darkColorScheme(
    background = n1(6.0),
    inverseOnSurface = n1(20.0),
    inversePrimary = a1(40.0),
    inverseSurface = n1(90.0),
    onBackground = n1(90.0),
    onPrimary = a1(20.0),
    onPrimaryContainer = a1(90.0),
    onSecondary = a2(20.0),
    onSecondaryContainer = a2(90.0),
    onSurface = n1(90.0),
    onSurfaceVariant = n2(80.0),
    onTertiary = a3(20.0),
    onTertiaryContainer = a3(90.0),
    outline = n2(60.0),
    outlineVariant = n2(30.0),
    primary = a1(80.0),
    primaryContainer = a1(30.0),
    secondary = a2(80.0),
    secondaryContainer = a2(30.0),
    surface = n1(6.0),
    surfaceVariant = n2(30.0),
    tertiary = a3(80.0),
    tertiaryContainer = a3(30.0),
    surfaceBright = n1(24.0),
    surfaceDim = n1(6.0),
    surfaceContainerLowest = n1(4.0),
    surfaceContainerLow = n1(10.0),
    surfaceContainer = n1(12.0),
    surfaceContainerHigh = n1(17.0),
    surfaceContainerHighest = n1(22.0),
)
