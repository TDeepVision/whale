package com.whale.app.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.whale.app.di.ApplicationScope
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.migrateFolders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Both settings groups, as last read from disk. */
data class StoredSettings(val download: DownloadSettings = DownloadSettings(), val app: AppSettings = AppSettings())

/**
 * Stores each settings group as one JSON value. Updates are atomic, new fields get their defaults,
 * and a corrupted value falls back to defaults instead of crashing the app.
 */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope scope: CoroutineScope,
) {
    /** Null until the first read, which the splash screen waits for. */
    val stored: StateFlow<StoredSettings?> = dataStore.data.map(::decode).stateIn(scope, SharingStarted.Eagerly, null)

    /** The first value for a screen, so it never draws the defaults before the user's own settings. */
    val latest: StoredSettings get() = stored.value ?: StoredSettings()

    val settings: Flow<StoredSettings> = stored.filterNotNull()
    val appSettings: Flow<AppSettings> = settings.map { it.app }.distinctUntilChanged()

    // These read the store itself, so they always see an update that was just made.
    suspend fun currentDownloadSettings(): DownloadSettings = decode(dataStore.data.first()).download
    suspend fun currentAppSettings(): AppSettings = decode(dataStore.data.first()).app

    suspend fun updateDownloadSettings(transform: (DownloadSettings) -> DownloadSettings) {
        dataStore.edit { it[DOWNLOAD_KEY] = json.encodeToString(transform(decode(it).download)) }
    }

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { it[APP_KEY] = json.encodeToString(transform(decode(it).app)) }
    }

    private fun decode(prefs: Preferences) = StoredSettings(
        download = decode(prefs[DOWNLOAD_KEY], DownloadSettings()).migrateFolders(),
        app = decode(prefs[APP_KEY], AppSettings()),
    )

    private inline fun <reified T> decode(raw: String?, default: T): T =
        try {
            raw?.let { json.decodeFromString<T>(it) } ?: default
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Settings value was unreadable, using defaults", e)
            default
        }

    private companion object {
        const val TAG = "SettingsRepository"
        val DOWNLOAD_KEY = stringPreferencesKey("download_settings_v1")
        val APP_KEY = stringPreferencesKey("app_settings_v1")

        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }
    }
}
