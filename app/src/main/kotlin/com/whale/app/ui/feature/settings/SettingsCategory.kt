package com.whale.app.ui.feature.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SettingsApplications
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.ui.graphics.vector.ImageVector
import com.whale.app.R

/** The settings pages, in the order the settings list shows them. */
enum class SettingsCategory(val icon: ImageVector, @StringRes val titleRes: Int, @StringRes val descriptionRes: Int) {
    General(Icons.Outlined.SettingsApplications, R.string.settings_general, R.string.settings_desc_general),
    Download(Icons.Outlined.Download, R.string.settings_download, R.string.settings_desc_download),
    Storage(Icons.Outlined.Folder, R.string.settings_cat_storage, R.string.settings_desc_storage),
    Format(Icons.Outlined.VideoFile, R.string.settings_format, R.string.settings_desc_format),
    Subtitles(Icons.Outlined.Subtitles, R.string.settings_cat_subtitles, R.string.settings_desc_subtitles),
    Network(Icons.Outlined.SignalCellularAlt, R.string.settings_network, R.string.settings_desc_network),
    Appearance(Icons.Outlined.Palette, R.string.settings_appearance, R.string.settings_desc_appearance),
    About(Icons.Outlined.Info, R.string.settings_about, R.string.settings_desc_about),
}
