package com.whale.app.core.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.whale.app.core.download.DownloadManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var manager: DownloadManager

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CANCEL) return
        intent.getStringExtra(EXTRA_TASK_ID)?.let(manager::cancel)
    }

    companion object {
        const val ACTION_CANCEL = "com.whale.app.action.CANCEL_DOWNLOAD"
        const val EXTRA_TASK_ID = "task_id"
    }
}
