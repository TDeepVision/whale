package com.whale.app.ui.util

import java.util.Locale

private const val KILO = 1024.0

private val DEFAULT_UNITS = listOf("B", "KB", "MB", "GB", "TB")

/**
 * "55.09 MB"-style size: no decimals for bytes, one for KB, two from MB up.
 * Returns an empty string for unknown or non-positive sizes. [units] lets the UI pass localized names.
 */
fun formatBytes(bytes: Double?, locale: Locale = Locale.getDefault(), units: List<String> = DEFAULT_UNITS): String {
    if (bytes == null || bytes <= 0.0) return ""
    var value = bytes
    var unit = 0
    while (value >= KILO && unit < units.lastIndex) {
        value /= KILO
        unit++
    }
    return when (unit) {
        0 -> "%.0f %s".format(locale, value, units[unit])
        1 -> "%.1f %s".format(locale, value, units[unit])
        else -> "%.2f %s".format(locale, value, units[unit])
    }
}

/** "3:05" or "1:02:03". Returns an empty string for unknown durations. */
fun formatDuration(totalSeconds: Int?, locale: Locale = Locale.getDefault()): String {
    if (totalSeconds == null || totalSeconds < 0) return ""
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(locale, hours, minutes, seconds) else "%d:%02d".format(locale, minutes, seconds)
}

