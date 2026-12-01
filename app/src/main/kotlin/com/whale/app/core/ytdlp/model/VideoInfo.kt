// Adapted from Seal (GPL-3.0), com.junkfood.seal.util.VideoInfo. Field names match yt-dlp's JSON output.
package com.whale.app.core.ytdlp.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Result of an info request: either a single video or a playlist. */
sealed interface MediaInfo

@Serializable
data class VideoInfo(
    val id: String = "",
    val title: String = "",
    val formats: List<Format>? = emptyList(),
    val thumbnail: String? = null,
    val description: String? = null,
    val uploader: String? = null,
    @SerialName("uploader_id") val uploaderId: String? = null,
    val subtitles: Map<String, List<SubtitleFormat>> = emptyMap(),
    @SerialName("automatic_captions") val automaticCaptions: Map<String, List<SubtitleFormat>> = emptyMap(),
    val duration: Double? = null,
    @SerialName("view_count") val viewCount: Long? = null,
    @SerialName("webpage_url") val webpageUrl: String? = null,
    val tags: List<String>? = emptyList(),
    @SerialName("live_status") val liveStatus: String? = null,
    @SerialName("comment_count") val commentCount: Int? = null,
    val chapters: List<Chapter>? = null,
    @SerialName("like_count") val likeCount: Int? = null,
    val channel: String? = null,
    @SerialName("upload_date") val uploadDate: String? = null,
    val availability: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    @SerialName("webpage_url_basename") val webpageUrlBasename: String? = null,
    @SerialName("webpage_url_domain") val webpageUrlDomain: String? = null,
    val extractor: String? = null,
    @SerialName("extractor_key") val extractorKey: String = "",
    val playlist: String? = null,
    @SerialName("playlist_index") val playlistIndex: Int? = null,
    @SerialName("display_id") val displayId: String? = null,
    val fulltitle: String? = null,
    @SerialName("duration_string") val durationString: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val format: String? = null,
    @SerialName("format_id") val formatId: String? = null,
    val ext: String = "",
    val protocol: String? = null,
    @SerialName("format_note") val formatNote: String? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    val tbr: Double? = null,
    val width: Double? = null,
    val height: Double? = null,
    val resolution: String? = null,
    val fps: Double? = null,
    @SerialName("dynamic_range") val dynamicRange: String? = null,
    val vcodec: String? = null,
    val vbr: Double? = null,
    val acodec: String? = null,
    val abr: Double? = null,
    val asr: Int? = null,
    val epoch: Long? = null,
    @SerialName("requested_downloads") val requestedDownloads: List<RequestedDownload>? = null,
    @SerialName("requested_formats") val requestedFormats: List<Format>? = null,
    val filename: String? = null,
    @SerialName("_type") val type: String? = null,
) : MediaInfo {
    /** Best human-readable author name. */
    val author: String get() = uploader ?: channel ?: uploaderId.orEmpty()

    /** Approximate size in bytes, or null if unknown. */
    val approxSizeBytes: Double? get() = fileSize ?: fileSizeApprox

    /**
     * False only when the link offers no video at all. The top-level [vcodec] describes the streams yt-dlp
     * happened to pick during the lookup, so it only counts when there is no format list.
     */
    val hasVideo: Boolean
        get() = formats.orEmpty().filter { it.isDownloadable }.let { usable ->
            if (usable.isEmpty()) vcodec != "none" else usable.any { !it.isAudioOnly }
        }

    /** URL to re-fetch this video, preferring the original URL. */
    val sourceUrl: String? get() = originalUrl ?: webpageUrl
}

@Serializable
data class Format(
    @SerialName("format_id") val formatId: String? = null,
    @SerialName("format_note") val formatNote: String? = null,
    val ext: String? = null,
    val acodec: String? = null,
    val vcodec: String? = null,
    val url: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val fps: Double? = null,
    @SerialName("audio_ext") val audioExt: String? = null,
    @SerialName("video_ext") val videoExt: String? = null,
    val format: String? = null,
    val resolution: String? = null,
    val vbr: Double? = null,
    val abr: Double? = null,
    val tbr: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
) {
    /**
     * yt-dlp marks a missing video stream with codec "none" or extension "none". It sets `audio_ext`
     * only on audio-only streams, so for audio the extension is consulted only when the codec is unknown.
     * An unknown audio codec next to a video stream is treated as muxed, as yt-dlp itself does.
     */
    private val hasVideo: Boolean get() = vcodec != "none" && videoExt != "none"
    private val hasAudio: Boolean
        get() = if (acodec != null) acodec != "none" else audioExt != "none" || hasVideo

    val isAudioOnly: Boolean get() = !hasVideo && hasAudio
    val isVideoOnly: Boolean get() = hasVideo && !hasAudio

    /** One stream carrying both video and audio. Formats with unknown codecs count as combined. */
    val isCombined: Boolean get() = hasVideo && hasAudio

    /** False for storyboards and other non-media entries that cannot be downloaded as a video. */
    val isDownloadable: Boolean get() = !formatId.isNullOrEmpty() && ext != "mhtml" && (hasVideo || hasAudio)

    val sizeBytes: Double? get() = fileSize ?: fileSizeApprox
}

@Serializable
data class Chapter(
    val title: String? = null,
    @SerialName("start_time") val startTime: Double? = null,
    @SerialName("end_time") val endTime: Double? = null,
)

@Serializable
data class RequestedDownload(
    @SerialName("requested_formats") val requestedFormats: List<Format>? = emptyList(),
    @SerialName("format_id") val formatId: String? = null,
    @SerialName("format_note") val formatNote: String? = null,
    val ext: String? = null,
    val acodec: String? = null,
    val vcodec: String? = null,
    val url: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val fps: Double? = null,
    @SerialName("audio_ext") val audioExt: String? = null,
    @SerialName("video_ext") val videoExt: String? = null,
    val format: String? = null,
    val resolution: String? = null,
    val vbr: Double? = null,
    val abr: Double? = null,
    val tbr: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
    val filename: String? = null,
) {
    fun toFormat(): Format = Format(
        formatId = formatId,
        formatNote = formatNote,
        ext = ext,
        acodec = acodec,
        vcodec = vcodec,
        url = url,
        width = width,
        height = height,
        fps = fps,
        audioExt = audioExt,
        videoExt = videoExt,
        format = format,
        resolution = resolution,
        vbr = vbr,
        abr = abr,
        tbr = tbr,
        fileSize = fileSize,
        fileSizeApprox = fileSizeApprox,
    )
}

@Serializable
data class PlaylistInfo(
    val uploader: String? = null,
    val availability: String? = null,
    val channel: String? = null,
    val title: String? = null,
    val description: String? = null,
    @SerialName("_type") val type: String? = null,
    val entries: List<PlaylistEntry>? = emptyList(),
    @SerialName("webpage_url") val webpageUrl: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    @SerialName("extractor_key") val extractorKey: String? = null,
) : MediaInfo

@Serializable
data class Thumbnail(
    val url: String,
    val height: Double = .0,
    val width: Double = .0,
)

@Serializable
data class PlaylistEntry(
    @SerialName("_type") val type: String? = null,
    val ieKey: String? = null,
    val id: String? = null,
    val url: String? = null,
    val title: String? = null,
    val duration: Double? = .0,
    val uploader: String? = null,
    val channel: String? = null,
    val thumbnails: List<Thumbnail>? = emptyList(),
)

@Serializable
data class SubtitleFormat(
    val ext: String,
    val url: String,
    val name: String? = null,
    val protocol: String? = null,
)

/** Shared JSON configuration for decoding yt-dlp output. */
val YtDlpJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/** Decodes the output of `--dump-single-json` into a video or a playlist. */
fun decodeMediaInfo(json: String): MediaInfo {
    val playlist = YtDlpJson.decodeFromString<PlaylistInfo>(json)
    return if (playlist.type == "playlist") playlist else YtDlpJson.decodeFromString<VideoInfo>(json)
}


