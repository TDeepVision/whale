package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.AlreadyDownloadedException
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpCommandBuilder
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.di.ApplicationScope
import com.whale.app.di.IoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Owns the download queue. The UI and the foreground service only observe [tasks]; they never run
 * downloads themselves. All state lives in one immutable list, updated atomically.
 */
@Singleton
class DownloadManager @Inject constructor(
    private val client: YtDlpClient,
    private val fetcher: MediaInfoFetcher,
    private val storage: DownloadStorage,
    private val exporter: OutputExporter,
    private val history: DownloadHistoryDao,
    private val device: DeviceCapabilities,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    /** Number of queued or running tasks; changes far less often than [tasks]. */
    val activeCount: Flow<Int> = tasks.map { list -> list.count { it.state.isActive } }.distinctUntilChanged()

    /** True while at least one task is queued or running. Drives the foreground service. */
    val hasActiveTasks: Flow<Boolean> = tasks.map { list -> list.any { it.state.isActive } }.distinctUntilChanged()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val slots = Semaphore(MAX_PARALLEL_DOWNLOADS)

    /** Adds a task and starts it as soon as a slot is free. Returns the new task id. */
    fun enqueue(request: DownloadRequest): String {
        val id = UUID.randomUUID().toString()
        val info = request.info
        _tasks.update { it + newTask(id, request, info) }
        launch(id)
        return id
    }

    fun cancel(taskId: String) {
        jobs[taskId]?.cancel()
    }

    /** Re-runs a failed or canceled task with its original request. */
    fun retry(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (task.state.isActive) return
        setState(taskId, DownloadState.Queued)
        launch(taskId)
    }

    /** Cancels the task if needed and removes it from the list. */
    fun remove(taskId: String) {
        jobs.remove(taskId)?.cancel()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.state.isActive } }
    }

    /** Marks running tasks as failed, used when Android stops the foreground service. */
    fun interruptAll(message: String) {
        _tasks.value.filter { it.state.isActive }.forEach { task ->
            jobs[task.id]?.cancel()
            setState(task.id, DownloadState.Failed(FailureKind.Generic, message, message))
        }
    }

    private fun launch(taskId: String) {
        jobs[taskId] = scope.launch(io) {
            val self = currentCoroutineContext()[Job]
            try {
                slots.withPermit { runTask(taskId) }
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    storage.cleanup(taskId)
                    // A task removed or interrupted meanwhile keeps its own state.
                    if (_tasks.value.firstOrNull { it.id == taskId }?.state?.isActive == true) {
                        setState(taskId, DownloadState.Canceled)
                    }
                }
                throw e
            } finally {
                // Only remove our own entry: a retry may already have registered a newer job.
                jobs.remove(taskId, self)
            }
        }
    }

    private suspend fun runTask(taskId: String) {
        val request = _tasks.value.firstOrNull { it.id == taskId }?.request ?: return
        val taskStart = PerfLog.now()
        val settings = request.settings
        val env = storage.environment(taskId, device.av1HardwareDecoding)

        var infoJsonPath = request.infoJsonPath
        val info = request.info ?: run {
            setState(taskId, DownloadState.FetchingInfo)
            val fetched = fetcher.fetchVideo(request.url, settings, request.options.playlistItem)
                .getOrElse { return fail(taskId, FailureKind.FetchInfo, it) }
            val video = fetched.info as? VideoInfo
                ?: return fail(taskId, FailureKind.FetchInfo, IllegalStateException("The link points to a playlist"))
            infoJsonPath = fetched.jsonPath
            video.also { updateDetails(taskId, it) }
        }

        val archive = storage.readArchive()
        var plan = YtDlpCommandBuilder
            .downloadPlan(info, settings, request.options, env, archive, infoJsonPath)
            .getOrElse { return fail(taskId, kindOf(it), it) }
        plan.configFileContent?.let { storage.writeConfigFile(taskId, it) }

        PerfLog.since("task: ready to download", taskStart)
        setState(taskId, DownloadState.Running(0f, ""))
        var lastEmit = 0L
        val onProgress = { percent: Float, line: String ->
            // yt-dlp prints many lines per second; the UI only needs a few updates per second.
            val now = PerfLog.now()
            if (now - lastEmit >= PROGRESS_INTERVAL_MILLIS) {
                lastEmit = now
                setState(taskId, DownloadState.Running(percent, line))
            }
        }
        val downloadStart = PerfLog.now()
        var result = client.download(plan, taskId, onProgress)
        PerfLog.since("task: yt-dlp download + postprocessing", downloadStart)
        if (plan.infoJsonPath != null && result.isFailure && looksLikeExpiredLink(result.exceptionOrNull())) {
            // The saved info is old and the stream links in it stopped working: extract again from the URL.
            plan = YtDlpCommandBuilder.downloadPlan(info, settings, request.options, env, archive, null).getOrElse { return fail(taskId, kindOf(it), it) }
            result = client.download(plan, taskId, onProgress)
        }
        result.onFailure { error ->
            // SponsorBlock being unreachable must not discard a finished download.
            if (!(settings.sponsorBlock && error.message.orEmpty().contains(SPONSORBLOCK_UNREACHABLE))) {
                return fail(taskId, FailureKind.Generic, error)
            }
        }

        val exportStart = PerfLog.now()
        val files = exporter.export(storage.stagingDir(taskId), plan.isAudio, settings)
            .getOrElse { return fail(taskId, FailureKind.Storage, it) }
        PerfLog.since("task: export to storage", exportStart)
        PerfLog.since("task: total", taskStart)

        if (!settings.privateMode) recordHistory(info, request, files)
        storage.cleanup(taskId)
        setState(taskId, DownloadState.Completed(files))
    }

    private suspend fun recordHistory(info: VideoInfo, request: DownloadRequest, files: List<ExportedFile>) {
        val title = request.options.newTitle.ifEmpty { info.title }
        val rows = files.filter { it.isMedia }.map { file ->
            DownloadedVideoEntity(
                title = if (request.options.splitByChapter) file.displayName.substringBeforeLast('.') else title,
                author = info.author,
                url = info.sourceUrl ?: request.url,
                thumbnailUrl = info.thumbnail?.replace("http://", "https://").orEmpty(),
                filePath = file.location,
                extractor = info.extractorKey.ifEmpty { "Unknown" },
            )
        }
        history.insertAll(rows)
    }

    private fun fail(taskId: String, kind: FailureKind, error: Throwable) {
        if (error is CancellationException) throw error
        val report = error.message ?: error.toString()
        setState(taskId, DownloadState.Failed(kind, summarizeError(report), report))
        storage.cleanup(taskId)
    }

    private fun kindOf(error: Throwable) =
        if (error is AlreadyDownloadedException) FailureKind.AlreadyDownloaded else FailureKind.Generic

    private fun newTask(id: String, request: DownloadRequest, info: VideoInfo?) = DownloadTask(
        id = id,
        request = request,
        title = info?.title?.ifEmpty { null } ?: request.titleHint ?: request.url,
        author = info?.author.orEmpty(),
        thumbnailUrl = info?.thumbnail?.replace("http://", "https://"),
        durationSeconds = info?.duration?.roundToInt(),
        sizeBytes = info?.approxSizeBytes ?: request.direct?.totalBytes?.toDouble(),
        state = DownloadState.Queued,
        createdAtMillis = System.currentTimeMillis(),
    )

    private fun updateDetails(taskId: String, info: VideoInfo) = _tasks.update { list ->
        list.map {
            if (it.id != taskId) it else it.copy(
                title = info.title.ifEmpty { it.title },
                author = info.author,
                thumbnailUrl = info.thumbnail?.replace("http://", "https://"),
                durationSeconds = info.duration?.roundToInt(),
                sizeBytes = info.approxSizeBytes,
            )
        }
    }

    private fun setState(taskId: String, state: DownloadState) = _tasks.update { list ->
        list.map { if (it.id == taskId) it.copy(state = state) else it }
    }

    companion object {
        const val MAX_PARALLEL_DOWNLOADS = 2
        private const val PROGRESS_INTERVAL_MILLIS = 250L
        private val EXPIRED_LINK_MARKERS = listOf("http error 403", "http error 410", "forbidden", "expired")

        /** Stream links in saved info expire after some hours and then answer 403 or 410. */
        internal fun looksLikeExpiredLink(error: Throwable?): Boolean {
            val text = error?.message.orEmpty().lowercase()
            return EXPIRED_LINK_MARKERS.any { it in text }
        }
        private const val SPONSORBLOCK_UNREACHABLE = "Unable to communicate with SponsorBlock API"
    }
}

/** The most useful single line of a yt-dlp error: its last "ERROR:" line, else the last line. */
fun summarizeError(report: String): String {
    val lines = report.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return lines.lastOrNull { it.startsWith("ERROR", ignoreCase = true) } ?: lines.lastOrNull().orEmpty()
}





