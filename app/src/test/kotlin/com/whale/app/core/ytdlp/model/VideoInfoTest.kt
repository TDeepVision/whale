package com.whale.app.core.ytdlp.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoInfoTest {
    @Test
    fun `decodes a single video and ignores unknown keys`() {
        val json = """
            {"id":"abc","title":"Hello","uploader":"Alice","extractor_key":"Youtube",
             "formats":[{"format_id":"140","acodec":"mp4a","vcodec":"none","abr":129.5,"filesize":3030000.0}],
             "some_new_yt_dlp_field": {"x": 1}}
        """.trimIndent()

        val info = decodeMediaInfo(json)

        assertTrue(info is VideoInfo)
        info as VideoInfo
        assertEquals("abc", info.id)
        assertEquals("Alice", info.author)
        assertTrue(info.formats!!.single().isAudioOnly)
        assertEquals(3030000.0, info.formats!!.single().sizeBytes!!, 0.0)
    }

    @Test
    fun `decodes a playlist by its type`() {
        val json = """{"_type":"playlist","title":"Mix","entries":[{"id":"1","title":"A"},{"id":"2","title":"B"}]}"""

        val info = decodeMediaInfo(json)

        assertTrue(info is PlaylistInfo)
        assertEquals(2, (info as PlaylistInfo).entries!!.size)
    }

    @Test
    fun `subtitles without a url and http thumbnails are accepted`() {
        val info = decodeMediaInfo(
            """{"id":"a","thumbnail":"http://e.com/t.jpg","subtitles":{"ar":[{"ext":"vtt"}],"en":[{"name":"English"}]}}""",
        ) as VideoInfo

        assertEquals(setOf("ar", "en"), info.subtitles.keys)
        assertEquals("https://e.com/t.jpg", info.thumbnailUrl)
    }

    @Test
    fun `author falls back from uploader to channel to uploader id`() {
        assertEquals("C", VideoInfo(channel = "C", uploaderId = "U").author)
        assertEquals("U", VideoInfo(uploaderId = "U").author)
        assertEquals("", VideoInfo().author)
    }

    @Test
    fun `source url prefers original url`() {
        assertEquals("o", VideoInfo(originalUrl = "o", webpageUrl = "w").sourceUrl)
        assertEquals("w", VideoInfo(webpageUrl = "w").sourceUrl)
        assertNull(VideoInfo().sourceUrl)
    }
}
