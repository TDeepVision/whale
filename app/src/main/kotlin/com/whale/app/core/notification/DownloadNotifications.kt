package com.whale.app.core.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.whale.app.MainActivity
import com.whale.app.R
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.download.FailureKind
import com.whale.app.core.files.FileOpener
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class DownloadNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, context.getString(R.string.channel_service_name), NotificationManager.IMPORTANCE_LOW),
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.channel_progress_name), NotificationManager.IMPORTANCE_LOW),
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULT, context.getString(R.string.channel_result_name), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    /** The persistent notification shown while the foreground service runs. */
    fun serviceNotification(activeCount: Int): Notification =
        NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.notif_service_title))
            .setContentText(context.resources.getQuantityString(R.plurals.notif_service_text, activeCount, activeCount))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** Shows, updates, or clears the notification of [task] according to its state. */
    @SuppressLint("MissingPermission") // guarded by canNotify()
    fun show(task: DownloadTask) {
        if (!canNotify()) return
        val id = notificationId(task.id)
        when (val state = task.state) {
            DownloadState.Queued -> manager.cancel(id)
            DownloadState.FetchingInfo -> manager.notify(id, progressBuilder(task).setContentText(context.getString(R.string.notif_fetching)).setProgress(0, 0, true).build())
            is DownloadState.Running -> manager.notify(id, runningNotification(task, state))
            is DownloadState.Completed -> manager.notify(id, completedNotification(task, state))
            is DownloadState.Failed -> manager.notify(id, failedNotification(task, state))
            DownloadState.Canceled, is DownloadState.Paused -> manager.cancel(id)
        }
    }

    fun clear(taskId: String) = manager.cancel(notificationId(taskId))

    private fun runningNotification(task: DownloadTask, state: DownloadState.Running): Notification {
        val builder = progressBuilder(task).setContentText(state.line.take(MAX_LINE))
        return if (state.percent > 0f) {
            builder.setProgress(100, state.percent.roundToInt().coerceIn(0, 100), false).build()
        } else {
            builder.setProgress(0, 0, true).build()
        }
    }

    private fun progressBuilder(task: DownloadTask) =
        NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(task.title)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, context.getString(R.string.notif_action_cancel), cancelIntent(task.id))

    private fun completedNotification(task: DownloadTask, state: DownloadState.Completed): Notification {
        val open = state.files.firstOrNull { it.isMedia }?.let { FileOpener.viewIntent(context, it) }
        return NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(task.title)
            .setContentText(context.getString(R.string.notif_completed))
            .setContentIntent(open?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) } ?: openAppIntent())
            .setAutoCancel(true)
            .build()
    }

    private fun failedNotification(task: DownloadTask, state: DownloadState.Failed): Notification {
        val title = when (state.kind) {
            FailureKind.AlreadyDownloaded -> R.string.error_already_downloaded
            FailureKind.FetchInfo -> R.string.error_fetch_info
            FailureKind.Storage -> R.string.error_storage
            FailureKind.Generic -> R.string.notif_failed
        }
        return NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(task.title)
            .setContentText(context.getString(title))
            .setStyle(NotificationCompat.BigTextStyle().bigText(state.message.ifEmpty { context.getString(title) }))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun cancelIntent(taskId: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        notificationId(taskId),
        Intent(context, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_CANCEL)
            .putExtra(NotificationActionReceiver.EXTRA_TASK_ID, taskId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val CHANNEL_SERVICE = "download_service"
        const val CHANNEL_PROGRESS = "download_progress"
        const val CHANNEL_RESULT = "download_result"
        const val SERVICE_NOTIFICATION_ID = 1
        private const val MAX_LINE = 120

        /** Stable, positive id per task; never collides with [SERVICE_NOTIFICATION_ID]. */
        fun notificationId(taskId: String): Int = (taskId.hashCode() and 0x7FFFFFFF).coerceAtLeast(2)
    }
}
