package com.whale.app.core.notification

import android.os.SystemClock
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
    private val runningShownAt = HashMap<String, Long>()

    fun start() {
        scope.launch {
            manager.tasks.collect { tasks ->
                val ids = tasks.mapTo(HashSet()) { it.id }
                (shown.keys - ids).toList().forEach { gone ->
                    notifications.clear(gone)
                    shown.remove(gone)
                    runningShownAt.remove(gone)
                }
                tasks.forEach(::update)
            }
        }
    }

    private fun update(task: DownloadTask) {
        val state = task.state
        val key: Any = when (state) {
            // One update per percent, at most once a second: the text line (speed, ETA) changes constantly and would flood the shade.
            is DownloadState.Running -> state.percent.roundToInt()
            else -> state
        }
        val previous = shown[task.id]
        if (previous == key) return
        if (state is DownloadState.Running && previous is Int) {
            val shownAt = runningShownAt[task.id]
            if (shownAt != null && SystemClock.elapsedRealtime() - shownAt < MIN_RUNNING_INTERVAL_MILLIS) return
        }
        shown[task.id] = key
        if (state is DownloadState.Running) runningShownAt[task.id] = SystemClock.elapsedRealtime()
        notifications.show(task)
    }

    private companion object {
        // Android drops a package's notification updates beyond about 5 per second; one per second per task is plenty for a progress bar.
        const val MIN_RUNNING_INTERVAL_MILLIS = 1_000L
    }
}

