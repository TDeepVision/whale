package com.whale.app.ui.util

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection

/** Wraps technical text (sizes, speeds, codecs) so it keeps left-to-right order inside RTL text. */
fun String.isolateLtr(): String = if (isEmpty()) this else "\u2066$this\u2069"

/** Turns yt-dlp's raw progress output into a short, readable summary. */
object ProgressText {
    private val DOWNLOAD_LINE = Regex(
        """\[download]\s+([\d.]+)%\s+of\s+~?\s*(\S+)(?:\s+at\s+(\S+(?:\s+B/s)?))?(?:\s+ETA\s+(\S+))?""",
    )

    /** "11.4% • 59.01MiB • 27.68KiB/s • ETA 32:27"; other lines are returned unchanged. */
    fun format(line: String): String {
        val match = DOWNLOAD_LINE.find(line) ?: return line
        val (percent, size, speed, eta) = match.destructured
        return listOfNotNull(
            "$percent%",
            size,
            speed.takeIf { it.isNotEmpty() && !it.startsWith("Unknown") },
            eta.takeIf { it.isNotEmpty() && it != "Unknown" }?.let { "ETA $it" },
        ).joinToString(" • ")
    }
}

/**
 * Lays text out by its own first strong character instead of the app's layout direction.
 * Use it for user content such as video titles, which may be in any language.
 */
fun TextStyle.byContentDirection(): TextStyle = copy(textDirection = TextDirection.Content)
