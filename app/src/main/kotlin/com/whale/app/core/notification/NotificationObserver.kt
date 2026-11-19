package com.whale.app.core.notification

import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Mirrors the download queue into notifications, skipping updates that would look identical. */
@Singleton
class NotificationObserver @Inject constructor(
    private val manager: DownloadManager,
    private val notifications: DownloadNotifications,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val shown = HashMap<String, Any>()

    fun start() {
        scope.launch {
            manager.tasks.collect { tasks ->
                val ids = tasks.mapTo(HashSet()) { it.id }
                (shown.keys - ids).toList().forEach { gone ->
                    notifications.clear(gone)
                    shown.remove(gone)
                }
                tasks.forEach(::update)
            }
        }
    }

    private fun update(task: DownloadTask) {
        val key: Any = when (val state = task.state) {
            // One update per percent: the text line (speed, ETA) changes constantly and would flood the shade.
            is DownloadState.Running -> state.percent.roundToInt()
            else -> state
        }
        if (shown[task.id] == key) return
        shown[task.id] = key
        notifications.show(task)
    }
}

