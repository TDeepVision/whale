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

@Serializable
data object SubtitleSettingsRoute

@Serializable
data object CookiesRoute

@Serializable
data class CookieWebViewRoute(val url: String)

@Serializable
data object DarkThemeRoute

@Serializable
data object LanguagesRoute

@Serializable
data object CommandTemplatesRoute

@Serializable
data class TemplateEditRoute(val id: Long)

@Serializable
data object CreditsRoute
