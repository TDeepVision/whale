package com.whale.app.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.migrateFolders
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores each settings group as one JSON value. Updates are atomic, new fields get their defaults,
 * and a corrupted value falls back to defaults instead of crashing the app.
 */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val downloadSettings: Flow<DownloadSettings> =
        observe(DOWNLOAD_KEY, DownloadSettings.serializer(), DownloadSettings()).map { it.migrateFolders() }
    val appSettings: Flow<AppSettings> = observe(APP_KEY, AppSettings.serializer(), AppSettings())

    suspend fun currentDownloadSettings(): DownloadSettings = downloadSettings.first()

    suspend fun currentAppSettings(): AppSettings = appSettings.first()

    suspend fun updateDownloadSettings(transform: (DownloadSettings) -> DownloadSettings) =
        update(DOWNLOAD_KEY, DownloadSettings.serializer(), DownloadSettings()) { transform(it.migrateFolders()) }

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings) =
        update(APP_KEY, AppSettings.serializer(), AppSettings(), transform)

    private fun <T> observe(key: Preferences.Key<String>, serializer: KSerializer<T>, default: T): Flow<T> =
        dataStore.data.map { prefs -> decode(prefs[key], serializer, default) }.distinctUntilChanged()

    private suspend fun <T> update(
        key: Preferences.Key<String>,
        serializer: KSerializer<T>,
        default: T,
        transform: (T) -> T,
    ) {
        dataStore.edit { prefs ->
            val updated = transform(decode(prefs[key], serializer, default))
            prefs[key] = json.encodeToString(serializer, updated)
        }
    }

    private fun <T> decode(raw: String?, serializer: KSerializer<T>, default: T): T {
        if (raw == null) return default
        return try {
            json.decodeFromString(serializer, raw)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Settings value was unreadable, using defaults", e)
            default
        }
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
