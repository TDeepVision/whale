package com.whale.app.ui.feature.downloads

import com.whale.app.data.db.DownloadedVideoEntity

enum class MediaType { Audio, Video }

/** What is known about a downloaded file on disk; loaded lazily because it needs I/O. */
data class StoredFile(val exists: Boolean, val sizeBytes: Long?, val mimeType: String) {
    val type: MediaType get() = if (mimeType.startsWith("audio/")) MediaType.Audio else MediaType.Video
}

data class HistoryFilters(
    val audio: Boolean = false,
    val video: Boolean = false,
    /** Extractor name such as "Youtube"; null means every platform. */
    val platform: String? = null,
    val query: String = "",
) {
    val isActive: Boolean get() = audio || video || platform != null || query.isNotBlank()
}

object HistoryFilter {
    /**
     * Applies the type chips (Audio / Video; none or both selected means no type filter), the platform
     * chip and the search text. Files whose details are not loaded yet count as video.
     */
    fun apply(
        items: List<DownloadedVideoEntity>,
        files: Map<Long, StoredFile>,
        filters: HistoryFilters,
    ): List<DownloadedVideoEntity> {
        val query = filters.query.trim()
        val byType = filters.audio != filters.video
        return items.filter { item ->
            val matchesType = !byType || run {
                val type = files[item.id]?.type ?: MediaType.Video
                if (filters.audio) type == MediaType.Audio else type == MediaType.Video
            }
            val matchesPlatform = filters.platform == null || item.extractor == filters.platform
            val matchesQuery = query.isEmpty() ||
                item.title.contains(query, ignoreCase = true) || item.author.contains(query, ignoreCase = true)
            matchesType && matchesPlatform && matchesQuery
        }
    }

    /** The platforms that always get a chip, in this order. */
    val PINNED_PLATFORMS = listOf("Youtube", "TikTok", "Twitter")

    /** Pinned platforms first, then the others found in the history, most used first. */
    fun platforms(items: List<DownloadedVideoEntity>): List<String> {
        val others = items.groupingBy { it.extractor }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .filter { it !in PINNED_PLATFORMS }
        return PINNED_PLATFORMS + others
    }
}
