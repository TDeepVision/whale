package com.whale.app.core.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.whale.app.R
import com.whale.app.core.notification.DownloadNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the process alive while downloads run. It does no work itself: it shows the persistent
 * notification and stops once the queue is empty.
 */
@AndroidEntryPoint
class DownloadService : Service() {
    @Inject lateinit var manager: DownloadManager
    @Inject lateinit var notifications: DownloadNotifications

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observing: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            DownloadNotifications.SERVICE_NOTIFICATION_ID,
            notifications.serviceNotification(activeCount = 1),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        if (observing == null) {
            observing = serviceScope.launch {
                manager.activeCount.collect { active ->
                    if (active == 0) {
                        stopSelf()
                    } else {
                        getSystemService(android.app.NotificationManager::class.java)
                            .notify(DownloadNotifications.SERVICE_NOTIFICATION_ID, notifications.serviceNotification(active))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15+ limits data-sync foreground services; stop cleanly and let the user retry. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timed out (type=$fgsType)")
        manager.interruptAll(getString(R.string.notif_interrupted))
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DownloadService"

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            }.onFailure { Log.w(TAG, "Could not start the download service", it) }
        }
    }
}


