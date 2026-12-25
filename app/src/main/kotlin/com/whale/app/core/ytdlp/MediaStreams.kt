package com.whale.app.core.ytdlp

import com.whale.app.core.ytdlp.model.YtDlpJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File

/** One stream of a video that is a plain file on the site's server, so the Rust engine can fetch it. */
data class MediaStream(
    val formatId: String,
    val url: String,
    val ext: String,
    val headers: Map<String, String>,
    /** The site slows down or refuses requests for more bytes than this. */
    val maxRequestBytes: Long?,
    /** Exact size, when the site told it. */
    val sizeBytes: Long?,
    /** The site refuses the link before this time (seconds since 1970). */
    val availableAt: Long?,
)

/** Reads the streams to download from a saved lookup, and points such a lookup to files that are already here. */
object MediaStreams {
    /** The streams [formatIds], or null when one of them is not a plain file (HLS, DASH, live, protected). */
    fun of(infoJson: String, formatIds: List<String>): List<MediaStream>? {
        val root = runCatching { YtDlpJson.parseToJsonElement(infoJson) }.getOrNull() as? JsonObject ?: return null
        if (formatIds.isEmpty() || root.primitive("is_live")?.booleanOrNull == true) return null
        val formats = (root["formats"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().associateBy { it.text("format_id") }
        return formatIds.map { id -> formats[id]?.let { streamOf(id, it) } ?: return null }
    }

    /** The lookup with the streams in [files] (by format id) read from disk; needs yt-dlp's `--enable-file-urls`. */
    fun withFiles(infoJson: String, files: Map<String, File>): String? {
        val root = runCatching { YtDlpJson.parseToJsonElement(infoJson) }.getOrNull() as? JsonObject ?: return null
        val formats = (root["formats"] as? JsonArray ?: return null).map { element ->
            val format = element as? JsonObject ?: return@map element
            val file = files[format.text("format_id")] ?: return@map element
            JsonObject(format - "downloader_options" + ("url" to JsonPrimitive("file://" + file.toURI().rawPath)))
        }
        return JsonObject(root + ("formats" to JsonArray(formats))).toString()
    }

    private fun streamOf(id: String, format: JsonObject): MediaStream? {
        val url = format.text("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return null
        if (format.text("protocol") !in PLAIN_PROTOCOLS || "fragments" in format || format.primitive("has_drm")?.booleanOrNull == true) return null
        val headers = (format["http_headers"] as? JsonObject).orEmpty().mapNotNull { (name, value) -> value.text()?.let { name to it } }.toMap()
        val cookies = format.text("cookies")?.let(::cookieHeader).orEmpty()
        return MediaStream(
            formatId = id,
            url = url,
            ext = format.text("ext") ?: return null,
            headers = if (cookies.isEmpty()) headers else headers + ("Cookie" to cookies),
            maxRequestBytes = (format["downloader_options"] as? JsonObject)?.primitive("http_chunk_size")?.longOrNull?.takeIf { it > 0 },
            sizeBytes = format.primitive("filesize")?.longOrNull?.takeIf { it > 0 },
            availableAt = format.primitive("available_at")?.doubleOrNull?.toLong(),
        )
    }

    /**
     * yt-dlp lists the cookies for a stream like `a=1; Domain=.site.com; Path=/; Secure; b="2"; Domain=…`; the
     * request only sends `a=1; b=2`.
     */
    internal fun cookieHeader(cookies: String): String = cookies.split(';')
        .map { it.trim() }
        .filter { '=' in it && it.substringBefore('=').lowercase() !in COOKIE_ATTRIBUTES }
        .joinToString("; ") { "${it.substringBefore('=')}=${it.substringAfter('=').removeSurrounding("\"")}" }

    private fun JsonElement.text(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    private fun JsonObject.text(key: String): String? = primitive(key)?.contentOrNull

    private val PLAIN_PROTOCOLS = setOf("https", "http")
    private val COOKIE_ATTRIBUTES = setOf("domain", "path", "expires", "max-age", "version", "samesite", "comment", "port")
}
