package com.whale.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DownloadRoute

@Serializable
data object FormatRoute

@Serializable
data object QueueRoute

@Serializable
data object DownloadsRoute

@Serializable
data object SettingsRoute

@Serializable
data class SettingsCategoryRoute(val name: String)
