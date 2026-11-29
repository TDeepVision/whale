// Adapted from Seal's color module (GPL-3.0), https://github.com/JunkFood02/Seal/tree/main/color
package com.whale.app.ui.theme.monet

data class ColorSpec(
    val chroma: (Double) -> Double = { it },
    val hueShift: (Double) -> Double = { 0.0 }
)
