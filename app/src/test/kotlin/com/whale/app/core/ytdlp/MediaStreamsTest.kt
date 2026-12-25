package com.whale.app.core.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaStreamsTest {
    private fun info(format: String, root: String = "") = """{$root"formats":[{"format_id":"1","ext":"mp4","url":"https://c.tiktokcdn.com/v",$format}]}"""

    @Test
    fun `a plain file carries its headers, cookies and limits`() {
        val json = info(
            """"protocol":"https","filesize":5,"available_at":1700000000,"http_headers":{"Referer":"https://www.tiktok.com/"},
               "cookies":"tt_chain_token=\"ab==\"; Domain=.tiktok.com; Path=/; Secure; Expires=1800000000; sid=x; Domain=.tiktok.com; Path=/",
               "downloader_options":{"http_chunk_size":10485760}""",
        )
        val stream = MediaStreams.of(json, listOf("1"))!!.single()
        assertEquals(mapOf("Referer" to "https://www.tiktok.com/", "Cookie" to "tt_chain_token=ab==; sid=x"), stream.headers)
        assertEquals(10485760L, stream.maxRequestBytes)
        assertEquals(5L, stream.sizeBytes)
        assertEquals(1700000000L, stream.availableAt)
    }

    @Test
    fun `playlists of pieces, live videos, protected and unknown formats are left to yt-dlp`() {
        assertNull(MediaStreams.of(info(""""protocol":"m3u8_native""""), listOf("1")))
        assertNull(MediaStreams.of(info(""""protocol":"https","fragments":[]"""), listOf("1")))
        assertNull(MediaStreams.of(info(""""protocol":"https","has_drm":true"""), listOf("1")))
        assertNull(MediaStreams.of(info(""""protocol":"https"""", root = """"is_live":true,"""), listOf("1")))
        assertNull(MediaStreams.of(info(""""protocol":"https""""), listOf("1", "2")))
        assertNull(MediaStreams.of("not json", listOf("1")))
    }

    @Test
    fun `finished files replace the links of their formats only`() {
        val json = """{"title":"t","formats":[{"format_id":"1","url":"https://a","downloader_options":{"http_chunk_size":1}},{"format_id":"2","url":"https://b"}]}"""
        val changed = MediaStreams.withFiles(json, mapOf("1" to File("/x y/0.mp4")))!!
        assertTrue(changed, changed.contains("file:///") && changed.contains("/x%20y/0.mp4") && changed.contains("https://b"))
        assertFalse(changed.contains("https://a") || changed.contains("http_chunk_size"))
    }
}
