package com.whale.app.ui.feature.download

import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask

/**
 * The task the Home progress line follows: the newest one. A finished (or paused) task
 * disappears once the user starts typing a new link after it was created.
 */
fun currentTaskOf(tasks: List<DownloadTask>, dismissedAtMillis: Long): DownloadTask? {
    val newest = tasks.maxByOrNull { it.createdAtMillis } ?: return null
    return newest.takeIf { it.state.isActive || it.createdAtMillis > dismissedAtMillis }
}

/** Progress for the Home bar: 0..1, -1 for an indeterminate bar, null for no bar. */
fun homeProgress(state: DownloadState): Float? = when (state) {
    is DownloadState.Running -> state.percent / 100f
    is DownloadState.Paused -> state.total?.takeIf { it > 0 }?.let { state.downloaded.toFloat() / it } ?: -1f
    is DownloadState.Completed -> 1f
    DownloadState.Queued, DownloadState.FetchingInfo -> -1f
    is DownloadState.Failed, DownloadState.Canceled -> null
}
