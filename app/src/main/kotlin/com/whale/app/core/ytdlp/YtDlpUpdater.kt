package com.whale.app.core.ytdlp

import com.whale.app.data.settings.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the bundled yt-dlp current; sites change often and old versions stop working. */
@Singleton
class YtDlpUpdater @Inject constructor(
    private val client: YtDlpClient,
    private val settings: SettingsRepository,
) {
    /** Runs an update only when auto-update is on and the configured interval has passed. */
    suspend fun updateIfDue(nowMillis: Long = System.currentTimeMillis()): Result<YtDlpUpdateResult>? {
        val app = settings.currentAppSettings()
        val due = app.ytDlpAutoUpdate && nowMillis - app.ytDlpLastUpdateMillis >= app.ytDlpUpdateIntervalMillis
        return if (due) updateNow(nowMillis) else null
    }

    suspend fun updateNow(nowMillis: Long = System.currentTimeMillis()): Result<YtDlpUpdateResult> {
        val channel = settings.currentAppSettings().ytDlpChannel
        return client.update(channel).onSuccess {
            settings.updateAppSettings { it.copy(ytDlpLastUpdateMillis = nowMillis) }
        }
    }
}
