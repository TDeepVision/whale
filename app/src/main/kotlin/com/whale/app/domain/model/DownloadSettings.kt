package com.whale.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class SubtitleConversion(val ytdlpValue: String?) {
    None(null),
    Ass("ass"),
    Lrc("lrc"),
    Srt("srt"),
    Vtt("vtt"),
}

@Serializable
enum class AudioCodecPreference(val sortField: String) {
    Any(""),
    Opus("acodec:opus"),
    M4a("acodec:aac"),
}

@Serializable
enum class AudioQualityPreference(val sortField: String) {
    Any(""),
    High("abr~192"),
    Medium("abr~128"),
    Low("abr~64"),
}

/** Target format when the user asks to convert extracted audio. */
@Serializable
enum class AudioConversion(val ytdlpValue: String) {
    Mp3("mp3"),
    M4a("m4a"),
}

@Serializable
enum class VideoCodecPreference {
    Any,

    /** H.264 and friends: plays everywhere. */
    Compatibility,

    /** AV1 when the device decodes it in hardware, otherwise VP9. */
    Quality,
}

@Serializable
enum class VideoResolutionPreference(val sortField: String) {
    Any(""),
    P2160("res:2160"),
    P1440("res:1440"),
    P1080("res:1080"),
    P720("res:720"),
    P480("res:480"),
    P360("res:360"),
    Lowest("+res"),
}

/** A section of the video to download, in whole seconds. */
@Serializable
data class VideoClip(val startSeconds: Int, val endSeconds: Int)

/** User-level options applied to every download. Persisted by the preferences repository. */
@Serializable
data class DownloadSettings(
    val extractAudio: Boolean = false,
    val createThumbnail: Boolean = false,
    val downloadPlaylist: Boolean = false,
    val subdirectoryByExtractor: Boolean = false,
    val subdirectoryByPlaylistTitle: Boolean = false,
    val downloadSubtitle: Boolean = false,
    val embedSubtitle: Boolean = false,
    val keepSubtitleFiles: Boolean = false,
    val subtitleLanguage: String = DEFAULT_SUBTITLE_LANGUAGE,
    val autoSubtitle: Boolean = false,
    val autoTranslatedSubtitles: Boolean = false,
    val convertSubtitle: SubtitleConversion = SubtitleConversion.None,
    val concurrentFragments: Int = DEFAULT_CONCURRENT_FRAGMENTS,
    val sponsorBlock: Boolean = false,
    val sponsorBlockCategories: String = DEFAULT_SPONSORBLOCK_CATEGORIES,
    val useCookies: Boolean = false,
    val useAria2c: Boolean = false,
    val audioCodec: AudioCodecPreference = AudioCodecPreference.Any,
    val audioQuality: AudioQualityPreference = AudioQualityPreference.Any,
    val convertAudio: Boolean = false,
    val audioConversion: AudioConversion = AudioConversion.Mp3,
    val customFormatSorting: Boolean = false,
    val sortingFields: String = "",
    val videoCodec: VideoCodecPreference = VideoCodecPreference.Quality,
    val videoResolution: VideoResolutionPreference = VideoResolutionPreference.Any,
    val privateMode: Boolean = false,
    val rateLimit: Boolean = false,
    val maxDownloadRateKbps: String = DEFAULT_MAX_RATE_KBPS,
    val privateDirectory: Boolean = false,
    val cropArtwork: Boolean = false,
    /** When true, finished files are copied into the folder picked by the user (SAF tree URI). */
    val useCustomFolder: Boolean = false,
    val customFolderUri: String = "",
    val embedThumbnail: Boolean = false,
    val debug: Boolean = false,
    val useProxy: Boolean = false,
    val proxyUrl: String = "",
    val userAgent: String = "",
    val outputTemplate: String = OutputTemplates.WITH_ID,
    val useDownloadArchive: Boolean = false,
    val embedMetadata: Boolean = true,
    val restrictFilenames: Boolean = false,
    val forceIpv4: Boolean = false,
    val mergeToMkv: Boolean = false,
    val allowCellular: Boolean = false,
    /** SAF tree for videos; empty means the default `Download/Whale`. */
    val videoFolderUri: String = "",
    /** SAF tree for audio; empty means the default `Download/Whale/Audio`. */
    val audioFolderUri: String = "",
    val sdCardEnabled: Boolean = false,
    val sdCardUri: String = "",
    /** SAF tree used by custom commands; empty means the video folder. */
    val customCommandFolderUri: String = "",
    /** 1 = [OutputTemplates.DEFAULT], 2 = [OutputTemplates.WITH_ID], 3 = custom. */
    val outputTemplateKind: Int = 1,
) {
    companion object {
        const val DEFAULT_SUBTITLE_LANGUAGE = "en.*,.*-orig"
        const val DEFAULT_CONCURRENT_FRAGMENTS = 8
        const val DEFAULT_SPONSORBLOCK_CATEGORIES = "default"
        const val DEFAULT_MAX_RATE_KBPS = "1000"
    }
}

/** Moves a folder picked before folders were split per media type into both new fields. */
fun DownloadSettings.migrateFolders(): DownloadSettings =
    if (useCustomFolder && customFolderUri.isNotEmpty() && videoFolderUri.isEmpty()) {
        copy(videoFolderUri = customFolderUri, audioFolderUri = customFolderUri, useCustomFolder = false)
    } else {
        this
    }

/** Null when [template] can name an output file: it must contain the title and end with the extension. */
fun outputTemplateError(template: String): Int? =
    if (template.contains("%(title)") && template.endsWith(OutputTemplates.EXTENSION)) {
        null
    } else {
        com.whale.app.R.string.pref_invalid_input
    }

/** Per-request choices made on the download screen. */
data class DownloadRequestOptions(
    /** Explicit yt-dlp format selector (for example "137+140"); empty means "use sorting". */
    val formatId: String = "",
    val mergeAudioStreams: Boolean = false,
    val videoClips: List<VideoClip> = emptyList(),
    val splitByChapter: Boolean = false,
    val newTitle: String = "",
    /** Set when the video belongs to a playlist download. */
    val playlistUrl: String = "",
    val playlistItem: Int = 0,
    /** Non-null → run this yt-dlp custom command template instead of the normal download. */
    val commandTemplate: String? = null,
)

object OutputTemplates {
    const val BASENAME = "%(title).200B"
    const val EXTENSION = ".%(ext)s"
    const val DEFAULT = "$BASENAME$EXTENSION"
    const val WITH_ID = "$BASENAME [%(id)s]$EXTENSION"
    const val CLIPS = "$BASENAME [%(section_start)d-%(section_end)d]$EXTENSION"
    const val CHAPTERS = "chapter:$BASENAME/%(section_number)d - %(section_title).200B$EXTENSION"
    const val SPLIT = "$BASENAME/$DEFAULT"
    const val PLAYLIST_SUBDIRECTORY_PREFIX = "%(playlist)s/"
}

