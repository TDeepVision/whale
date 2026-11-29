package com.whale.app.ui.theme

import android.os.Build
import android.text.TextUtils
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.whale.app.domain.model.AppSettings
import com.whale.app.ui.theme.monet.LocalTonalPalettes
import com.whale.app.ui.theme.monet.TonalPalettes.Companion.toTonalPalettes
import com.whale.app.ui.theme.monet.dynamicColorScheme

@Composable
fun WhaleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    seedColor: Int = AppSettings.DEFAULT_SEED_COLOR,
    paletteStyleIndex: Int = 0,
    dynamicColor: Boolean = false,
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    // The layout direction always follows the language actually in use. Relying on the framework's
    // cached direction can leave Arabic text in a left-to-right layout after a runtime language switch.
    val locale = LocalConfiguration.current.locales.get(0)
    val direction = remember(locale) {
        if (TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
    }
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val tonalPalettes = remember(useDynamic, seedColor, paletteStyleIndex, context) {
        if (useDynamic) {
            dynamicDarkColorScheme(context).toTonalPalettes()
        } else {
            Color(seedColor).toTonalPalettes(paletteStyleAt(paletteStyleIndex))
        }
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalTonalPalettes provides tonalPalettes,
        LocalSeedColor provides seedColor,
        LocalPaletteStyleIndex provides paletteStyleIndex,
        LocalDynamicColorSwitch provides useDynamic,
        LocalDarkTheme provides darkTheme,
        LocalHighContrast provides highContrast,
    ) {
        val base = dynamicColorScheme(!darkTheme)
        val scheme: ColorScheme = if (highContrast && darkTheme) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color.Black,
                surfaceContainer = Color.Black,
                surfaceContainerHigh = Color.Black,
                surfaceContainerHighest = Color.Black,
            )
        } else {
            base
        }
        MaterialTheme(colorScheme = scheme, typography = WhaleTypography, content = content)
    }
}
