package com.whale.app.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import com.whale.app.R

/** A size formatter that uses the unit names of the current language (for example "م.ب" for MB). */
@Composable
fun rememberSizeFormatter(): (Double?) -> String {
    val units = stringArrayResource(R.array.size_units).toList()
    val locale = LocalConfiguration.current.locales.get(0)
    return remember(units, locale) { { bytes -> formatBytes(bytes, locale, units) } }
}
