package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.AlreadyDownloadedException
import com.whale.app.core.ytdlp.DownloadEnvironment
import com.whale.app.core.ytdlp.DownloadPlan
import com.whale.app.core.ytdlp.RangeFragments
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpCommandBuilder
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.di.ApplicationScope
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.FormatSelection
import com.whale.app.ui.util.formatBytes
import com.whale.rust.DownloadEngineInterface
import com.whale.rust.DownloadObserver
import com.whale.rust.DownloadOutcome
import com.whale.rust.EngineException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.Locale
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
    private val probe: DirectProbe,
    private val engine: dagger.Lazy<DownloadEngineInterface>,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    /** Number of queued or running tasks; changes far less often than [tasks]. */
    val activeCount: Flow<Int> = tasks.map { list -> list.count { it.state.isActive } }.distinctUntilChanged()

    /** True while at least one task is queued or running. Drives the foreground service. */
    val hasActiveTasks: Flow<Boolean> = activeCount.map { it > 0 }.distinctUntilChanged()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val discardOnCancel: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val slots = Semaphore(MAX_PARALLEL_DOWNLOADS)

    /** Adds a task and starts it as soon as a slot is free. Returns the new task id. */
    fun enqueue(request: DownloadRequest): String {
        val id = UUID.randomUUID().toString()
        _tasks.update { it + newTask(id, request, request.info) }
        launch(id)
        return id
    }

    fun cancel(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId }
        val job = jobs[taskId]
        if (task?.request?.direct != null) {
            if (job == null) {
                discardLater(taskId) { setState(taskId, DownloadState.Canceled) }
                return
            }
            discardOnCancel += taskId
        }
        job?.cancel()
    }

    /** Pauses a running direct-link download; it then shows as [DownloadState.Paused]. No-op for anything else. */
    fun pause(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (task.request.direct != null && task.state is DownloadState.Running) engine.get().pause(taskId)
    }

    /** Discards the engine state and the direct folder in the background, then runs [after]. */
    private fun discardLater(taskId: String, after: () -> Unit = {}) {
        scope.launch(io) {
            runCatching { engine.get().discard(taskId) }
            storage.deleteDirectDir(taskId)
            after()
        }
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
        val task = _tasks.value.firstOrNull { it.id == taskId }
        val job = jobs.remove(taskId)
        if (task?.request?.direct != null) {
            if (job != null) discardOnCancel += taskId else discardLater(taskId)
        }
        job?.cancel()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
    }

    fun clearFinished() {
        val dropped = _tasks.value.filter { it.state.isFinished }
        dropped.filter { it.request.direct != null }.forEach { discardLater(it.id) }
        _tasks.update { it - dropped.toSet() }
    }

    /**
     * Puts direct-link downloads that were stopped by an app restart back in the list as Paused.
     * Call once at app start, after cleanupAll().
     */
    suspend fun restorePaused(settings: DownloadSettings) {
        val folders = storage.directDirIds()
        if (folders.isEmpty()) return
        val saved = runCatching { engine.get().listResumable() }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        }
        val restored = saved
            .filter { entry -> entry.taskId in folders && _tasks.value.none { it.id == entry.taskId } }
            .map { entry ->
                val name = File(entry.destPath).name
                val request = DownloadRequest(entry.url, settings, direct = DirectInfo(name, entry.total.toLong()), titleHint = name)
                newTask(entry.taskId, request, null)
                    .copy(state = DownloadState.Paused(entry.downloaded.toLong(), entry.total.toLong()))
            }
        if (restored.isNotEmpty()) _tasks.update { it + restored }

        saved.filter { it.taskId !in folders }.forEach { entry ->
            runCatching { engine.get().discard(entry.taskId) }
        }
        val savedIds = saved.map { it.taskId }.toSet()
        // Skip ids already in the list: a download started since launch may have no saved progress yet.
        folders.filter { id -> id !in savedIds && _tasks.value.none { it.id == id } }.forEach { storage.deleteDirectDir(it) }
    }

    /** Marks running tasks as failed, used when Android stops the foreground service. */
    fun interruptAll(message: String) {
        _tasks.value.filter { it.state.isActive }.forEach { task ->
            jobs[task.id]?.cancel()
            setState(task.id, DownloadState.Failed(FailureKind.Generic, message, message))
        }
    }

    private fun launch(taskId: String) {
        // Started only once it is registered, so a job that ends at once cannot leave a stale entry behind.
        val job = scope.launch(io, CoroutineStart.LAZY) {
            val self = currentCoroutineContext()[Job]
            try {
                slots.withPermit { runTask(taskId) }
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    storage.cleanup(taskId)
                    if (discardOnCancel.remove(taskId)) {
                        runCatching { engine.get().discard(taskId) }
                        storage.deleteDirectDir(taskId)
                    }
                    // A task removed or interrupted meanwhile keeps its own state.
                    if (_tasks.value.firstOrNull { it.id == taskId }?.state?.isActive == true) {
                        setState(taskId, DownloadState.Canceled)
                    }
                }
                throw e
            } catch (e: Exception) {
                // For example a full disk while writing a helper file: fail this task instead of crashing the app.
                fail(taskId, FailureKind.Generic, e)
            } finally {
                // Only remove our own entry: a retry may already have registered a newer job.
                jobs.remove(taskId, self)
            }
        }
        jobs[taskId] = job
        job.start()
    }

    private suspend fun runTask(taskId: String) {
        val request = _tasks.value.firstOrNull { it.id == taskId }?.request ?: return
        request.options.commandTemplate?.let { return runCustomCommand(taskId, request, it) }
        val settings = request.settings
        if (request.direct == null && request.info == null && request.options.playlistItem == 0) {
            setState(taskId, DownloadState.FetchingInfo)
            probe.probe(request.url, settings)?.let { markDirect(taskId, it) }
        }
        val direct = _tasks.value.firstOrNull { it.id == taskId }?.request?.direct
        if (direct != null) return runDirect(taskId, request, direct)

        val taskStart = PerfLog.now()
        val env = storage.environment(taskId, device.av1HardwareDecoding)

        // The saved lookup may be gone by now (cache eviction, "clear temporary files"): then extract from the URL.
        var infoJsonPath = request.infoJsonPath?.takeIf { storage.readInfoJson(it) != null }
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
        val onProgress = progressReporter(taskId)
        val downloadStart = PerfLog.now()
        val parallel = parallelPlan(taskId, plan, info, request, env)
        var result = try {
            client.download(parallel ?: plan, taskId, onProgress)
        } finally {
            parallel?.infoJsonPath?.let { storage.deleteInfoJson(it) }
        }
        if (parallel != null && isTransferFailure(result.exceptionOrNull())) {
            result = client.download(plan, taskId, onProgress)
        }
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

        finish(taskId, storage.stagingDir(taskId), plan.isAudio, settings) { historyRows(info, request, it) }
        PerfLog.since("task: total", taskStart)
    }

    /**
     * Exports the files of a finished download, lists them in the history, runs [cleanup] and marks the task as
     * completed. It is not cancellable: stopping half way would leave a saved file that the app does not list.
     */
    private suspend fun finish(
        taskId: String,
        dir: File,
        isAudio: Boolean,
        settings: DownloadSettings,
        cleanup: () -> Unit = { storage.cleanup(taskId) },
        rows: (List<ExportedFile>) -> List<DownloadedVideoEntity> = { emptyList() },
    ) = withContext(NonCancellable) {
        val start = PerfLog.now()
        val files = exporter.export(dir, isAudio, settings).getOrElse { return@withContext fail(taskId, FailureKind.Storage, it) }
        PerfLog.since("task: export to storage", start)
        if (!settings.privateMode) history.insertAll(rows(files))
        cleanup()
        setState(taskId, DownloadState.Completed(files))
    }

    /**
     * [plan] changed to fetch large YouTube streams over several connections, or null when that does not apply.
     * The formats are named explicitly, because the split streams would sort differently.
     */
    private fun parallelPlan(
        taskId: String,
        plan: DownloadPlan,
        info: VideoInfo,
        request: DownloadRequest,
        env: DownloadEnvironment,
    ): DownloadPlan? {
        val settings = request.settings
        val jsonPath = plan.infoJsonPath ?: return null
        if (plan.isAudio || settings.concurrentFragments <= 1) return null
        // aria2c opens its own connections, yt-dlp limits the speed per connection, and clips are cut by ffmpeg.
        if (settings.useAria2c || settings.rateLimit || request.options.videoClips.isNotEmpty()) return null
        val formatId = request.options.formatId.ifEmpty { FormatSelection.suggested(info, audioOnly = false).formatIdString }
        if (formatId.isEmpty()) return null
        return runCatching {
            val json = storage.readInfoJson(jsonPath)?.let { RangeFragments.rewrite(it, formatId.split('+').toSet()) } ?: return null
            val parallel = YtDlpCommandBuilder
                .downloadPlan(info, settings, request.options.copy(formatId = formatId), env, null, storage.saveInfoJson("$taskId#ranges", json))
                .getOrThrow()
            // A skipped piece would leave a hole in the file.
            parallel.copy(args = parallel.args + "--abort-on-unavailable-fragments")
        }.getOrNull()
    }

    /** Runs a user-supplied command template and exports its staging folder. No history row is added. */
    private suspend fun runCustomCommand(taskId: String, request: DownloadRequest, template: String) {
        val env = storage.environment(taskId, device.av1HardwareDecoding)
        val args = YtDlpCommandBuilder.customCommandPlan(request.url, template, env)
            .getOrElse { return fail(taskId, FailureKind.Generic, it) }
        setState(taskId, DownloadState.Running(0f, ""))
        client.runCommand(listOf(request.url), args, taskId, progressReporter(taskId))
            .getOrElse { return fail(taskId, FailureKind.Generic, it) }

        val settings = request.settings.copy(
            sdCardEnabled = false,
            videoFolderUri = request.settings.customCommandFolderUri.ifEmpty { request.settings.videoFolderUri },
            privateDirectory = false,
            privateMode = false,
        )
        finish(taskId, storage.stagingDir(taskId), isAudio = false, settings)
    }

    /** yt-dlp prints many lines per second; the UI only needs a few updates per second. */
    private fun progressReporter(taskId: String): (Float, String) -> Unit {
        var lastEmit = 0L
        val smoother = ProgressSmoother()
        return { percent, rawLine ->
            val now = PerfLog.now()
            val line = smoother.smooth(rawLine, now)
            if (now - lastEmit >= PROGRESS_INTERVAL_MILLIS) {
                lastEmit = now
                setProgress(taskId, DownloadState.Running(percent, line))
            }
        }
    }

    private fun markDirect(taskId: String, direct: DirectInfo) = updateTask(taskId) {
        it.copy(
            request = it.request.copy(direct = direct),
            title = it.request.titleHint ?: direct.fileName,
            sizeBytes = direct.totalBytes?.toDouble() ?: it.sizeBytes,
        )
    }

    /** Downloads a plain file through the Rust engine, then exports its folder like a normal download. */
    private suspend fun runDirect(taskId: String, request: DownloadRequest, direct: DirectInfo) {
        val settings = request.settings
        val dir = storage.directDir(taskId)
        val total = direct.totalBytes
        suspend fun exportFile() =
            finish(taskId, dir, isAudio = false, settings, cleanup = { storage.deleteDirectDir(taskId) }) { directHistoryRows(request, it) }

        // Retry after a failed export: the file is already complete.
        if (total != null && total > 0 && File(dir, direct.fileName).length() == total) return exportFile()
        // The exporter copies the file before deleting it, so a fresh download needs twice its size.
        if (dir.list().isNullOrEmpty() && total != null && storage.usableBytes(dir) < 2 * total) {
            return fail(taskId, FailureKind.Storage, IOException("Not enough free space: need ${formatBytes((2 * total).toDouble())}"))
        }

        setState(taskId, DownloadState.Running(0f, ""))
        var lastDownloaded = 0L
        var lastTotal: Long? = total
        val observer = object : DownloadObserver {
            override fun onProgress(taskId: String, downloaded: ULong, total: ULong?, speedBps: ULong) {
                lastDownloaded = downloaded.toLong()
                lastTotal = total?.toLong() ?: lastTotal
                setProgress(taskId, DownloadState.Running(percentOf(lastDownloaded, total?.toLong()), directLine(lastDownloaded, total?.toLong(), speedBps.toLong())))
            }
        }

        val connections = settings.concurrentFragments.coerceIn(1, 16).toUByte()
        val outcome = run {
            var retried = false
            while (true) {
                try {
                    return@run engine.get().download(taskId, request.url, dir.path, direct.fileName, connections, observer)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: EngineException.ResourceChanged) {
                    if (retried) return fail(taskId, FailureKind.Generic, directError(e))
                    retried = true
                    // The file changed on the server: forget the old parts and start from zero. Rust re-creates the folder.
                    runCatching { engine.get().discard(taskId) }
                    storage.deleteDirectDir(taskId)
                } catch (e: EngineException.AlreadyRunning) {
                    if (retried) return fail(taskId, FailureKind.Generic, directError(e))
                    retried = true
                    delay(ALREADY_RUNNING_WAIT_MILLIS) // the previous run of this task is still stopping
                } catch (e: Throwable) {
                    // Not only EngineException: a Rust panic arrives as a UniFFI internal exception and must not crash the app.
                    return fail(taskId, FailureKind.Generic, directError(e))
                }
            }
        }

        if (outcome is DownloadOutcome.Paused) {
            setState(taskId, DownloadState.Paused(lastDownloaded, lastTotal))
            return
        }
        exportFile()
    }

    private fun directHistoryRows(request: DownloadRequest, files: List<ExportedFile>): List<DownloadedVideoEntity> {
        val author = runCatching { URI(request.url).host }.getOrNull().orEmpty()
        return files.map { DownloadedVideoEntity(title = it.displayName, author = author, url = request.url, thumbnailUrl = "", filePath = it.location, extractor = "Direct") }
    }

    private fun directError(e: Throwable) = IOException("${e::class.simpleName}: ${e.message}", e)

    private fun historyRows(info: VideoInfo, request: DownloadRequest, files: List<ExportedFile>): List<DownloadedVideoEntity> {
        val title = request.options.newTitle.ifEmpty { info.title }
        return files.filter { it.isMedia }.map { file ->
            DownloadedVideoEntity(
                title = if (request.options.splitByChapter) file.displayName.substringBeforeLast('.') else title,
                author = info.author,
                url = info.sourceUrl ?: request.url,
                thumbnailUrl = info.thumbnailUrl.orEmpty(),
                filePath = file.location,
                extractor = info.extractorKey.ifEmpty { "Unknown" },
            )
        }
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
        thumbnailUrl = info?.thumbnailUrl,
        durationSeconds = info?.duration?.roundToInt(),
        sizeBytes = info?.approxSizeBytes ?: request.direct?.totalBytes?.toDouble(),
        state = DownloadState.Queued,
        createdAtMillis = System.currentTimeMillis(),
    )

    private fun updateDetails(taskId: String, info: VideoInfo) = updateTask(taskId) {
        it.copy(
            title = info.title.ifEmpty { it.title },
            author = info.author,
            thumbnailUrl = info.thumbnailUrl,
            durationSeconds = info.duration?.roundToInt(),
            sizeBytes = FormatSelection.suggested(info, it.request.settings.extractAudio).approxSizeBytes ?: info.approxSizeBytes,
        )
    }

    private fun setState(taskId: String, state: DownloadState) = updateTask(taskId) { it.copy(state = state) }

    /** Progress can still arrive from another thread after the task was paused or stopped; it must not revive it. */
    private fun setProgress(taskId: String, progress: DownloadState.Running) =
        updateTask(taskId) { if (it.state.isActive) it.copy(state = progress) else it }

    private fun updateTask(taskId: String, change: (DownloadTask) -> DownloadTask) = _tasks.update { list ->
        list.map { if (it.id == taskId) change(it) else it }
    }

    companion object {
        const val MAX_PARALLEL_DOWNLOADS = 2
        const val ALREADY_RUNNING_WAIT_MILLIS = 1_000L
        private const val PROGRESS_INTERVAL_MILLIS = 250L
        private val EXPIRED_LINK_MARKERS = listOf("http error 403", "http error 410", "forbidden", "expired")

        private fun percentOf(downloaded: Long, total: Long?): Float =
            if (total != null && total > 0) downloaded * 100f / total else 0f

        /** "50 B / 100 B • 10 B/s": the size pair when [total] is known, the speed while it moves. */
        private fun directLine(downloaded: Long, total: Long?, speed: Long): String = listOfNotNull(
            formatBytes(downloaded.toDouble(), Locale.ROOT) + if (total != null && total > 0) " / " + formatBytes(total.toDouble(), Locale.ROOT) else "",
            if (speed > 0) formatBytes(speed.toDouble(), Locale.ROOT) + "/s" else null,
        ).joinToString(" • ")

        /** Stream links in saved info expire after some hours and then answer 403 or 410. */
        internal fun looksLikeExpiredLink(error: Throwable?): Boolean {
            val text = error?.message.orEmpty().lowercase()
            return EXPIRED_LINK_MARKERS.any { it in text }
        }

        /** A failed piece can end in different messages (even a Python traceback), but never a postprocessing one. */
        private fun isTransferFailure(error: Throwable?): Boolean {
            val text = error?.message ?: return false
            return !text.contains("postprocessing", ignoreCase = true) && SPONSORBLOCK_UNREACHABLE !in text
        }

        private const val SPONSORBLOCK_UNREACHABLE = "Unable to communicate with SponsorBlock API"
    }
}

/** The most useful single line of a yt-dlp error: its last "ERROR:" line, else the last line. */
fun summarizeError(report: String): String {
    val lines = report.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return lines.lastOrNull { it.startsWith("ERROR", ignoreCase = true) } ?: lines.lastOrNull().orEmpty()
}





