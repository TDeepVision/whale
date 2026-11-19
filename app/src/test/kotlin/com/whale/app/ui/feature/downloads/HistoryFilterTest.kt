package com.whale.app.ui.feature.downloads

import com.whale.app.data.db.DownloadedVideoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFilterTest {
    private fun item(id: Long, title: String, author: String = "A", extractor: String = "Youtube") =
        DownloadedVideoEntity(id = id, title = title, author = author, url = "u$id", thumbnailUrl = "", filePath = "p$id", extractor = extractor)

    private val items = listOf(
        item(1, "Alpha song", extractor = "Youtube"),
        item(2, "Beta clip", author = "Zed", extractor = "Twitter"),
        item(3, "Gamma talk", extractor = "Youtube"),
    )
    private val files = mapOf(
        1L to StoredFile(true, 10, "audio/mp4"),
        2L to StoredFile(true, 20, "video/mp4"),
        3L to StoredFile(false, null, "video/x-matroska"),
    )

    private fun ids(filters: HistoryFilters) = HistoryFilter.apply(items, files, filters).map { it.id }

    @Test
    fun `no filters keep everything`() {
        assertEquals(listOf(1L, 2L, 3L), ids(HistoryFilters()))
        assertFalse(HistoryFilters().isActive)
    }

    @Test
    fun `audio and video chips filter by file type`() {
        assertEquals(listOf(1L), ids(HistoryFilters(audio = true)))
        assertEquals(listOf(2L, 3L), ids(HistoryFilters(video = true)))
    }

    @Test
    fun `both type chips or none mean no type filter`() {
        assertEquals(listOf(1L, 2L, 3L), ids(HistoryFilters(audio = true, video = true)))
    }

    @Test
    fun `platform chip filters by extractor`() {
        assertEquals(listOf(1L, 3L), ids(HistoryFilters(platform = "Youtube")))
        assertEquals(listOf(2L), ids(HistoryFilters(platform = "Twitter")))
    }

    @Test
    fun `search matches title or author ignoring case`() {
        assertEquals(listOf(1L), ids(HistoryFilters(query = "ALPHA")))
        assertEquals(listOf(2L), ids(HistoryFilters(query = "zed")))
        assertTrue(ids(HistoryFilters(query = "nothing")).isEmpty())
    }

    @Test
    fun `filters combine`() {
        assertEquals(listOf(3L), ids(HistoryFilters(video = true, platform = "Youtube", query = "talk")))
        assertTrue(HistoryFilters(query = "x").isActive)
    }

    @Test
    fun `files not loaded yet count as video`() {
        val unknown = HistoryFilter.apply(items, emptyMap(), HistoryFilters(video = true))
        assertEquals(3, unknown.size)
        assertTrue(HistoryFilter.apply(items, emptyMap(), HistoryFilters(audio = true)).isEmpty())
    }

    @Test
    fun `pinned platforms come first, then the others by use`() {
        assertEquals(listOf("Youtube", "TikTok", "Twitter"), HistoryFilter.platforms(items))
    }
}
