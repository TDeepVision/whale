package com.whale.app.domain.model

import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.VideoInfo

/**
 * The streams the user picked on the format page. Picking keeps the selection valid: at most one
 * video (or combined) stream, optionally with one or more audio streams. When [toggle] gets
 * `multiAudio = false`, an audio stream replaces the previously picked one.
 */
data class FormatSelection(val selected: List<Format> = emptyList()) {

    fun toggle(format: Format, multiAudio: Boolean): FormatSelection {
        if (selected.any { it.formatId == format.formatId }) {
            return FormatSelection(selected.filterNot { it.formatId == format.formatId })
        }
        val next = when {
            format.isCombined -> listOf(format)
            format.isVideoOnly -> selected.filter { it.isAudioOnly } + format
            multiAudio -> selected.filterNot { it.isCombined } + format
            else -> selected.filter { it.isVideoOnly } + format
        }
        return FormatSelection(next)
    }

    fun contains(format: Format): Boolean = selected.any { it.formatId == format.formatId }

    val isEmpty: Boolean get() = selected.isEmpty()

    /** yt-dlp format selector: video first, then audio, joined with "+". */
    val formatIdString: String
        get() = selected.sortedBy { it.isAudioOnly }.joinToString("+") { it.formatId.orEmpty() }

    /** The streams by yt-dlp's own names. Next to a video, "audio only" would suggest that the video is left out. */
    val label: String
        get() = selected.joinToString(" + ") { it.format ?: it.formatId.orEmpty() }
            .let { if (isAudioOnly) it else it.replace(" - audio only", "") }

    val mergeAudioStreams: Boolean get() = selected.count { it.isAudioOnly } > 1

    val isAudioOnly: Boolean get() = selected.isNotEmpty() && selected.all { it.isAudioOnly }

    val approxSizeBytes: Double? get() = selected.mapNotNull { it.sizeBytes }.takeIf { it.isNotEmpty() }?.sum()

    companion object {
        /**
         * The formats yt-dlp would pick by default for [info]: for [audioOnly] the best audio stream (`-x` means
         * `bestaudio/best`), otherwise the ones the lookup picked, or the [directFile] with the same picture.
         */
        fun suggested(info: VideoInfo, audioOnly: Boolean): FormatSelection {
            if (audioOnly) {
                // yt-dlp lists formats from worst to best.
                val usable = info.formats.orEmpty().filter { it.isDownloadable }
                (usable.lastOrNull { it.isAudioOnly } ?: usable.lastOrNull { it.isCombined })
                    ?.let { return FormatSelection(listOf(it)) }
            }
            return FormatSelection(directFile(info)?.let(::listOf) ?: picked(info))
        }

        /**
         * X offers the same H.264 video as HLS and as one file, and yt-dlp picks HLS. The file needs no merging and can be
         * paused, so it is the better choice when it has the same height. Null when yt-dlp's pick should stay.
         */
        fun directFile(info: VideoInfo): Format? {
            if (info.extractorKey != "Twitter") return null
            val video = picked(info).takeIf { formats -> formats.all { it.isHls } }?.firstOrNull { !it.isAudioOnly && it.vcodec.orEmpty().startsWith("avc") }
            val height = video?.height ?: return null
            return info.formats.orEmpty()
                .filter { it.isDownloadable && it.isCombined && it.isDirectFile && it.height == height }
                .maxByOrNull { it.tbr ?: 0.0 }
                // The estimate comes from the highest bit rate X allows, which can be several times too much.
                ?.copy(fileSizeApprox = null)
        }

        /** The formats the lookup picked. */
        private fun picked(info: VideoInfo): List<Format> = info.requestedFormats?.takeIf { it.isNotEmpty() }
            ?: info.requestedDownloads?.firstOrNull()?.let { download ->
                download.requestedFormats?.takeIf { it.isNotEmpty() } ?: listOf(download)
            }
            ?: emptyList()
    }
}

/** The formats of [info] grouped for display. Storyboards and similar entries are left out. */
data class FormatGroups(
    val combined: List<Format>,
    val videoOnly: List<Format>,
    val audioOnly: List<Format>,
) {
    companion object {
        fun of(info: VideoInfo): FormatGroups {
            val usable = info.formats.orEmpty().filter { it.isDownloadable }
            return FormatGroups(
                combined = usable.filter { it.isCombined }.sortedByDescending { it.height ?: 0.0 },
                videoOnly = usable.filter { it.isVideoOnly }.sortedByDescending { it.height ?: 0.0 },
                audioOnly = usable.filter { it.isAudioOnly }.sortedByDescending { it.abr ?: it.tbr ?: 0.0 },
            )
        }
    }
}
