package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.model.MediaInfo
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.core.ytdlp.model.YtDlpJson
import com.whale.app.core.ytdlp.model.decodeMediaInfo
import com.whale.app.di.ApplicationScope
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A lookup result plus the saved raw JSON a download can start from instead of extracting again. */
data class FetchedInfo(val info: MediaInfo, val jsonPath: String)

/**
 * Looks up what a URL points to. Looking up a YouTube video takes around ten seconds on a phone, so:
 * - lookups can be started early with [prefetch] (as soon as a link is pasted),
 * - a running or finished lookup for the same link is shared instead of repeated,
 * - the raw result is saved so the download itself skips extraction.
 */
@Singleton
class MediaInfoFetcher @Inject constructor(
    private val client: YtDlpClient,
    private val storage: DownloadStorage,
    private val device: DeviceCapabilities,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private class Entry(val deferred: Deferred<Result<FetchedInfo>>, val createdAtMillis: Long)

    /** Access-ordered, so the least recently used lookups are evicted first. */
    private val entries = object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean {
            val evict = size > MAX_ENTRIES
            if (evict) eldest.value.deferred.let { d ->
                if (d.isActive) d.cancel() else d.getCompletedOrNull()?.getOrNull()?.let { storage.deleteInfoJson(it.jsonPath) }
            }
            return evict
        }
    }

    /** Starts (or joins) a lookup without waiting for it. */
    fun prefetch(url: String, settings: DownloadSettings) {
        getOrStart(url, settings)
    }

    /** Result for a link: instant when already looked up, otherwise waits for the running lookup. */
    suspend fun fetch(url: String, settings: DownloadSettings): Result<FetchedInfo> =
        getOrStart(url, settings).deferred.await()

    /** Stops a lookup that is still running (for example when the user edited the link). */
    fun cancel(url: String, settings: DownloadSettings) {
        val key = keyOf(url, settings)
        synchronized(entries) {
            val entry = entries[key] ?: return
            if (entry.deferred.isActive) {
                entry.deferred.cancel()
                entries.remove(key)
            }
        }
    }

    /**
     * One video for downloading. Reuses a lookup of the same link when it found a single video;
     * otherwise (a playlist entry, or a link that is a playlist) runs a video-specific lookup.
     */
    suspend fun fetchVideo(url: String, settings: DownloadSettings, playlistItem: Int): Result<FetchedInfo> {
        if (playlistItem == 0) {
            existing(url, settings)?.let { shared ->
                val result = shared.deferred.await()
                if (result.getOrNull()?.info is VideoInfo) return result
            }
        }
        return lookup(url, settings, playlistItem, flat = false)
    }

    private fun existing(url: String, settings: DownloadSettings): Entry? =
        synchronized(entries) { entries[keyOf(url, settings)]?.takeIf { isUsable(it) } }

    private fun getOrStart(url: String, settings: DownloadSettings): Entry = synchronized(entries) {
        val key = keyOf(url, settings)
        entries[key]?.takeIf { isUsable(it) }?.let { return it }
        val entry = Entry(
            deferred = scope.async(io) { lookup(url, settings, playlistItem = 0, flat = true) },
            createdAtMillis = PerfLog.now(),
        )
        entries[key] = entry
        entry
    }

    /** Running lookups and fresh successful ones can be shared; failures and stale results cannot. */
    private fun isUsable(entry: Entry): Boolean {
        if (entry.deferred.isCancelled) return false
        if (entry.deferred.isActive) return true
        val result = entry.deferred.getCompletedOrNull() ?: return false
        return result.isSuccess && PerfLog.now() - entry.createdAtMillis < TTL_MILLIS
    }

    private suspend fun lookup(url: String, settings: DownloadSettings, playlistItem: Int, flat: Boolean): Result<FetchedInfo> {
        val start = PerfLog.now()
        val scratch = "info-${UUID.randomUUID()}"
        return try {
            val env = storage.environment(scratch, device.av1HardwareDecoding)
            val json = if (flat) {
                client.fetchMediaJson(url, settings, env)
            } else {
                client.fetchVideoJson(url, settings, env, playlistItem)
            }.getOrElse { return Result.failure(it) }
            runCatching {
                val info = if (flat) decodeMediaInfo(json) else YtDlpJson.decodeFromString<VideoInfo>(json)
                FetchedInfo(info, storage.saveInfoJson("$url#$playlistItem#${UUID.randomUUID()}", json))
            }
        } finally {
            storage.cleanup(scratch)
            PerfLog.since("lookup ($url)", start)
        }
    }

    /** Only settings that change what the site returns belong in the key; others re-sort at download time. */
    private fun keyOf(url: String, settings: DownloadSettings): String = listOf(
        url.trim(), settings.useCookies, settings.useProxy, settings.proxyUrl, settings.forceIpv4, settings.userAgent,
    ).joinToString("\u0000")

    private companion object {
        const val MAX_ENTRIES = 8
        const val TTL_MILLIS = 20 * 60 * 1000L
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> Deferred<T>.getCompletedOrNull(): T? = if (isCompleted && !isCancelled) getCompleted() else null

