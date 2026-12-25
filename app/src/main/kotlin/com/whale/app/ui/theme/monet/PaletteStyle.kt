// Adapted from Seal's color module (GPL-3.0), https://github.com/JunkFood02/Seal/tree/main/color
package com.whale.app.ui.theme.monet

class PaletteStyle(
    val accent1Spec: ColorSpec,
    val accent2Spec: ColorSpec,
    val accent3Spec: ColorSpec,
    val neutral1Spec: ColorSpec,
    val neutral2Spec: ColorSpec
) {
    companion object {
        private val VibrantSecondaryHueRotation = arrayOf(
            0 to 18,
            41 to 15,
            61 to 10,
            101 to 12,
            131 to 15,
            181 to 18,
            251 to 15,
            301 to 12,
            360 to 12
        )
        private val VibrantTertiaryHueRotation = arrayOf(
            0 to 35,
            41 to 30,
            61 to 20,
            101 to 25,
            131 to 30,
            181 to 35,
            251 to 30,
            301 to 25,
            360 to 25
        )
        val TonalSpot: PaletteStyle = PaletteStyle(
            accent1Spec = ColorSpec({ 36.0 }) { 0.0 },
            accent2Spec = ColorSpec({ 16.0 }) { 0.0 },
            accent3Spec = ColorSpec({ 24.0 }) { 60.0 },
            neutral1Spec = ColorSpec({ 6.0 }) { 0.0 },
            neutral2Spec = ColorSpec({ 8.0 }) { 0.0 }
        )
        val Spritz: PaletteStyle = PaletteStyle(
            accent1Spec = ColorSpec({ 12.0 }) { 0.0 },
            accent2Spec = ColorSpec({ 8.0 }) { 0.0 },
            accent3Spec = ColorSpec({ 16.0 }) { 30.0 },
            neutral1Spec = ColorSpec({ 2.0 }) { 0.0 },
            neutral2Spec = ColorSpec({ 2.0 }) { 0.0 }
        )
        val Vibrant: PaletteStyle = PaletteStyle(
            accent1Spec = ColorSpec({ 48.0 }) { 0.0 },
            accent2Spec = ColorSpec({ 24.0 }) { it.hueRotation(VibrantSecondaryHueRotation) },
            accent3Spec = ColorSpec({ 32.0 }) { it.hueRotation(VibrantTertiaryHueRotation) },
            neutral1Spec = ColorSpec({ 10.0 }) { 0.0 },
            neutral2Spec = ColorSpec({ 12.0 }) { 0.0 }
        )
        val FruitSalad: PaletteStyle = PaletteStyle(
            accent1Spec = ColorSpec({ 48.0 }) { -50.0 },
            accent2Spec = ColorSpec({ 36.0 }) { -30.0 },
            accent3Spec = ColorSpec({ 36.0 }) { 0.0 },
            neutral1Spec = ColorSpec({ 10.0 }) { 0.0 },
            neutral2Spec = ColorSpec({ 16.0 }) { 0.0 }
        )
        val Monochrome: PaletteStyle = PaletteStyle(
            accent1Spec = ColorSpec({ 0.0 }) { 0.0 },
            accent2Spec = ColorSpec({ 0.0 }) { 0.0 },
            accent3Spec = ColorSpec({ 0.0 }) { 0.0 },
            neutral1Spec = ColorSpec({ 0.0 }) { 0.0 },
            neutral2Spec = ColorSpec({ 0.0 }) { 0.0 },
        )

        /** Adds the rotation of the table row whose hue range holds this hue. */
        private fun Double.hueRotation(table: Array<Pair<Int, Int>>): Double {
            val row = table.indices.firstOrNull { it < table.lastIndex && this >= table[it].first && this < table[it + 1].first } ?: return this
            return (this + table[row].second).mod(360.0)
        }
    }
}
