package com.whale.app.core.download

import com.whale.app.di.ApplicationScope
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadSettings
import com.whale.rust.DownloadEngineInterface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/** A link the Rust engine downloads itself: a plain file, not a web page. */
data class DirectInfo(val fileName: String, val totalBytes: Long?)

/**
 * Asks the Rust engine whether a link is a plain file. Any failure or timeout, or a setting the engine does not
 * support, means "not direct", so yt-dlp is never blocked.
 */
@Singleton
class DirectProbe @Inject constructor(
    private val engine: dagger.Lazy<DownloadEngineInterface>,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    // shortcut: no TTL, LRU of 16; add a TTL if links that change type become a problem.
    /** Access-ordered, so the least recently used probes are evicted first. */
    private val entries = object : LinkedHashMap<String, Deferred<Result<DirectInfo?>>>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Deferred<Result<DirectInfo?>>>): Boolean =
            size > MAX_ENTRIES
    }

    /** Name and size when the link is a plain file; `null` when it is a page, failed, slowed down or proxied. */
    suspend fun probe(url: String, settings: DownloadSettings, timeoutMillis: Long = TIMEOUT_MILLIS): DirectInfo? {
        // The Rust engine has no proxy support and no speed limit; yt-dlp handles the link then.
        if (settings.useProxy || settings.rateLimit || isKnownPage(url)) return null
        val deferred = synchronized(entries) {
            val key = url.trim()
            entries[key]?.takeIf { isUsable(it) } ?: start(key).also { entries[key] = it }
        }
        return withTimeoutOrNull(timeoutMillis) { deferred.await() }?.getOrNull()
    }

    /** Running probes and finished successful ones can be shared; failures cannot, so they are retried. */
    private fun isUsable(deferred: Deferred<Result<DirectInfo?>>): Boolean {
        if (deferred.isCancelled) return false
        if (deferred.isActive) return true
        return deferred.getCompletedOrNull()?.isSuccess == true
    }

    private fun start(key: String): Deferred<Result<DirectInfo?>> = scope.async(io) {
        runCatching { engine.get().probe(key) }
            .map { p -> if (p.isDirectFile) DirectInfo(p.fileName, p.totalBytes?.toLong()) else null }
            .onFailure { if (it is CancellationException) throw it }
    }

    /** Pages of these sites are never plain files, so the question would only cost time. */
    private fun isKnownPage(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host }.getOrNull()?.lowercase() ?: return false
        return host in PAGE_SITES || host.substringAfter('.') in PAGE_SITES && host.substringBefore('.') in PAGE_PREFIXES
    }

    companion object {
        private val PAGE_SITES = setOf("youtube.com", "youtu.be", "tiktok.com", "x.com", "twitter.com")

        /** Other subdomains of these sites can serve files. */
        private val PAGE_PREFIXES = setOf("www", "m", "mobile", "music", "vm", "vt")
        const val TIMEOUT_MILLIS = 5_000L
        private const val MAX_ENTRIES = 16
    }
}
