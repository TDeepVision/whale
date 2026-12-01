package com.whale.app.core.ytdlp

import com.whale.app.core.ytdlp.model.YtDlpJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RangeFragmentsTest {
    private val piece = 10L * 1024 * 1024

    private fun format(
        id: String = "315",
        size: Long? = 4 * piece + 7,
        url: String = "https://r1.googlevideo.com/v?x=1",
        protocol: String = "https",
        chunk: String = """"downloader_options":{"http_chunk_size":10485760},""",
    ) = """{"format_id":"$id","url":"$url","protocol":"$protocol",$chunk"filesize":$size}"""

    private fun info(vararg formats: String) = """{"id":"v","title":"T","formats":[${formats.joinToString(",")}]}"""

    private fun formatsOf(json: String): List<JsonObject> =
        YtDlpJson.parseToJsonElement(json).jsonObject.getValue("formats").jsonArray.map { it.jsonObject }

    @Test
    fun `pieces cover every byte exactly once`() {
        val format = formatsOf(RangeFragments.rewrite(info(format()), setOf("315"))!!).single()

        assertEquals("http_dash_segments", format.getValue("protocol").jsonPrimitive.content)
        val ranges = format.getValue("fragments").jsonArray.map { fragment ->
            val (url, range) = fragment.jsonObject.getValue("url").jsonPrimitive.content.split("&range=")
            assertEquals("https://r1.googlevideo.com/v?x=1", url)
            range.split("-").map { it.toLong() }
        }
        assertEquals(5, ranges.size)
        assertEquals(0L, ranges.first()[0])
        assertEquals(4 * piece + 6, ranges.last()[1])
        ranges.zipWithNext { a, b -> assertEquals(a[1] + 1, b[0]) }
    }

    @Test
    fun `only the chosen formats change`() {
        val out = RangeFragments.rewrite(info(format("315"), format("701")), setOf("701", "251"))!!
        val (first, second) = formatsOf(out)

        assertFalse("fragments" in first)
        assertEquals("https", first.getValue("protocol").jsonPrimitive.content)
        assertEquals(5, second.getValue("fragments").jsonArray.size)
        assertEquals("T", YtDlpJson.parseToJsonElement(out).jsonObject.getValue("title").jsonPrimitive.content)
    }

    @Test
    fun `small, unsized, other-site and already fragmented streams are left alone`() {
        listOf(
            format(size = piece),
            format(size = null),
            format(url = "https://video.twimg.com/v.mp4?x=1"),
            format(url = "https://googlevideo.com.evil.test/v?x=1"),
            format(protocol = "m3u8_native"),
            format(chunk = ""),
            format(id = "137"),
        ).forEach { assertNull(it, RangeFragments.rewrite(info(it), setOf("315"))) }
        assertNull(RangeFragments.rewrite("not json", setOf("315")))
        assertNull(RangeFragments.rewrite("{}", setOf("315")))
    }
}
