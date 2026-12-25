package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.AlreadyDownloadedException
import com.whale.app.core.ytdlp.DownloadEnvironment
import com.whale.app.core.ytdlp.DownloadPlan
import com.whale.app.core.ytdlp.MediaStream
import com.whale.app.core.ytdlp.MediaStreams
import com.whale.app.core.ytdlp.RangeFragments
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpCommandBuilder
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.core.ytdlp.model.YtDlpJson
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.di.ApplicationScope
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.FormatSelection
import com.whale.app.ui.util.formatBytes
import com.whale.rust.DownloadEngineInterface
import com.whale.rust.DownloadObserver
import com.whale.rust.DownloadOutcome
import com.whale.rust.EngineException
import com.whale.rust.RequestSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.net.URI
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
    private val streams: StreamDownloader,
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

    /** Engine downloads to forget once their job has stopped, by task id. */
    private val discardOnCancel = ConcurrentHashMap<String, List<String>>()
    private val slots = Semaphore(MAX_PARALLEL_DOWNLOADS)

    /** Adds a task and starts it as soon as a slot is free. Returns the new task id. */
    fun enqueue(request: DownloadRequest): String {
        val id = UUID.randomUUID().toString()
        _tasks.update { it + newTask(id, request, request.info) }
        launch(id)
        return id
    }

    fun cancel(taskId: String) {
        val engineIds = engineIds(taskId)
        val job = jobs[taskId]
        if (engineIds.isNotEmpty()) {
            if (job == null) {
                discardLater(taskId, engineIds) { setState(taskId, DownloadState.Canceled) }
                return
            }
            discardOnCancel[taskId] = engineIds
        }
        job?.cancel()
    }

    /** Pauses a running engine download; it then shows as [DownloadState.Paused]. No-op for anything else. */
    fun pause(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (!task.canPause) return
        if (task.request.direct != null) engine.get().pause(taskId) else streams.pause(taskId, task.engineIds)
    }

    private fun engineIds(taskId: String): List<String> = _tasks.value.firstOrNull { it.id == taskId }?.engineIds.orEmpty()

    /** Forgets what the engine downloaded for a task: its state and its folder. */
    private suspend fun discard(taskId: String, engineIds: List<String>) {
        engineIds.forEach { runCatching { engine.get().discard(it) } }
        storage.deleteDirectDir(taskId)
    }

    private fun discardLater(taskId: String, engineIds: List<String>, after: () -> Unit = {}) {
        scope.launch(io) {
            discard(taskId, engineIds)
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
        val engineIds = engineIds(taskId)
        val job = jobs.remove(taskId)
        if (engineIds.isNotEmpty()) {
            if (job != null) discardOnCancel[taskId] = engineIds else discardLater(taskId, engineIds)
        }
        job?.cancel()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
    }

    fun clearFinished() {
        val dropped = _tasks.value.filter { it.state.isFinished }
        dropped.filter { it.engineIds.isNotEmpty() }.forEach { discardLater(it.id, it.engineIds) }
        _tasks.update { it - dropped.toSet() }
    }

    /**
     * Puts engine downloads that were stopped by an app restart back in the list as Paused.
     * Call once at app start, after cleanupAll().
     */
    suspend fun restorePaused(settings: DownloadSettings) {
        val folders = storage.directDirIds()
        if (folders.isEmpty()) return
        val saved = runCatching { engine.get().listResumable() }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        }
        fun isUnknown(id: String) = _tasks.value.none { it.id == id }
        val streamTasks = folders.filter(::isUnknown).mapNotNull(::restoreStreams)
        val restored = saved
            .filter { entry -> entry.taskId in folders && isUnknown(entry.taskId) }
            .map { entry ->
                val name = File(entry.destPath).name
                val request = DownloadRequest(entry.url, settings, direct = DirectInfo(name, entry.total.toLong()), titleHint = name)
                newTask(entry.taskId, request, null)
                    .copy(state = DownloadState.Paused(entry.downloaded.toLong(), entry.total.toLong()))
            } + streamTasks
        if (restored.isNotEmpty()) _tasks.update { it + restored }

        saved.filter { StreamDownloader.taskIdOf(it.taskId) !in folders }.forEach { entry ->
            runCatching { engine.get().discard(entry.taskId) }
        }
        val savedIds = saved.map { it.taskId }.toSet()
        // Skip ids already in the list: a download started since launch may have no saved progress yet.
        folders.filter { id -> id !in savedIds && isUnknown(id) }.forEach { storage.deleteDirectDir(it) }
    }

    /** The task behind the folder of a stream download, or null when nothing of it can be used. */
    private fun restoreStreams(taskId: String): DownloadTask? {
        val (request, infoJson) = storage.readResume(taskId) ?: return null
        return runCatching {
            val stored = YtDlpJson.decodeFromString<SavedStreams>(request)
            val downloaded = streams.savedBytes(taskId)
            if (downloaded == 0L) return null
            val info = YtDlpJson.decodeFromString<VideoInfo>(infoJson)
            val path = storage.saveInfoJson("$taskId#resume", infoJson)
            newTask(taskId, DownloadRequest(stored.url, stored.settings, stored.options, info, path, streamFormats = stored.formats), info)
                .copy(state = DownloadState.Paused(downloaded, stored.totalBytes), sizeBytes = stored.totalBytes?.toDouble())
        }.getOrNull()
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
                    discardOnCancel.remove(taskId)?.let { discard(taskId, it) }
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
        if (infoJsonPath == null && request.info != null && request.streamFormats != null) {
            // Downloaded in part already: only a new lookup lets the engine carry on.
            setState(taskId, DownloadState.FetchingInfo)
            infoJsonPath = fetcher.fetchVideo(request.url, settings, request.options.playlistItem).getOrNull()?.jsonPath
        }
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
        val downloadStart = PerfLog.now()
        val handover = when (val fetched = fetchStreams(taskId, plan, info, request, env)) {
            Streams.Stopped -> return
            Streams.NotPossible -> null
            is Streams.Ready -> fetched.handover
        }
        val onProgress = progressReporter(taskId, if (handover != null) DownloadPhase.Processing else null)
        var result: Result<String>
        if (handover != null) {
            plan = handover.plan
            result = client.download(plan, taskId, onProgress)
        } else {
            setState(taskId, DownloadState.Running(0f, "", DownloadPhase.Connecting))
            val preferred = parallelPlan(taskId, plan, info, request, env) ?: directFilePlan(plan, info, request)
            result = try {
                client.download(preferred ?: plan, taskId, onProgress)
            } finally {
                preferred?.infoJsonPath?.takeIf { it != plan.infoJsonPath }?.let { storage.deleteInfoJson(it) }
            }
            if (preferred != null && isTransferFailure(result.exceptionOrNull())) {
                result = client.download(plan, taskId, onProgress)
            }
        }
        PerfLog.since("task: download + postprocessing", downloadStart)
        if (settings.sponsorBlock && isSponsorBlockUnreachable(result.exceptionOrNull())) {
            // yt-dlp asks SponsorBlock before it downloads anything, so nothing is there yet. The video matters more than its cuts.
            plan = plan.copy(args = plan.args + "--no-sponsorblock")
            result = client.download(plan, taskId, onProgress)
        }
        if (plan.infoJsonPath != null && result.isFailure && looksLikeExpiredLink(result.exceptionOrNull())) {
            // The saved info is old and the links in it stopped working: extract again from the URL.
            result = client.download(plan.copy(infoJsonPath = null), taskId, onProgress)
        }
        result.onFailure { error ->
            if (handover != null) keepStreamsForRetry(taskId, handover)
            return fail(taskId, FailureKind.Generic, error)
        }

        val cleanup = {
            storage.cleanup(taskId)
            if (handover != null) storage.deleteDirectDir(taskId)
        }
        finish(taskId, storage.stagingDir(taskId), plan.isAudio, settings, cleanup) { historyRows(info, request, it) }
        PerfLog.since("task: total", taskStart)
    }

    /** A retry only merges again. When that failed before, the streams themselves may be bad: then it starts over. */
    private suspend fun keepStreamsForRetry(taskId: String, handover: StreamHandover) {
        handover.undo()
        val failedBefore = _tasks.value.firstOrNull { it.id == taskId }?.request?.failedMerges ?: return
        if (failedBefore > 0) discard(taskId, engineIds(taskId))
        updateTask(taskId) {
            it.copy(request = if (failedBefore > 0) it.request.copy(streamFormats = null, failedMerges = 0) else it.request.copy(failedMerges = 1))
        }
    }

    /** What came of letting the engine fetch the streams of a video. */
    private sealed interface Streams {
        /** Everything is here; yt-dlp only has to finish it. */
        class Ready(val handover: StreamHandover) : Streams

        /** yt-dlp has to download this one itself. */
        data object NotPossible : Streams

        /** Paused or failed; the task already shows it. */
        data object Stopped : Streams
    }

    /**
     * Fetches the chosen streams with the Rust engine: over several connections, resumable, and with far less work
     * for the phone than in Python. Links that stopped working half way are looked up again and the download carries
     * on. Whatever the engine cannot do is left to yt-dlp.
     */
    private suspend fun fetchStreams(taskId: String, plan: DownloadPlan, info: VideoInfo, request: DownloadRequest, env: DownloadEnvironment): Streams {
        val settings = request.settings
        // The engine has no proxy, no speed limit and no choice of IP version; clips are cut by ffmpeg while it downloads.
        val isPlain = !(settings.useProxy || settings.rateLimit || settings.forceIpv4 || settings.useAria2c) && request.options.videoClips.isEmpty()
        val path = plan.infoJsonPath?.takeIf { isPlain } ?: return Streams.NotPossible
        val formats = request.streamFormats ?: formatsOf(info, request, plan.isAudio)
        val media = streamsIn(path, formats) ?: return Streams.NotPossible

        val dir = storage.directDir(taskId)
        val size = if (media.all { it.sizeBytes != null }) media.sumOf { it.sizeBytes ?: 0 } else null
        // Merging, and later the copy to the final folder, need the space a second time.
        if (size != null && dir.list().isNullOrEmpty() && storage.usableBytes(dir) < 2 * size) {
            fail(taskId, FailureKind.Storage, notEnoughSpace(2 * size))
            return Streams.Stopped
        }
        updateTask(taskId) { it.copy(request = it.request.copy(streamFormats = formats), state = DownloadState.Running(0f, "", DownloadPhase.Connecting)) }
        val saved = YtDlpJson.encodeToString(SavedStreams(request.url, request.settings, request.options, formats, size))

        streams.resume(taskId)
        // The last `-f` counts; yt-dlp has to name and merge exactly the formats the engine fetches.
        val pinned = plan.copy(args = plan.args + listOf("-f", formats))
        return coroutineScope {
            // Asked while the streams download, so that nobody waits for it. A small file is copied sooner than yt-dlp starts.
            val outputPath = async {
                if (size == null || size < LARGE_BYTES) delay(NAME_QUERY_DELAY_MILLIS)
                client.outputPath(pinned).getOrNull()
            }
            try {
                fetchUntilDone(taskId, request, formats, saved, path, media) { jsonPath, streams, files ->
                    val name = if (outputPath.isCompleted || files.sumOf { it.length() } >= LARGE_BYTES) outputPath.await() else null
                    StreamHandover.of(taskId, pinned.copy(infoJsonPath = jsonPath), File(env.tempDir), name, streams, files, storage)
                }
            } finally {
                outputPath.cancel()
            }
        }
    }

    /** Runs the engine until the streams are complete, looking the link up again when the site stops accepting it. */
    private suspend fun fetchUntilDone(
        taskId: String,
        request: DownloadRequest,
        formats: String,
        saved: String,
        firstPath: String,
        firstMedia: List<MediaStream>,
        handOver: suspend (jsonPath: String, media: List<MediaStream>, files: List<File>) -> StreamHandover,
    ): Streams {
        var path = firstPath
        var media = firstMedia
        var lookups = 0
        var bytesAtLastLookup = streams.savedBytes(taskId)
        // Carrying on from earlier: the links may simply be old.
        var mayBeOld = bytesAtLastLookup > 0
        while (true) {
            storage.saveResume(taskId, saved, storage.readInfoJson(path).orEmpty())
            val outcome = streams.download(taskId, media, connectionsOf(request.settings)) { setProgress(taskId, it) }
            val error = when (outcome) {
                is StreamDownloader.Outcome.Completed -> {
                    setState(taskId, DownloadState.Running(100f, "", DownloadPhase.Processing))
                    return Streams.Ready(handOver(path, media, outcome.files))
                }
                is StreamDownloader.Outcome.Paused -> {
                    setState(taskId, DownloadState.Paused(outcome.downloaded, outcome.total))
                    return Streams.Stopped
                }
                is StreamDownloader.Outcome.Failed -> outcome.error
            }
            if (error is EngineException.Network || error is EngineException.Io) {
                // The parts stay, so Retry carries on.
                fail(taskId, if (error is EngineException.Io) FailureKind.Storage else FailureKind.Network, engineError(error))
                return Streams.Stopped
            }
            val bytes = streams.savedBytes(taskId)
            // A lookup takes seconds. Some sites serve only the start of a file, which a new link does not change.
            val isWorthIt = mayBeOld || bytes - bytesAtLastLookup >= (outcome.total ?: LARGE_BYTES) / MIN_PROGRESS_PER_LOOKUP
            val canRefresh = isRefusedLink(error) && isWorthIt && lookups++ < MAX_LOOKUPS
            val fresh = if (canRefresh) fetcher.refresh(request.url, request.settings, request.options.playlistItem).getOrNull() else null
            val next = fresh?.let { streamsIn(it.jsonPath, formats) }
            if (next == null) {
                // Refused from the start, or a server the engine cannot work with: yt-dlp knows more ways.
                discard(taskId, engineIds(taskId))
                updateTask(taskId) { it.copy(request = it.request.copy(streamFormats = null)) }
                return Streams.NotPossible
            }
            bytesAtLastLookup = bytes
            mayBeOld = false
            path = fresh.jsonPath
            media = next
        }
    }

    private fun connectionsOf(settings: DownloadSettings): Int = settings.concurrentFragments.coerceIn(1, 16)

    /** The formats to download, as yt-dlp names them ("137+140"): the chosen ones, else those yt-dlp would pick. */
    private fun formatsOf(info: VideoInfo, request: DownloadRequest, isAudio: Boolean): String =
        request.options.formatId.ifEmpty { FormatSelection.suggested(info, audioOnly = isAudio).formatIdString }

    private fun streamsIn(jsonPath: String, formats: String): List<MediaStream>? =
        storage.readInfoJson(jsonPath)?.let { MediaStreams.of(it, formats.split('+')) }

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
        needsFile: Boolean = true,
        rows: (List<ExportedFile>) -> List<DownloadedVideoEntity> = { emptyList() },
    ) = withContext(NonCancellable) {
        val start = PerfLog.now()
        val files = exporter.export(dir, isAudio, settings).getOrElse { return@withContext fail(taskId, FailureKind.Storage, it) }
        PerfLog.since("task: export to storage", start)
        if (needsFile && files.isEmpty()) {
            cleanup()
            return@withContext fail(taskId, FailureKind.Generic, IOException("The download ended without a file"))
        }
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
        val formatId = formatsOf(info, request, isAudio = false)
        if (formatId.isEmpty()) return null
        return runCatching {
            val json = storage.readInfoJson(jsonPath)?.let { RangeFragments.rewrite(it, formatId.split('+').toSet()) } ?: return null
            YtDlpCommandBuilder
                .downloadPlan(info, settings, request.options.copy(formatId = formatId), env, null, storage.saveInfoJson("$taskId#ranges", json))
                .getOrThrow()
        }.getOrNull()
    }

    /** [plan] for the single file the app suggests where yt-dlp would pick HLS, or null. When it fails, [plan] still gets the HLS. */
    private fun directFilePlan(plan: DownloadPlan, info: VideoInfo, request: DownloadRequest): DownloadPlan? {
        if (plan.isAudio || request.options.formatId.isNotEmpty()) return null
        return FormatSelection.directFile(info)?.formatId?.let { plan.copy(args = plan.args + listOf("-f", it)) }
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
        // A command does not have to save anything.
        finish(taskId, storage.stagingDir(taskId), isAudio = false, settings, needsFile = false)
    }

    /**
     * yt-dlp prints many lines per second; the UI only needs a few updates per second. Without a fixed [phase] it
     * follows from the line: everything but a download line is about a finished download.
     */
    private fun progressReporter(taskId: String, phase: DownloadPhase? = null): (Float, String) -> Unit {
        var lastEmit = 0L
        val smoother = ProgressSmoother()
        return { percent, rawLine ->
            val now = PerfLog.now()
            val line = smoother.smooth(rawLine, now)
            if (now - lastEmit >= PROGRESS_INTERVAL_MILLIS) {
                lastEmit = now
                val current = phase ?: if (POSTPROCESSING_LINE.containsMatchIn(line)) DownloadPhase.Processing else DownloadPhase.Downloading
                setProgress(taskId, if (current == DownloadPhase.Processing) DownloadState.Running(100f, "", current) else DownloadState.Running(percent, line))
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
            return fail(taskId, FailureKind.Storage, notEnoughSpace(2 * total))
        }

        setState(taskId, DownloadState.Running(0f, "", DownloadPhase.Connecting))
        val progress = TransferProgress(listOf(total))
        val observer = object : DownloadObserver {
            override fun onProgress(taskId: String, downloaded: ULong, total: ULong?, speedBps: ULong) {
                progress.update(0, downloaded.toLong(), total?.toLong(), speedBps.toLong(), PerfLog.now())?.let { setProgress(taskId, it) }
            }
        }

        val connections = connectionsOf(settings).toUByte()
        val outcome = run {
            var retried = false
            while (true) {
                try {
                    return@run engine.get().download(taskId, request.url, RequestSpec(emptyMap(), null), dir.path, direct.fileName, connections, observer)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: EngineException.ResourceChanged) {
                    if (retried) return fail(taskId, FailureKind.Generic, engineError(e))
                    retried = true
                    // The file changed on the server: forget the old parts and start from zero. Rust re-creates the folder.
                    runCatching { engine.get().discard(taskId) }
                    storage.deleteDirectDir(taskId)
                } catch (e: EngineException.AlreadyRunning) {
                    if (retried) return fail(taskId, FailureKind.Generic, engineError(e))
                    retried = true
                    delay(ALREADY_RUNNING_WAIT_MILLIS) // the previous run of this task is still stopping
                } catch (e: Throwable) {
                    // Not only EngineException: a Rust panic arrives as a UniFFI internal exception and must not crash the app.
                    return fail(taskId, FailureKind.Generic, engineError(e))
                }
            }
        }

        if (outcome is DownloadOutcome.Paused) {
            setState(taskId, DownloadState.Paused(progress.downloaded, progress.total))
            return
        }
        exportFile()
    }

    private fun directHistoryRows(request: DownloadRequest, files: List<ExportedFile>): List<DownloadedVideoEntity> {
        val author = runCatching { URI(request.url).host }.getOrNull().orEmpty()
        return files.map { DownloadedVideoEntity(title = it.displayName, author = author, url = request.url, thumbnailUrl = "", filePath = it.location, extractor = "Direct") }
    }

    private fun notEnoughSpace(bytes: Long) = IOException("Not enough free space: need ${formatBytes(bytes.toDouble())}")

    private fun engineError(e: Throwable) = IOException("${e::class.simpleName}: ${e.message}", e)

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
        // The report often names a cause the user can act on.
        val cause = if (kind == FailureKind.Generic || kind == FailureKind.FetchInfo) failureKindOf(report, kind) else kind
        setState(taskId, DownloadState.Failed(cause, summarizeError(report), report))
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
        private const val LARGE_BYTES = 64L * 1024 * 1024
        private const val NAME_QUERY_DELAY_MILLIS = 1_500L
        private const val MAX_LOOKUPS = 3

        /** At least a tenth of the download between two lookups. */
        private const val MIN_PROGRESS_PER_LOOKUP = 10
        private val EXPIRED_LINK_MARKERS = listOf("http error 403", "http error 410", "forbidden", "expired")

        /** Lines of yt-dlp's steps after the download, such as `[Merger] Merging formats into …`. */
        private val POSTPROCESSING_LINE = Regex("""^\[(Merger|Metadata|EmbedThumbnail|EmbedSubtitle|ExtractAudio|Video\w+|ModifyChapters|SplitChapters|ThumbnailsConvertor|SubtitlesConvertor|MoveFiles|Fixup\w+)]""")

        /** The site no longer accepts this link, but may accept a new one. */
        private fun isRefusedLink(error: Throwable) = error is EngineException.Http && error.status.toInt() in REFUSED_STATUSES
        private val REFUSED_STATUSES = setOf(401, 403, 404, 410)

        /** Stream links in saved info expire after some hours and then answer 403 or 410. */
        internal fun looksLikeExpiredLink(error: Throwable?): Boolean {
            val text = error?.message.orEmpty().lowercase()
            return EXPIRED_LINK_MARKERS.any { it in text }
        }

        /** A failed piece can end in different messages (even a Python traceback), but never a postprocessing one. */
        private fun isTransferFailure(error: Throwable?): Boolean {
            val text = error?.message ?: return false
            return !text.contains("postprocessing", ignoreCase = true) && !isSponsorBlockUnreachable(error)
        }

        private fun isSponsorBlockUnreachable(error: Throwable?): Boolean = SPONSORBLOCK_UNREACHABLE in error?.message.orEmpty()

        private const val SPONSORBLOCK_UNREACHABLE = "Unable to communicate with SponsorBlock API"
    }
}

/** What a stream download needs to carry on after an app restart, next to its lookup. */
@Serializable
private data class SavedStreams(
    val url: String,
    val settings: DownloadSettings,
    val options: DownloadRequestOptions,
    val formats: String,
    val totalBytes: Long?,
)
