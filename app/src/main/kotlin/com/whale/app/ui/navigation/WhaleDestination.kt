package com.whale.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.whale.app.R
import kotlinx.serialization.Serializable

@Serializable
data object DownloadRoute

@Serializable
data object DownloadsRoute

@Serializable
data object SettingsRoute

/** The three top-level destinations shown in the floating bottom bar. */
enum class TopLevelDestination(
    val route: Any,
    val icon: ImageVector,
    @StringRes val labelRes: Int,
) {
    Download(DownloadRoute, Icons.Rounded.Download, R.string.nav_download),
    Downloads(DownloadsRoute, Icons.Rounded.VideoLibrary, R.string.nav_downloads),
    Settings(SettingsRoute, Icons.Rounded.Settings, R.string.nav_settings),
}
