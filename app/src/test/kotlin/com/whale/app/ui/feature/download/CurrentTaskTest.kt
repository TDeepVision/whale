package com.whale.app.ui.feature.download

import com.whale.app.core.download.DownloadRequest
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.download.FailureKind
import com.whale.app.domain.model.DownloadSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrentTaskTest {
    @Test
    fun emptyListHasNoCurrentTask() {
        assertNull(currentTaskOf(emptyList(), 0L))
    }

    @Test
    fun newestTaskWins() {
        val a = task("a", createdAt = 10, state = DownloadState.Running(10f, ""))
        val b = task("b", createdAt = 20, state = DownloadState.Running(10f, ""))
        assertEquals("b", currentTaskOf(listOf(a, b), 0L)?.id)
    }

    @Test
    fun finishedTaskHiddenAfterDismiss() {
        val b = task("b", createdAt = 20, state = DownloadState.Completed(emptyList()))
        assertNull(currentTaskOf(listOf(b), 30L))
    }

    @Test
    fun activeTaskStaysAfterDismiss() {
        val b = task("b", createdAt = 20, state = DownloadState.Running(50f, ""))
        assertEquals("b", currentTaskOf(listOf(b), 30L)?.id)
    }

    @Test
    fun taskStartedAfterDismissShows() {
        val b = task("b", createdAt = 40, state = DownloadState.Completed(emptyList()))
        assertEquals("b", currentTaskOf(listOf(b), 30L)?.id)
    }

    @Test
    fun homeProgressValues() {
        assertEquals(0.45f, homeProgress(DownloadState.Running(45f, ""))!!, 0.0001f)
        assertEquals(0.25f, homeProgress(DownloadState.Paused(50, 200))!!, 0.0001f)
        assertEquals(-1f, homeProgress(DownloadState.Paused(50, null))!!, 0.0001f)
        assertEquals(1f, homeProgress(DownloadState.Completed(emptyList()))!!, 0.0001f)
        assertEquals(-1f, homeProgress(DownloadState.Queued)!!, 0.0001f)
        assertEquals(-1f, homeProgress(DownloadState.FetchingInfo)!!, 0.0001f)
        assertNull(homeProgress(DownloadState.Failed(FailureKind.Generic, "m", "r")))
        assertNull(homeProgress(DownloadState.Canceled))
    }

    private fun task(id: String, createdAt: Long, state: DownloadState) = DownloadTask(
        id = id,
        request = DownloadRequest("https://example.com/$id", DownloadSettings()),
        title = id, author = "", thumbnailUrl = null, durationSeconds = null, sizeBytes = null,
        state = state, createdAtMillis = createdAt,
    )
}
