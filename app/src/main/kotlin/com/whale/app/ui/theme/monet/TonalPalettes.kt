// Adapted from Seal's color module (GPL-3.0), https://github.com/JunkFood02/Seal/tree/main/color
package com.whale.app.ui.theme.monet

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.whale.app.ui.theme.monet.hct.Hct

/** One ramp of a palette: [key] moved to any tone. Tones are worked out when asked for, so keep the results. */
class Tones(private val key: Color, private val spec: ColorSpec) {
    operator fun invoke(tone: Double): Color {
        val atTone = Hct.fromInt(key.toArgb()).let { Hct.from(it.hue, it.chroma, tone) }
        val atChroma = Hct.from(atTone.hue, spec.chroma(atTone.chroma), atTone.tone)
        return Color(Hct.from(atChroma.hue + spec.hueShift(atChroma.hue), atChroma.chroma, atChroma.tone).toInt())
    }
}

class TonalPalettes(val accent1: Tones, val accent2: Tones, val accent3: Tones, val neutral1: Tones, val neutral2: Tones) {
    companion object {
        fun Color.toTonalPalettes(style: PaletteStyle) = TonalPalettes(
            accent1 = Tones(this, style.accent1Spec),
            accent2 = Tones(this, style.accent2Spec),
            accent3 = Tones(this, style.accent3Spec),
            neutral1 = Tones(this, style.neutral1Spec),
            neutral2 = Tones(this, style.neutral2Spec),
        )

        /** The palettes behind the system's dynamic colors. */
        fun ColorScheme.toTonalPalettes(): TonalPalettes = ColorSpec().let { asIs ->
            TonalPalettes(Tones(primary, asIs), Tones(secondary, asIs), Tones(tertiary, asIs), Tones(surface, asIs), Tones(surfaceVariant, asIs))
        }
    }
}
