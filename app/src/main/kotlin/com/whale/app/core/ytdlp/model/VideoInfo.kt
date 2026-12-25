// Adapted from Seal (GPL-3.0), com.junkfood.seal.util.VideoInfo. Field names match yt-dlp's JSON output.
package com.whale.app.core.ytdlp.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Result of an info request: either a single video or a playlist. */
sealed interface MediaInfo

/** Only the fields whale uses: an unused one could still fail the whole lookup when a site sends an unexpected type. */
@Serializable
data class VideoInfo(
    val id: String = "",
    val title: String = "",
    val formats: List<Format>? = emptyList(),
    val thumbnail: String? = null,
    val uploader: String? = null,
    @SerialName("uploader_id") val uploaderId: String? = null,
    val channel: String? = null,
    val subtitles: Map<String, List<SubtitleFormat>> = emptyMap(),
    @SerialName("automatic_captions") val automaticCaptions: Map<String, List<SubtitleFormat>> = emptyMap(),
    val duration: Double? = null,
    @SerialName("webpage_url") val webpageUrl: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    val extractor: String? = null,
    @SerialName("extractor_key") val extractorKey: String = "",
    val playlist: String? = null,
    @SerialName("format_id") val formatId: String? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    @SerialName("requested_downloads") val requestedDownloads: List<Format>? = null,
    @SerialName("requested_formats") val requestedFormats: List<Format>? = null,
    @SerialName("_type") val type: String? = null,
) : MediaInfo {
    /** [thumbnail] over https; Android blocks plain http. */
    val thumbnailUrl: String? get() = thumbnail?.replace("http://", "https://")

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
    val ext: String? = null,
    val acodec: String? = null,
    val vcodec: String? = null,
    val height: Double? = null,
    val protocol: String? = null,
    @SerialName("audio_ext") val audioExt: String? = null,
    @SerialName("video_ext") val videoExt: String? = null,
    val format: String? = null,
    val abr: Double? = null,
    val tbr: Double? = null,
    @SerialName("filesize") val fileSize: Double? = null,
    @SerialName("filesize_approx") val fileSizeApprox: Double? = null,
    /** The separate streams behind an entry of [VideoInfo.requestedDownloads]. */
    @SerialName("requested_formats") val requestedFormats: List<Format>? = null,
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

    /** A plain file on the server, not a list of pieces. */
    val isDirectFile: Boolean get() = protocol == "https" || protocol == "http"

    val isHls: Boolean get() = protocol.orEmpty().startsWith("m3u8")

    val sizeBytes: Double? get() = fileSize ?: fileSizeApprox
}

@Serializable
data class PlaylistInfo(
    val uploader: String? = null,
    val channel: String? = null,
    val title: String? = null,
    val entries: List<PlaylistEntry>? = emptyList(),
) : MediaInfo

@Serializable
data class PlaylistEntry(
    val id: String? = null,
    val title: String? = null,
    val duration: Double? = null,
    val uploader: String? = null,
    val channel: String? = null,
    val thumbnails: List<Thumbnail>? = emptyList(),
) {
    /** The largest thumbnail over https; Android blocks plain http. */
    val thumbnailUrl: String? get() = thumbnails?.lastOrNull()?.url?.replace("http://", "https://")
}

@Serializable
data class Thumbnail(val url: String? = null)

/** Some sites send the text itself instead of a `url`; whale only shows the [name]. */
@Serializable
data class SubtitleFormat(val name: String? = null)

/** Shared JSON configuration for decoding yt-dlp output. */
val YtDlpJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/** Decodes the output of `--dump-single-json`. The common case, a single video with a large format list, is parsed once. */
fun decodeMediaInfo(json: String): MediaInfo {
    val video = YtDlpJson.decodeFromString<VideoInfo>(json)
    return if (video.type == "playlist") YtDlpJson.decodeFromString<PlaylistInfo>(json) else video
}
