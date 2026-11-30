// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.whale.app.R
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle

private val credits = listOf(
    Triple("Seal", "GPL-3.0", "https://github.com/JunkFood02/Seal"),
    Triple("yt-dlp", "Unlicense", "https://github.com/yt-dlp/yt-dlp"),
    Triple("youtubedl-android", "GPL-3.0", "https://github.com/yausername/youtubedl-android"),
    Triple("FFmpeg", "LGPL/GPL", "https://ffmpeg.org"),
    Triple(
        "Material color utilities (Monet)",
        "Apache-2.0",
        "https://github.com/material-foundation/material-color-utilities",
    ),
    Triple("Jetpack Compose", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
    Triple("Coil", "Apache-2.0", "https://github.com/coil-kt/coil"),
    Triple("UniFFI", "MPL-2.0", "https://github.com/mozilla/uniffi-rs"),
)

@Composable
fun CreditsPage(onNavigateBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current

    SettingsPageScaffold(stringResource(R.string.pref_credits), onNavigateBack) {
        item { PreferenceSubtitle(stringResource(R.string.pref_credits_desc)) }
        for ((title, license, url) in credits) {
            item {
                PreferenceItem(
                    title = title,
                    description = license,
                    onClick = { uriHandler.openUri(url) },
                )
            }
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.setting_license),
                description = stringResource(R.string.license_text),
            )
        }
    }
}
