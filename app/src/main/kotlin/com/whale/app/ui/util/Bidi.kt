package com.whale.app.ui.util

/** Wraps technical text (sizes, speeds, codecs) so it keeps left-to-right order inside RTL text. */
fun String.isolateLtr(): String = if (isEmpty()) this else "\u2066$this\u2069"

/** Keeps text that may be in any language, such as "69.00 م.ب", in one piece and in its own direction. */
fun String.isolate(): String = if (isEmpty()) this else "\u2068$this\u2069"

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
