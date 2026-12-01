package com.whale.app.core.download

import java.util.Locale

/**
 * Replaces the speed and ETA in yt-dlp's progress lines with an average over the last few seconds.
 *
 * YouTube streams are fetched in 10 MiB pieces and yt-dlp restarts its speed measurement on every piece, so
 * its number swings from under 1 to over 70 MB/s while the real transfer is steady. Fragmented (HLS/DASH)
 * downloads have no exact size and are already averaged by yt-dlp, so their lines only lose the byte suffix.
 *
 * One instance per download; not thread-safe (yt-dlp's output is read by a single thread).
 */
class ProgressSmoother {
    private class Sample(val millis: Long, val bytes: Long)

    private val samples = ArrayDeque<Sample>()

    fun smooth(line: String, nowMillis: Long): String {
        val match = BYTES.find(line) ?: return line
        val text = line.removeRange(match.range).trimEnd()
        val bytes = match.groupValues[1].toLongOrNull()
        val total = match.groupValues[2].toLongOrNull()
        if (bytes == null || total == null) {
            samples.clear()
            return text
        }

        // Fewer bytes than before: the next stream (audio after video) has started.
        if (samples.isNotEmpty() && bytes < samples.last().bytes) samples.clear()
        if (samples.isEmpty() || nowMillis - samples.last().millis >= SAMPLE_INTERVAL_MILLIS) {
            samples.addLast(Sample(nowMillis, bytes))
        }
        while (samples.size > 2 && nowMillis - samples[1].millis >= WINDOW_MILLIS) samples.removeFirst()

        val elapsed = nowMillis - samples.first().millis
        if (elapsed < MIN_SPAN_MILLIS) return text
        val speed = (bytes - samples.first().bytes) * 1000.0 / elapsed
        if (speed <= 0) return text
        val eta = ((total - bytes).coerceAtLeast(0) / speed).toLong()
        return RATE.replace(text) { "at ${formatRate(speed)} ETA ${formatEta(eta)}" }
    }

    private fun formatRate(bytesPerSecond: Double): String {
        var value = bytesPerSecond
        var unit = 0
        while (value >= 1024 && unit < UNITS.lastIndex) {
            value /= 1024
            unit++
        }
        return String.format(Locale.ROOT, "%.2f%s/s", value, UNITS[unit])
    }

    private fun formatEta(seconds: Long): String =
        if (seconds < 3600) {
            String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
        } else {
            String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        }

    companion object {
        /** yt-dlp's normal line (the library reads the percentage from it) followed by exact byte counts. */
        const val TEMPLATE =
            "[download] %(progress._default_template)s {%(progress.downloaded_bytes)s/%(progress.total_bytes)s}"

        private const val WINDOW_MILLIS = 4_000L
        private const val SAMPLE_INTERVAL_MILLIS = 200L
        private const val MIN_SPAN_MILLIS = 1_000L
        private val UNITS = listOf("B", "KiB", "MiB", "GiB")
        private val BYTES = Regex("""\s*\{(\w+)/(\w+)\}\s*$""")
        private val RATE = Regex("""at\s+\S+(?:\s+B/s)?\s+ETA\s+\S+""")
    }
}
