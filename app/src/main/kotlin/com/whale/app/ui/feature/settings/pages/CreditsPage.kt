// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.whale.app.R
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.subtitle

private val credits = listOf(
    Triple("Seal", "GPL-3.0", "https://github.com/JunkFood02/Seal"),
    Triple("yt-dlp", "Unlicense", "https://github.com/yt-dlp/yt-dlp"),
    Triple("youtubedl-android", "GPL-3.0", "https://github.com/yausername/youtubedl-android"),
    Triple("FFmpeg", "LGPL/GPL", "https://ffmpeg.org"),
    Triple("Material color utilities (Monet)", "Apache-2.0", "https://github.com/material-foundation/material-color-utilities"),
    Triple("Jetpack Compose", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
    Triple("Coil", "Apache-2.0", "https://github.com/coil-kt/coil"),
    Triple("UniFFI", "MPL-2.0", "https://github.com/mozilla/uniffi-rs"),
)

@Composable
fun CreditsPage(onNavigateBack: () -> Unit) {
    val openUrl = rememberUrlOpener()
    SettingsPage(R.string.pref_credits, onNavigateBack) {
        subtitle(R.string.pref_credits_desc)
        items(credits, contentType = { "item" }) { (title, license, url) -> PreferenceItem(title, license) { openUrl(url) } }
        item(contentType = "item") { PreferenceItem(stringResource(R.string.setting_license), stringResource(R.string.license_text)) }
    }
}
