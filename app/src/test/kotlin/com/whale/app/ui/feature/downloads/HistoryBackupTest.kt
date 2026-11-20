package com.whale.app.ui.feature.downloads

import com.whale.app.data.db.DownloadedVideoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryBackupTest {
    private fun item(
        id: Long,
        title: String,
        url: String,
        filePath: String,
        author: String = "A",
        extractor: String = "Youtube",
    ) = DownloadedVideoEntity(
        id = id,
        title = title,
        author = author,
        url = url,
        thumbnailUrl = "",
        filePath = filePath,
        extractor = extractor,
    )

    @Test
    fun fullBackupRoundTrips() {
        val items = listOf(
            item(5, "Alpha song", "https://a", "p5"),
            item(7, "Beta clip", "https://b", "p7"),
        )

        val back = HistoryBackup.decode(HistoryBackup.encode(items, BackupType.FullBackup))

        assertEquals(items.map { it.title }, back.map { it.title })
        assertEquals(items.map { it.url }, back.map { it.url })
        assertEquals(items.map { it.filePath }, back.map { it.filePath })
        assertTrue(back.all { it.id == 0L })
    }

    @Test
    fun urlListIsOneDistinctUrlPerLine() {
        val items = listOf(
            item(1, "Alpha", "https://a", "p1"),
            item(2, "Beta", "https://a", "p2"),
            item(3, "Gamma", "https://b", "p3"),
        )

        assertEquals("https://a\nhttps://b", HistoryBackup.encode(items, BackupType.UrlList))
    }

    @Test
    fun decodeRejectsGarbage() {
        assertThrows(IllegalArgumentException::class.java) { HistoryBackup.decode("hello") }
    }
}
