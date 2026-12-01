package com.whale.app.core.ytdlp

import com.whale.app.core.ytdlp.model.YtDlpJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URI

/**
 * Lets yt-dlp fetch large YouTube streams over several connections.
 *
 * YouTube serves them as one `https` file that yt-dlp reads piece by piece over a single connection, which the
 * server paces (about 10 MB/s measured on a 4K stream, with dips at every new piece). `--concurrent-fragments` only
 * applies to streams made of fragments, so the saved lookup is rewritten to list those pieces as fragments.
 * It is the same shape as yt-dlp's own `youtube:formats=dashy`, limited to the streams being downloaded: for every
 * stream it would bloat the saved lookup, and the changed protocol would change which format yt-dlp prefers.
 */
object RangeFragments {
    private const val MIN_BYTES = 32L * 1024 * 1024
    private const val MIN_PIECE_BYTES = 1024L * 1024

    /** The rewritten lookup, or null when none of [formatIds] can be split. */
    fun rewrite(infoJson: String, formatIds: Set<String>): String? {
        val root = runCatching { YtDlpJson.parseToJsonElement(infoJson) }.getOrNull() as? JsonObject ?: return null
        val formats = root["formats"] as? JsonArray ?: return null
        var changed = false
        val rewritten = formats.map { element ->
            val format = element as? JsonObject
            if (format?.text("format_id") !in formatIds) return@map element
            format?.let(::split)?.also { changed = true } ?: element
        }
        if (!changed) return null
        return JsonObject(root + ("formats" to JsonArray(rewritten))).toString()
    }

    private fun split(format: JsonObject): JsonObject? {
        val url = format.text("url") ?: return null
        val size = (format["filesize"] as? JsonPrimitive)?.longOrNull ?: return null
        // yt-dlp sets a piece size exactly on the streams that must be read in pieces.
        val piece = ((format["downloader_options"] as? JsonObject)?.get("http_chunk_size") as? JsonPrimitive)?.longOrNull
        if (piece == null || piece < MIN_PIECE_BYTES || size < MIN_BYTES) return null
        if (format.text("protocol") != "https" || "fragments" in format || !isYouTubeMedia(url)) return null
        val fragments = (0 until size step piece).map { start ->
            val end = minOf(start + piece, size) - 1
            JsonObject(mapOf("url" to JsonPrimitive("$url&range=$start-$end")))
        }
        return JsonObject(
            format + mapOf<String, JsonElement>(
                "protocol" to JsonPrimitive("http_dash_segments"),
                "fragments" to JsonArray(fragments),
            ),
        )
    }

    private fun isYouTubeMedia(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.rawQuery != null && uri.fragment == null && uri.host.orEmpty().endsWith(".googlevideo.com")
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
