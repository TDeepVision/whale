// Adapted from Seal (GPL-3.0), com.junkfood.seal.util.DownloadUtil. Rewritten as pure functions so the
// generated yt-dlp arguments can be unit-tested without Android.
package com.whale.app.core.ytdlp

import com.whale.app.core.download.ProgressSmoother
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.OutputTemplates
import com.whale.app.domain.model.VideoCodecPreference
import java.util.Locale

/** Device- and app-specific values the builder needs but cannot compute itself. */
data class DownloadEnvironment(
    /** Per-task staging directory. Finished files are written here, then exported by the app. */
    val stagingDir: String,
    /** Directory for partial downloads, kept apart so the staging dir only holds finished files. */
    val tempDir: String,
    /** Persistent yt-dlp cache (player scripts, solved challenges). The library disables it by default. */
    val cacheDir: String,
    val cookiesFile: String,
    val archiveFile: String,
    /** Where a yt-dlp `--config` file for artwork cropping would be written. */
    val configFile: String,
    val av1HardwareDecoding: Boolean,
)

/** Everything needed to run one download. */
data class DownloadPlan(
    val url: String,
    val args: List<String>,
    /** Saved lookup result to download from, so yt-dlp does not extract the video a second time. */
    val infoJsonPath: String?,
    /** Directory the finished files are written to. */
    val outputDir: String,
    /** True when the download produces audio only. */
    val isAudio: Boolean,
    /** Content for [DownloadEnvironment.configFile], or null when no config file is needed. */
    val configFileContent: String?,
)

object YtDlpCommandBuilder {
    private const val CROP_ARTWORK_COMMAND =
        """--ppa "ffmpeg: -c:v mjpeg -vf crop=\"'if(gt(ih,iw),iw,ih)':'if(gt(iw,ih),ih,iw)'\"""""
    private const val SOCKET_TIMEOUT_SECONDS = "5"
    private const val MAX_RATE_KBPS_LIMIT = 1_000_000
    private const val EMPTY_TEMPLATE_MESSAGE =
        "The custom command template is empty. Edit it in Settings > Custom command."
    private val YT_DLP_NAMES = setOf("yt-dlp", "yt_dlp", "youtube-dl")

    /**
     * Arguments for `--dump-single-json` on a playlist URL (flat listing, no format resolution).
     * Lookups never pass `-x`: one lookup serves both audio and video downloads of the same link.
     */
    fun playlistInfoArgs(settings: DownloadSettings, env: DownloadEnvironment): List<String> =
        buildArgs {
            addCommon(env)
            opt("--flat-playlist")
            opt("--dump-single-json")
            opt("-o", OutputTemplates.BASENAME)
            opt("-R", "1")
            opt("--socket-timeout", SOCKET_TIMEOUT_SECONDS)
            addFormatSorter(settings, sorter(settings, env))
            addNetworkOptions(settings, env)
            if (settings.restrictFilenames) opt("--restrict-filenames")
        }

    /** Arguments for resolving one video's metadata and formats. */
    fun videoInfoArgs(
        settings: DownloadSettings,
        env: DownloadEnvironment,
        playlistItem: Int = 0,
    ): List<String> = buildArgs {
        addCommon(env)
        opt("-o", OutputTemplates.BASENAME)
        if (settings.restrictFilenames) opt("--restrict-filenames")
        addFormatSorter(settings, sorter(settings, env))
        addNetworkOptions(settings, env)
        if (settings.autoSubtitle) {
            opt("--write-auto-subs")
            if (!settings.autoTranslatedSubtitles) opt("--extractor-args", "youtube:skip=translated_subs")
        }
        if (playlistItem != 0) {
            opt("--playlist-items", playlistItem.toString())
            opt("--dump-json")
        } else {
            opt("--dump-single-json")
        }
        opt("-R", "1")
        opt("--no-playlist")
        opt("--socket-timeout", SOCKET_TIMEOUT_SECONDS)
    }

    /** Arguments for picking the default formats again from a saved lookup (no network). */
    fun reselectArgs(infoJsonPath: String, settings: DownloadSettings, env: DownloadEnvironment): List<String> = buildArgs {
        addCommon(env)
        opt("-o", OutputTemplates.BASENAME)
        addFormatSorter(settings, sorter(settings, env))
        opt("--load-info-json", infoJsonPath)
        opt("--dump-single-json")
        opt("--no-playlist")
    }

    /** What decides which formats yt-dlp picks by default. A saved lookup only shows the pick for these settings. */
    fun selectionKey(settings: DownloadSettings, av1HardwareDecoding: Boolean): String =
        if (settings.customFormatSorting && settings.sortingFields.isNotEmpty()) {
            settings.sortingFields
        } else {
            joinNotEmpty(videoSorter(settings, av1HardwareDecoding), audioSorter(settings))
        }

    /**
     * Builds the download command for [info].
     *
     * @param archiveContent current content of the download archive, used to skip already-downloaded
     * videos. Pass null when the archive file does not exist yet.
     */
    fun downloadPlan(
        info: VideoInfo,
        settings: DownloadSettings,
        options: DownloadRequestOptions,
        env: DownloadEnvironment,
        archiveContent: String? = null,
        infoJsonPath: String? = null,
    ): Result<DownloadPlan> {
        val url = options.playlistUrl.ifEmpty { info.sourceUrl }
            ?: return Result.failure(IllegalArgumentException("No URL available for ${info.id}"))

        if (settings.useDownloadArchive && archiveContent != null && isArchived(info, archiveContent)) {
            return Result.failure(AlreadyDownloadedException(info.id))
        }

        val isAudio = settings.extractAudio || !info.hasVideo
        val baseDir = env.stagingDir
        val pathBuilder = StringBuilder(baseDir)
        val outputPrefix = StringBuilder()
        var configContent: String? = null

        val args = buildArgs {
            addCommon(env)
            opt("--no-mtime")
            opt("--progress-template", "download:" + ProgressSmoother.TEMPLATE)
            // Without these, a short loss of the network ends the download, or leaves a hole in the file where a piece is missing.
            opt("--retry-sleep", "http:linear=1:5")
            opt("--abort-on-unavailable-fragments")
            addNetworkOptions(settings, env)
            if (settings.restrictFilenames) opt("--restrict-filenames")
            if (settings.debug) opt("-v")
            if (settings.useDownloadArchive) opt("--download-archive", env.archiveFile)
            if (settings.rateLimit && settings.maxDownloadRateKbps.isNumberInRange(1, MAX_RATE_KBPS_LIMIT)) {
                opt("-r", "${settings.maxDownloadRateKbps}K")
            }

            if (options.playlistItem != 0 && settings.downloadPlaylist) {
                opt("--playlist-items", options.playlistItem.toString())
                if (settings.subdirectoryByPlaylistTitle && !info.playlist.isNullOrEmpty()) {
                    outputPrefix.append(OutputTemplates.PLAYLIST_SUBDIRECTORY_PREFIX)
                }
            } else {
                opt("--no-playlist")
            }

            if (settings.useAria2c) {
                opt("--downloader", "libaria2c.so")
                opt("--external-downloader-args", "aria2c:\"--summary-interval=1\"")
            } else if (settings.concurrentFragments > 1) {
                opt("--concurrent-fragments", settings.concurrentFragments.toString())
            }

            if (isAudio) {
                configContent = addAudioOptions(info, settings, options, env)
            } else {
                addVideoOptions(settings, options, env)
            }

            if (settings.sponsorBlock) opt("--sponsorblock-remove", settings.sponsorBlockCategories)
            if (settings.createThumbnail) {
                opt("--write-thumbnail")
                opt("--convert-thumbnails", "png")
            }
            if (settings.subdirectoryByExtractor) pathBuilder.append("/${info.extractorKey}")

            opt("-P", pathBuilder.toString())
            opt("-P", "temp:${env.tempDir}")

            options.videoClips.forEach {
                opt("--download-sections", "*%d-%d".format(Locale.US, it.startSeconds, it.endSeconds))
            }
            if (options.newTitle.isNotEmpty()) {
                opt("--replace-in-metadata", "title", ".+", options.newTitle)
            }
            if (options.splitByChapter) {
                opt("-o", OutputTemplates.CHAPTERS)
                opt("--split-chapters")
            }

            val template = when {
                options.splitByChapter -> OutputTemplates.SPLIT
                options.videoClips.isEmpty() -> settings.outputTemplate
                else -> OutputTemplates.CLIPS
            }
            opt("-o", outputPrefix.append(template).toString())
        }

        return Result.success(
            DownloadPlan(
                url = url,
                args = args,
                infoJsonPath = infoJsonPath,
                outputDir = pathBuilder.toString(),
                isAudio = isAudio,
                configFileContent = configContent,
            ),
        )
    }

    /** yt-dlp writes one "extractor id" line per video, with the extractor key in lower case. */
    private fun isArchived(info: VideoInfo, archiveContent: String): Boolean {
        val lines = setOf("${info.extractor} ${info.id}", "${info.extractorKey.lowercase()} ${info.id}")
        return archiveContent.lineSequence().any { it.trim() in lines }
    }

    // ---- video / audio specific options -------------------------------------------------------

    private fun ArgsBuilder.addVideoOptions(
        settings: DownloadSettings,
        options: DownloadRequestOptions,
        env: DownloadEnvironment,
    ) {
        opt("--add-metadata")
        opt("--no-embed-info-json")
        if (options.formatId.isNotEmpty()) {
            opt("-f", options.formatId)
            if (options.mergeAudioStreams) opt("--audio-multistreams")
        } else {
            addFormatSorter(settings, sorter(settings, env))
        }
        if (settings.downloadSubtitle) {
            addSubtitleLanguageOptions(settings)
            if (settings.embedSubtitle) {
                opt("--embed-subs")
                if (settings.keepSubtitleFiles) opt("--write-subs")
            } else {
                opt("--write-subs")
            }
            settings.convertSubtitle.ytdlpValue?.let { opt("--convert-subs", it) }
        }
        if (mergeToMkv(settings)) {
            opt("--remux-video", "mkv")
            opt("--merge-output-format", "mkv")
        }
        if (settings.embedThumbnail) opt("--embed-thumbnail")
        if (options.videoClips.isEmpty()) opt("--embed-chapters")
    }

    /** Returns the content of a yt-dlp config file, or null when none is needed. */
    private fun ArgsBuilder.addAudioOptions(
        info: VideoInfo,
        settings: DownloadSettings,
        options: DownloadRequestOptions,
        env: DownloadEnvironment,
    ): String? {
        var configContent: String? = null
        opt("-x")
        if (settings.downloadSubtitle) {
            opt("--write-subs")
            addSubtitleLanguageOptions(settings)
            settings.convertSubtitle.ytdlpValue?.let { opt("--convert-subs", it) }
        }
        when {
            options.formatId.isNotEmpty() -> {
                opt("-f", options.formatId)
                if (options.mergeAudioStreams) opt("--audio-multistreams")
            }
            settings.convertAudio -> opt("--audio-format", settings.audioConversion.ytdlpValue)
            else -> addFormatSorter(settings, audioSorter(settings))
        }
        if (settings.embedMetadata) {
            opt("--embed-metadata")
            opt("--embed-thumbnail")
            opt("--convert-thumbnails", "jpg")
            if (settings.cropArtwork) {
                configContent = CROP_ARTWORK_COMMAND
                opt("--config", env.configFile)
            }
        }
        opt("--parse-metadata", "%(release_year,upload_date)s:%(meta_date)s")
        if (options.playlistUrl.isNotEmpty()) {
            opt("--parse-metadata", "%(album,playlist,title)s:%(meta_album)s")
            opt("--parse-metadata", "%(track_number,playlist_index)d:%(meta_track)s")
        } else {
            opt("--parse-metadata", "%(album,title)s:%(meta_album)s")
        }
        return configContent
    }

    private fun ArgsBuilder.addSubtitleLanguageOptions(settings: DownloadSettings) {
        if (settings.autoSubtitle) {
            opt("--write-auto-subs")
            if (!settings.autoTranslatedSubtitles) opt("--extractor-args", "youtube:skip=translated_subs")
        }
        settings.subtitleLanguage.takeIf { it.isNotEmpty() }?.let { opt("--sub-langs", it) }
    }

    private fun mergeToMkv(settings: DownloadSettings): Boolean =
        (settings.downloadSubtitle && settings.embedSubtitle) || settings.mergeToMkv

    // ---- shared options -----------------------------------------------------------------------

    private fun ArgsBuilder.addCommon(env: DownloadEnvironment) {
        opt("--cache-dir", env.cacheDir)
    }

    private fun ArgsBuilder.addNetworkOptions(settings: DownloadSettings, env: DownloadEnvironment) {
        if (settings.useProxy) opt("--proxy", settings.proxyUrl)
        if (settings.forceIpv4) opt("-4")
        if (settings.useCookies) opt("--cookies", env.cookiesFile)
        if (settings.userAgent.isNotEmpty()) opt("--add-header", "User-Agent:${settings.userAgent}")
    }

    private fun ArgsBuilder.addFormatSorter(settings: DownloadSettings, sorter: String) {
        if (settings.customFormatSorting && settings.sortingFields.isNotEmpty()) {
            opt("-S", settings.sortingFields)
        } else if (sorter.isNotEmpty()) {
            opt("-S", sorter)
        }
    }

    /** Combined video + audio sort expression used for `-S`. */
    fun sorter(settings: DownloadSettings, env: DownloadEnvironment): String =
        joinNotEmpty(videoSorter(settings, env.av1HardwareDecoding), audioSorter(settings))

    private fun videoSorter(settings: DownloadSettings, av1HardwareDecoding: Boolean): String {
        val codec = when (settings.videoCodec) {
            VideoCodecPreference.Compatibility -> "proto,vcodec:h264,ext"
            VideoCodecPreference.Quality -> if (av1HardwareDecoding) "vcodec:av01" else "vcodec:vp9.2"
            VideoCodecPreference.Any -> ""
        }
        return joinNotEmpty(codec, settings.videoResolution.sortField)
    }

    private fun audioSorter(settings: DownloadSettings): String =
        joinNotEmpty(settings.audioCodec.sortField, settings.audioQuality.sortField)

    private fun joinNotEmpty(vararg parts: String): String =
        parts.filter { it.isNotEmpty() }.joinToString(",")

    private fun String.isNumberInRange(min: Int, max: Int): Boolean =
        toIntOrNull()?.let { it in min..max } == true

    // ---- custom command templates -------------------------------------------------------------

    /**
     * Splits a custom command template into arguments shell-style: whitespace separates, quotes
     * group, backslash escapes outside single quotes, and `#` at the start of a line is a comment.
     * A leading yt-dlp/yt_dlp/youtube-dl token is dropped because the launcher already runs yt-dlp.
     */
    fun splitCommandLine(template: String): List<String> {
        val args = mutableListOf<String>()
        val current = StringBuilder()
        var started = false
        var quote: Char? = null
        var escaped = false
        var lineStart = true
        var i = 0
        while (i < template.length) {
            val c = template[i]
            if (quote == null && lineStart) {
                if (c == '\n' || c == '\r') {
                    i++
                    continue
                }
                if (c.isWhitespace()) {
                    i++
                    continue
                }
                if (c == '#') {
                    while (i < template.length && template[i] != '\n') i++
                    continue
                }
                lineStart = false
            }
            if (escaped) {
                current.append(c)
                started = true
                escaped = false
                i++
                continue
            }
            when (quote) {
                '\'' -> {
                    if (c == '\'') quote = null else current.append(c)
                    started = true
                }
                '"' -> {
                    when (c) {
                        '"' -> quote = null
                        '\\' -> escaped = true
                        else -> current.append(c)
                    }
                    started = true
                }
                else -> when {
                    c == '\\' -> {
                        escaped = true
                        started = true
                    }
                    c == '"' || c == '\'' -> {
                        quote = c
                        started = true
                    }
                    c.isWhitespace() -> {
                        if (started) {
                            args += current.toString()
                            current.clear()
                            started = false
                        }
                        if (c == '\n' || c == '\r') lineStart = true
                    }
                    else -> {
                        current.append(c)
                        started = true
                    }
                }
            }
            i++
        }
        if (started) args += current.toString()
        return if (args.firstOrNull() in YT_DLP_NAMES) args.drop(1) else args
    }

    /**
     * Arguments for running [template] against [url]. The URL itself is passed separately to the
     * client. Paths and cache are appended unless the template sets its own `-P`/`--paths`.
     */
    fun customCommandPlan(url: String, template: String, env: DownloadEnvironment): Result<List<String>> {
        val templateArgs = splitCommandLine(template)
        if (templateArgs.isEmpty()) {
            return Result.failure(IllegalArgumentException(EMPTY_TEMPLATE_MESSAGE))
        }
        val args = templateArgs.toMutableList()
        val userSetsPaths = templateArgs.any {
            it == "-P" || it == "--paths" || it.startsWith("--paths=")
        }
        if (!userSetsPaths) {
            args += "-P"
            args += env.stagingDir
        }
        args += "-P"
        args += "temp:${env.tempDir}"
        args += "--cache-dir"
        args += env.cacheDir
        return Result.success(args)
    }

    // ---- tiny argument DSL --------------------------------------------------------------------

    private class ArgsBuilder {
        val args = mutableListOf<String>()
        fun opt(vararg parts: String) {
            args.addAll(parts)
        }
    }

    private fun buildArgs(block: ArgsBuilder.() -> Unit): List<String> =
        ArgsBuilder().apply(block).args.toList()

}

/** Thrown (inside a failed Result) when the download archive already lists the video. */
class AlreadyDownloadedException(val videoId: String) :
    Exception("Video $videoId is already in the download archive")











