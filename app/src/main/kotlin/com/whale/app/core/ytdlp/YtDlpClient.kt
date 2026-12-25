package com.whale.app.core.ytdlp

import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.YtDlpChannel

/** Outcome of a yt-dlp self-update. */
sealed interface YtDlpUpdateResult {
    data class Updated(val version: String?) : YtDlpUpdateResult
    data object AlreadyUpToDate : YtDlpUpdateResult
}

/**
 * The app's only entry point to the yt-dlp engine. All functions are cancellable: cancelling the
 * calling coroutine stops the underlying process.
 */
interface YtDlpClient {
    /** Prepares yt-dlp, ffmpeg and aria2c. Safe to call repeatedly; the work is done once. */
    suspend fun initialize(): Result<Unit>

    /**
     * Resolves a URL into a single video or a flat playlist listing and returns yt-dlp's raw JSON
     * (`--dump-single-json`). Parsing and caching are the caller's job.
     */
    suspend fun fetchMediaJson(url: String, settings: DownloadSettings, env: DownloadEnvironment): Result<String>

    /** Resolves one video (optionally the [playlistItem]-th entry of a playlist URL) as raw JSON. */
    suspend fun fetchVideoJson(
        url: String,
        settings: DownloadSettings,
        env: DownloadEnvironment,
        playlistItem: Int = 0,
    ): Result<String>

    /**
     * Picks the default formats again for [settings] from the lookup saved at [infoJsonPath], without asking the
     * site. Returns the same JSON shape as [fetchVideoJson].
     */
    suspend fun reselectJson(infoJsonPath: String, settings: DownloadSettings, env: DownloadEnvironment): Result<String>

    /**
     * Runs the download described by [plan]. [processId] identifies the process; progress is reported
     * as a percentage (0..100) with the latest output line. Returns yt-dlp's stdout.
     */
    suspend fun download(
        plan: DownloadPlan,
        processId: String,
        onProgress: (percent: Float, line: String) -> Unit,
    ): Result<String>

    /** The path yt-dlp would give the finished file of [plan], without downloading anything. */
    suspend fun outputPath(plan: DownloadPlan): Result<String>

    /** Runs raw yt-dlp [args] against [urls] (custom command mode). */
    suspend fun runCommand(
        urls: List<String>,
        args: List<String>,
        processId: String,
        onProgress: (percent: Float, line: String) -> Unit,
    ): Result<String>

    suspend fun update(channel: YtDlpChannel): Result<YtDlpUpdateResult>

    fun version(): String?
}

