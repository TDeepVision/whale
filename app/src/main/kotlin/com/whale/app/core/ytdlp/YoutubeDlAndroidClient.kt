package com.whale.app.core.ytdlp

import android.content.Context
import com.whale.app.BuildConfig
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.YtDlpChannel
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YoutubeDlAndroidClient @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : YtDlpClient {

    private val initMutex = Mutex()

    /**
     * An update replaces yt-dlp's own files, so it must not run while a process uses them. Updates hold
     * this lock and wait for running processes to end; new processes wait while the lock is held.
     */
    private val updateLock = Mutex()
    private val runningProcesses = AtomicInteger(0)

    @Volatile
    private var initialized = false

    override suspend fun initialize(): Result<Unit> = withContext(io) {
        initMutex.withLock {
            if (initialized) return@withContext Result.success(Unit)
            runCatching {
                YoutubeDL.init(context)
                FFmpeg.init(context)
                Aria2c.init(context)
                initialized = true
            }.onFailure { rethrowIfCancelled(it) }
        }
    }

    override suspend fun fetchMediaJson(
        url: String,
        settings: DownloadSettings,
        env: DownloadEnvironment,
    ): Result<String> = runInfo(url, YtDlpCommandBuilder.playlistInfoArgs(settings, env))

    override suspend fun fetchVideoJson(
        url: String,
        settings: DownloadSettings,
        env: DownloadEnvironment,
        playlistItem: Int,
    ): Result<String> = runInfo(url, YtDlpCommandBuilder.videoInfoArgs(settings, env, playlistItem))

    override suspend fun reselectJson(
        infoJsonPath: String,
        settings: DownloadSettings,
        env: DownloadEnvironment,
    ): Result<String> =
        execute(emptyList(), YtDlpCommandBuilder.reselectArgs(infoJsonPath, settings, env), "info-${UUID.randomUUID()}", null)

    override suspend fun download(
        plan: DownloadPlan,
        processId: String,
        onProgress: (percent: Float, line: String) -> Unit,
    ): Result<String> = if (plan.infoJsonPath != null) {
        // The info was already fetched: yt-dlp skips extraction (about 10 s on YouTube) and starts downloading.
        execute(emptyList(), plan.args + listOf("--load-info-json", plan.infoJsonPath), processId, onProgress)
    } else {
        execute(listOf(plan.url), plan.args, processId, onProgress)
    }

    override suspend fun outputPath(plan: DownloadPlan): Result<String> {
        val infoJsonPath = plan.infoJsonPath ?: return Result.failure(IllegalArgumentException("Needs a saved lookup"))
        return execute(
            emptyList(), plan.args + listOf("--no-sponsorblock", "--simulate", "--print", "filename", "--load-info-json", infoJsonPath), "info-${UUID.randomUUID()}", null,
        ).mapCatching { out -> out.lines().last { it.isNotBlank() }.trim() }
    }

    override suspend fun runCommand(
        urls: List<String>,
        args: List<String>,
        processId: String,
        onProgress: (percent: Float, line: String) -> Unit,
    ): Result<String> = execute(urls, args, processId, onProgress)

    override suspend fun update(channel: YtDlpChannel): Result<YtDlpUpdateResult> = withContext(io) {
        initialize().mapCatching {
            updateLock.withLock {
                while (runningProcesses.get() > 0) delay(UPDATE_POLL_MILLIS)
                applyUpdate(channel)
            }
        }.onFailure { rethrowIfCancelled(it) }
    }

    private fun applyUpdate(channel: YtDlpChannel): YtDlpUpdateResult {
        val target = when (channel) {
            YtDlpChannel.Stable -> YoutubeDL.UpdateChannel.STABLE
            YtDlpChannel.Nightly -> YoutubeDL.UpdateChannel.NIGHTLY
            YtDlpChannel.Master -> YoutubeDL.UpdateChannel.MASTER
        }
        return when (YoutubeDL.getInstance().updateYoutubeDL(context, target)) {
            YoutubeDL.UpdateStatus.DONE -> YtDlpUpdateResult.Updated(version())
            else -> YtDlpUpdateResult.AlreadyUpToDate
        }
    }

    override fun version(): String? = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    private suspend fun runInfo(url: String, args: List<String>): Result<String> =
        execute(listOf(url), args, "info-${UUID.randomUUID()}", null)

    private suspend fun execute(
        urls: List<String>,
        args: List<String>,
        processId: String,
        onProgress: ((Float, String) -> Unit)?,
    ): Result<String> = withContext(io) {
        initialize().onFailure { return@withContext Result.failure(it) }
        // Waits here while yt-dlp is being updated; counted under the lock so an update cannot start in between.
        updateLock.withLock { runningProcesses.incrementAndGet() }
        try {
        val isInfo = processId.startsWith("info-")
        // Debug builds ask yt-dlp for verbose output on lookups so the timing log shows each phase.
        val finalArgs = if (BuildConfig.DEBUG && isInfo) args + "-v" else args
        val request = YoutubeDLRequest(urls).addCommands(finalArgs)
        val startedAt = PerfLog.now()
        val label = if (isInfo) "info" else "dl"
        PerfLog.log("[$label] start ${urls.firstOrNull()}")
        coroutineScope {
            // execute() blocks and ignores interruption, so it runs in a child and the process is
            // killed explicitly when this coroutine is cancelled.
            val running = async {
                runCatching {
                    val response = YoutubeDL.getInstance().execute(request, processId) { percent, _, line ->
                        PerfLog.line(label, startedAt, line)
                        onProgress?.invoke(percent, line)
                    }
                    PerfLog.since("[$label] finished", startedAt)
                    if (BuildConfig.DEBUG) response.err.lineSequence().filter { it.isNotBlank() }.take(80).forEach { PerfLog.log("stderr: ${it.take(200)}") }
                    response.out
                }
            }
            try {
                running.await()
            } catch (e: CancellationException) {
                YoutubeDL.getInstance().destroyProcessById(processId)
                throw e
            }
        }
        } finally {
            runningProcesses.decrementAndGet()
        }
    }

    private fun rethrowIfCancelled(error: Throwable) {
        if (error is CancellationException) throw error
    }

    private companion object {
        const val UPDATE_POLL_MILLIS = 300L
    }
}




