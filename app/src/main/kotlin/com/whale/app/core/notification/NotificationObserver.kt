package com.whale.app.core.notification

import android.os.SystemClock
import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadPhase
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Mirrors the download queue into notifications, skipping updates that would look identical. The "Notifications"
 * setting turns these off; the foreground service keeps its own notification, which Android requires.
 */
@Singleton
class NotificationObserver @Inject constructor(
    private val manager: DownloadManager,
    private val notifications: DownloadNotifications,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** What was last shown for a task: its state, or only the percentage while it runs. */
    private class Shown(val key: Any, val atMillis: Long)

    private val shown = HashMap<String, Shown>()
    private var wasEnabled = true

    fun start() {
        scope.launch {
            val enabled = settings.appSettings.map { it.notificationsEnabled }.distinctUntilChanged()
            combine(manager.tasks, enabled, ::Pair).collect { (tasks, enabled) -> update(tasks, enabled) }
        }
    }

    private fun update(tasks: List<DownloadTask>, enabled: Boolean) {
        val gone = if (wasEnabled && !enabled) shown.keys.toSet() else shown.keys - tasks.mapTo(HashSet()) { it.id }
        gone.forEach(notifications::clear)
        shown.keys.retainAll(tasks.mapTo(HashSet()) { it.id })
        wasEnabled = enabled
        // Changes are tracked while off too, so turning notifications on does not announce old results.
        tasks.filter(::changed).forEach { if (enabled) notifications.show(it) }
    }

    private fun changed(task: DownloadTask): Boolean {
        val state = task.state
        // One update per percent, at most once a second: the text line (speed, ETA) changes constantly and would flood the shade.
        val key: Any = if (state is DownloadState.Running && state.phase != DownloadPhase.Processing) state.percent.roundToInt() else state
        val previous = shown[task.id]
        val now = SystemClock.elapsedRealtime()
        if (previous?.key == key) return false
        if (key is Int && previous?.key is Int && now - previous.atMillis < MIN_RUNNING_INTERVAL_MILLIS) return false
        shown[task.id] = Shown(key, now)
        return true
    }

    private companion object {
        // Android drops a package's notification updates beyond about 5 per second; one per second per task is plenty for a progress bar.
        const val MIN_RUNNING_INTERVAL_MILLIS = 1_000L
    }
}
