package com.whale.app.core.download

import androidx.annotation.StringRes
import com.whale.app.R
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings

/** Why a download failed, so the UI can show a localized title without parsing messages. */
enum class FailureKind(@StringRes val titleRes: Int) {
    Generic(R.string.error_download),
    FetchInfo(R.string.error_fetch_info),
    AlreadyDownloaded(R.string.error_already_downloaded),
    Storage(R.string.error_storage),
}

sealed interface DownloadState {
    data object Queued : DownloadState
    data object FetchingInfo : DownloadState
    data class Running(val percent: Float, val line: String) : DownloadState

    /** A direct-link download stopped by the user; its partial file is kept and Retry resumes it. */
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
)


