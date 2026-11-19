package com.whale.app

import android.app.Application
import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadService
import com.whale.app.core.download.DownloadStorage
import com.whale.app.core.notification.DownloadNotifications
import com.whale.app.core.notification.NotificationObserver
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpUpdater
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.di.ApplicationScope
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class WhaleApp : Application() {
    @Inject lateinit var downloadManager: DownloadManager
    @Inject lateinit var notifications: DownloadNotifications
    @Inject lateinit var notificationObserver: NotificationObserver
    @Inject lateinit var ytDlp: YtDlpClient
    @Inject lateinit var updater: YtDlpUpdater
    @Inject lateinit var storage: DownloadStorage
    @Inject lateinit var settings: SettingsRepository
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        // Tasks live in memory, so folders left by a previous process (crash, kill, reinstall) are stale.
        appScope.launch(Dispatchers.IO) {
            storage.cleanupAll()
            // Direct-link downloads keep their parts in rust_dl/, which cleanupAll() leaves alone.
            downloadManager.restorePaused(settings.currentDownloadSettings())
        }
        notificationObserver.start()

        // Start the foreground service whenever work appears; it stops itself when the queue empties.
        appScope.launch {
            downloadManager.hasActiveTasks.filter { it }.collect { DownloadService.start(this@WhaleApp) }
        }
        // Unpack yt-dlp, ffmpeg and aria2c in the background so the first download starts quickly.
        appScope.launch {
            if (ytDlp.initialize().isSuccess) updater.updateIfDue()
        }
    }
}


