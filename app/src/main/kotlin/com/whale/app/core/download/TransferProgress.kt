package com.whale.app.core.download

import com.whale.app.ui.util.formatBytes
import com.whale.app.ui.util.formatDuration
import java.util.Locale
import kotlin.math.exp

/**
 * Combines the progress of the files one download consists of (video and audio) into one steady line. The engine
 * already averages each speed; the remaining time follows a slower average, so it does not jump with every dip.
 */
class TransferProgress(expectedBytes: List<Long?>) {
    private class Part(var total: Long?) {
        var downloaded = 0L
        var speed = 0L
    }

    private val parts = expectedBytes.map(::Part)
    private var startedAt: Long? = null
    private var lastGrowth = 0L
    private var lastUpdate: Long? = null
    private var lastEmit: Long? = null
    private var etaSpeed = 0.0

    val downloaded: Long @Synchronized get() = parts.sumOf { it.downloaded }

    /** Null until the size of every file is known. */
    val total: Long? @Synchronized get() = if (parts.all { it.total != null }) parts.sumOf { it.total ?: 0 } else null

    /** The state to show, or null when the last one is recent enough. Called from engine threads. */
    @Synchronized
    fun update(index: Int, bytes: Long, size: Long?, speed: Long, nowMillis: Long): DownloadState.Running? {
        val part = parts[index]
        val grew = bytes > part.downloaded && lastUpdate != null || speed > 0
        part.downloaded = bytes
        part.total = size ?: part.total
        part.speed = speed
        if (grew) {
            lastGrowth = nowMillis
            startedAt = startedAt ?: nowMillis
        }
        val sum = parts.sumOf { it.speed }.toDouble()
        val elapsed = nowMillis - (lastUpdate ?: nowMillis)
        etaSpeed = if (etaSpeed == 0.0) sum else etaSpeed + (sum - etaSpeed) * (1 - exp(-elapsed / ETA_WINDOW_MILLIS))
        lastUpdate = nowMillis
        if (lastEmit?.let { nowMillis - it < INTERVAL_MILLIS } == true) return null
        lastEmit = nowMillis
        return state(sum.toLong(), nowMillis)
    }

    private fun state(speed: Long, now: Long): DownloadState.Running {
        val (done, all) = downloaded to total?.takeIf { it > 0 }
        val started = startedAt
        val phase = when {
            started == null -> if (done > 0) DownloadPhase.Resuming else DownloadPhase.Connecting
            now - lastGrowth >= STALL_MILLIS && done != all -> DownloadPhase.Reconnecting
            else -> DownloadPhase.Downloading
        }
        val eta = if (all != null && started != null && now - started >= ETA_AFTER_MILLIS && etaSpeed >= 1) ((all - done) / etaSpeed).toInt() else null
        val line = listOfNotNull(
            if (done > 0) formatBytes(done.toDouble(), Locale.ROOT) + all?.let { " / " + formatBytes(it.toDouble(), Locale.ROOT) }.orEmpty() else null,
            if (speed > 0) formatBytes(speed.toDouble(), Locale.ROOT) + "/s" else null,
            eta?.takeIf { phase == DownloadPhase.Downloading }?.let { "ETA " + formatDuration(it, Locale.ROOT) },
        ).joinToString(" • ")
        return DownloadState.Running(if (all != null) done * 100f / all else 0f, line, phase)
    }

    private companion object {
        const val INTERVAL_MILLIS = 250L
        const val STALL_MILLIS = 3_000L
        const val ETA_AFTER_MILLIS = 2_000L
        const val ETA_WINDOW_MILLIS = 8_000.0
    }
}
