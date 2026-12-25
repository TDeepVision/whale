package com.whale.app.core.download

import androidx.annotation.StringRes
import com.whale.app.R
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings

/** What a running download is doing. [labelRes] is shown with the progress line, except while bytes simply arrive. */
enum class DownloadPhase(@StringRes val labelRes: Int?) {
    Connecting(R.string.state_connecting),

    /** Connecting, with a part already downloaded earlier. */
    Resuming(R.string.state_resuming),
    Downloading(null),

    /** Nothing arrives at the moment; the engine keeps trying. */
    Reconnecting(R.string.state_reconnecting),

    /** Everything is downloaded; yt-dlp merges and tags it. */
    Processing(R.string.state_processing),
}

sealed interface DownloadState {
    data object Queued : DownloadState
    data object FetchingInfo : DownloadState
    data class Running(val percent: Float, val line: String, val phase: DownloadPhase = DownloadPhase.Downloading) : DownloadState

    /** An engine download stopped by the user; its partial files are kept and Retry resumes it. */
    data class Paused(val downloaded: Long, val total: Long?) : DownloadState
    data class Completed(val files: List<ExportedFile>) : DownloadState

    /** [message] is a short summary; [report] is the full error text for "copy error report". */
    data class Failed(val kind: FailureKind, val message: String, val report: String) : DownloadState
    data object Canceled : DownloadState

    val isActive: Boolean get() = this is Queued || this is FetchingInfo || this is Running

    /** Neither running nor resumable: "clear finished" removes these. */
    val isFinished: Boolean get() = !isActive && this !is Paused
}

/** What to download. [info] may be pre-fetched (format selection page); otherwise it is fetched first. */
data class DownloadRequest(
    val url: String,
    val settings: DownloadSettings,
    val options: DownloadRequestOptions = DownloadRequestOptions(),
    val info: VideoInfo? = null,
    /** Saved lookup result for [info]; lets the download skip extraction. */
    val infoJsonPath: String? = null,
    /** Shown as the task title until the real title is fetched (for example a playlist entry title). */
    val titleHint: String? = null,
    /** Set when the link is a plain file handled by the Rust engine instead of yt-dlp. */
    val direct: DirectInfo? = null,
    /** The formats the engine started with ("137+140"), so that a retry carries on with the same ones. */
    val streamFormats: String? = null,
    /** How often yt-dlp could not finish the streams the engine fetched. */
    val failedMerges: Int = 0,
)

data class DownloadTask(
    val id: String,
    val request: DownloadRequest,
    val title: String,
    val author: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int?,
    val sizeBytes: Double?,
    val state: DownloadState,
    val createdAtMillis: Long,
) {
    /** The Rust engine's ids for this task: the link itself, or one per stream. Empty while yt-dlp downloads. */
    val engineIds: List<String>
        get() = if (request.direct != null) listOf(id) else request.streamFormats?.let { StreamDownloader.idsOf(id, it.split('+').size) }.orEmpty()

    /** Only the Rust engine can stop and carry on later, and only while it still downloads. */
    val canPause: Boolean
        get() = engineIds.isNotEmpty() && (state as? DownloadState.Running)?.let { it.phase != DownloadPhase.Processing } == true
}


