package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpCommandBuilder
import com.whale.app.core.ytdlp.model.MediaInfo
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.core.ytdlp.model.YtDlpJson
import com.whale.app.core.ytdlp.model.decodeMediaInfo
import com.whale.app.di.ApplicationScope
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
    private class Entry(
        val deferred: Deferred<Result<FetchedInfo>>,
        val createdAtMillis: Long,
        /** The selection settings the lookup ran with; its default formats are only right for these. */
        val selection: String,
    ) {
        /** Set once a download waits for this lookup; it then no longer stops when the link field changes. Guarded by [entries]. */
        var claimed = false

        /** The same lookup with the default formats of other selection settings. Guarded by [entries]. */
        val reselected = HashMap<String, Deferred<FetchedInfo>>()
    }

    /** Access-ordered, so the least recently used lookups are evicted first. */
    private val entries = object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean {
            if (size <= MAX_ENTRIES) return false
            val entry = eldest.value
            when {
                !entry.deferred.isActive -> entry.deferred.getCompletedOrNull()?.getOrNull()?.let { storage.deleteInfoJson(it.jsonPath) }
                !entry.claimed -> entry.deferred.cancel()
            }
            return true
        }
    }

    /** Starts (or joins) a lookup without waiting for it. */
    fun prefetch(url: String, settings: DownloadSettings) {
        getOrStart(url, settings)
    }

    /** Result for a link: instant when already looked up, otherwise waits for the running lookup. */
    suspend fun fetch(url: String, settings: DownloadSettings): Result<FetchedInfo> {
        val entry = getOrStart(url, settings)
        return entry.deferred.await().map { forSelection(entry, it, settings) }
    }

    /** Stops a lookup that is still running (for example when the user edited the link), unless a download waits for it. */
    fun cancel(url: String, settings: DownloadSettings) {
        val key = keyOf(url, settings)
        synchronized(entries) {
            val entry = entries[key] ?: return
            if (entry.deferred.isActive && !entry.claimed) {
                entry.deferred.cancel()
                entries.remove(key)
            }
        }
    }

    /**
     * One video for downloading. Reuses a lookup of the same link when it found a single video; otherwise (a playlist
     * entry, or a link that is a playlist) runs a video-specific lookup, which is kept too so a retry can reuse it.
     */
    suspend fun fetchVideo(url: String, settings: DownloadSettings, playlistItem: Int): Result<FetchedInfo> {
        val videoKey = videoKeyOf(url, settings, playlistItem)
        for (key in listOfNotNull(keyOf(url, settings).takeIf { playlistItem == 0 }, videoKey)) {
            val shared = synchronized(entries) { entries[key]?.takeIf(::isUsable)?.also { it.claimed = true } } ?: continue
            val fetched = shared.deferred.await().getOrNull()
            if (fetched?.info is VideoInfo) return Result.success(forSelection(shared, fetched, settings))
        }
        // Runs in the caller's coroutine, so cancelling the download stops this lookup.
        return lookup(url, settings, playlistItem, flat = false).onSuccess {
            synchronized(entries) { entries[videoKey] = Entry(CompletableDeferred(Result.success(it)), PerfLog.now(), selectionOf(settings)) }
        }
    }

    /** A new lookup for a download whose links stopped working. Later downloads of the link share it. */
    suspend fun refresh(url: String, settings: DownloadSettings, playlistItem: Int): Result<FetchedInfo> {
        synchronized(entries) {
            for (key in listOf(keyOf(url, settings), videoKeyOf(url, settings, playlistItem))) entries[key]?.takeIf { !it.deferred.isActive }?.let { entries.remove(key) }
        }
        return fetchVideo(url, settings, playlistItem)
    }

    /**
     * The link may have been looked up before the user changed the type, quality or codec. The formats are the same,
     * but the ones picked by default are not, so they are picked again from the saved lookup.
     */
    private suspend fun forSelection(entry: Entry, fetched: FetchedInfo, settings: DownloadSettings): FetchedInfo {
        val video = fetched.info as? VideoInfo ?: return fetched
        val wanted = selectionOf(settings)
        if (wanted == entry.selection) return fetched
        return synchronized(entries) {
            entry.reselected.getOrPut(wanted) { scope.async(io) { fetched.copy(info = reselect(video, fetched.jsonPath, settings)) } }
        }.await()
    }

    private suspend fun reselect(video: VideoInfo, jsonPath: String, settings: DownloadSettings): VideoInfo {
        val scratch = "info-${UUID.randomUUID()}"
        val picked = try {
            client.reselectJson(jsonPath, settings, storage.environment(scratch, device.av1HardwareDecoding))
                .mapCatching { YtDlpJson.decodeFromString<VideoInfo>(it) }
                .getOrNull()
        } finally {
            storage.cleanup(scratch)
        }
        // Without a new pick, show none rather than one the download would not use.
        return video.copy(
            formats = picked?.formats ?: video.formats,
            formatId = picked?.formatId,
            vcodec = picked?.vcodec ?: video.vcodec,
            acodec = picked?.acodec ?: video.acodec,
            fileSize = picked?.fileSize,
            fileSizeApprox = picked?.fileSizeApprox,
            requestedFormats = picked?.requestedFormats,
            requestedDownloads = picked?.requestedDownloads,
        )
    }

    private fun getOrStart(url: String, settings: DownloadSettings): Entry = synchronized(entries) {
        val key = keyOf(url, settings)
        entries[key]?.takeIf(::isUsable)
            ?: Entry(scope.async(io) { lookup(url, settings, playlistItem = 0, flat = true) }, PerfLog.now(), selectionOf(settings))
                .also { entries[key] = it }
    }

    private fun selectionOf(settings: DownloadSettings) = YtDlpCommandBuilder.selectionKey(settings, device.av1HardwareDecoding)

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
            suspend fun ask() = if (flat) client.fetchMediaJson(url, settings, env) else client.fetchVideoJson(url, settings, env, playlistItem)
            val first = ask()
            // A short network failure (Wi-Fi waking up, a change of network) is worth one more try without asking the user.
            val isNetwork = failureKindOf(first.exceptionOrNull()?.message.orEmpty(), FailureKind.FetchInfo) == FailureKind.Network
            val json = (if (isNetwork) { delay(RETRY_DELAY_MILLIS); ask() } else first).getOrElse { return Result.failure(it) }
            runCatching {
                val info = if (flat) decodeMediaInfo(json) else YtDlpJson.decodeFromString<VideoInfo>(json)
                FetchedInfo(info, storage.saveInfoJson("$url#$playlistItem#${UUID.randomUUID()}", json))
            }
        } finally {
            storage.cleanup(scratch)
            PerfLog.since("lookup ($url)", start)
        }
    }

    private fun videoKeyOf(url: String, settings: DownloadSettings, playlistItem: Int) = keyOf(url, settings) + "\u0000video" + playlistItem

    /** Only settings that change what the site returns belong in the key; others only change the default pick. */
    private fun keyOf(url: String, settings: DownloadSettings): String = listOf(
        url.trim(), settings.useCookies, settings.useProxy, settings.proxyUrl, settings.forceIpv4, settings.userAgent,
    ).joinToString("\u0000")

    private companion object {
        const val MAX_ENTRIES = 8
        const val RETRY_DELAY_MILLIS = 2_000L
        const val TTL_MILLIS = 20 * 60 * 1000L
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> Deferred<T>.getCompletedOrNull(): T? = if (isCompleted && !isCancelled) getCompleted() else null

