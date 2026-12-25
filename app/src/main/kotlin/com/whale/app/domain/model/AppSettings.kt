package com.whale.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DarkThemeMode { FollowSystem, Light, Dark }

@Serializable
enum class YtDlpChannel { Stable, Nightly, Master }

/** App-level (non-download) preferences. */
@Serializable
data class AppSettings(
    val darkTheme: DarkThemeMode = DarkThemeMode.FollowSystem,
    val notificationsEnabled: Boolean = true,
    /** Show the format selection page before downloading. */
    val formatSelection: Boolean = true,
    /** Start looking a link up as soon as it is pasted, so the formats are ready when you tap Download. */
    val prepareAutomatically: Boolean = true,
    /** Show the "configure before downloading" sheet. */
    val configureBeforeDownload: Boolean = true,
    val ytDlpAutoUpdate: Boolean = true,
    /** Check GitHub for new app releases when the app starts, at most once a day. */
    val appAutoUpdate: Boolean = false,
    val appLastUpdateCheckMillis: Long = 0L,
    val ytDlpChannel: YtDlpChannel = YtDlpChannel.Nightly,
    val ytDlpUpdateIntervalMillis: Long = WEEK_MILLIS,
    val ytDlpLastUpdateMillis: Long = 0L,
    /** Seed color (ARGB) for the generated theme. Seal's default. */
    val seedColor: Int = DEFAULT_SEED_COLOR,
    /** Index into [com.whale.app.ui.theme.PaletteStyles]. */
    val paletteStyleIndex: Int = 0,
    /** Use the wallpaper colors (Android 12+). */
    val dynamicColor: Boolean = true,
    /** Pure black surfaces in dark theme. */
    val highContrast: Boolean = false,
    val selectedTemplateId: Long = 0L,
    /** Run the selected custom yt-dlp command template instead of the normal download. */
    val customCommandEnabled: Boolean = false,
    /** Do not show thumbnails in the download queue. */
    val disablePreview: Boolean = false,
    /** Allow picking clips in the format selection page. */
    val videoClip: Boolean = false,
    /** Allow merging multiple audio streams into one file. */
    val mergeAudioStream: Boolean = false,
) {
    companion object {
        const val DEFAULT_SEED_COLOR: Int = 0xFFA3D48D.toInt()
        const val DAY_MILLIS = 86_400_000L
        const val WEEK_MILLIS = DAY_MILLIS * 7
        const val MONTH_MILLIS = DAY_MILLIS * 30
    }
}

