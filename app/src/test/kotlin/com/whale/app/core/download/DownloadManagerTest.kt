package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.ytdlp.DownloadEnvironment
import com.whale.app.core.ytdlp.DownloadPlan
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpUpdateResult
import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.MediaInfo
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.core.ytdlp.model.YtDlpJson
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.VideoResolutionPreference
import com.whale.app.domain.model.YtDlpChannel
import com.whale.rust.DownloadOutcome
import com.whale.rust.EngineException
import com.whale.rust.ResumableTask
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val video = VideoInfo(
        id = "v1", title = "Hello", uploader = "Alice", webpageUrl = "https://e.com/v",
        extractor = "youtube", extractorKey = "Youtube", thumbnail = "http://e.com/t.jpg", duration = 61.4,
    )

    // ---- fakes ---------------------------------------------------------------------------------

    private class FakeClient : YtDlpClient {
        var infoResult: Result<VideoInfo> = Result.failure(IllegalStateException("not set"))
        private fun videoJson(v: VideoInfo) = YtDlpJson.encodeToString(VideoInfo.serializer(), v)

        /** Raw answer of the video lookup instead of [infoResult]. */
        var videoJson: String? = null
        var downloadBlock: suspend (DownloadPlan, (Float, String) -> Unit) -> Result<String> = { _, _ -> Result.success("") }
        val downloads = mutableListOf<DownloadPlan>()

        override suspend fun initialize() = Result.success(Unit)
        var fetchCount = 0
        var mediaFetchCount = 0
        var beforeMediaResult: suspend () -> Unit = {}
        var beforeVideoResult: suspend () -> Unit = {}

        override suspend fun fetchMediaJson(url: String, settings: DownloadSettings, env: DownloadEnvironment): Result<String> {
            mediaFetchCount++
            beforeMediaResult()
            return infoResult.map { videoJson(it) }
        }

        override suspend fun fetchVideoJson(url: String, settings: DownloadSettings, env: DownloadEnvironment, playlistItem: Int): Result<String> {
            fetchCount++
            beforeVideoResult()
            return infoResult.map { videoJson ?: videoJson(it) }
        }

        var reselectCount = 0
        var reselected: VideoInfo? = null
        override suspend fun reselectJson(infoJsonPath: String, settings: DownloadSettings, env: DownloadEnvironment): Result<String> {
            reselectCount++
            return reselected?.let { Result.success(videoJson(it)) } ?: Result.failure(IllegalStateException("not set"))
        }

        override suspend fun download(plan: DownloadPlan, processId: String, onProgress: (Float, String) -> Unit): Result<String> {
            downloads += plan
            return downloadBlock(plan, onProgress)
        }

        var outputPath: Result<String> = Result.failure(IllegalStateException("not set"))
        var outputPathCount = 0
        override suspend fun outputPath(plan: DownloadPlan) = outputPath.also { outputPathCount++ }

        val commands = mutableListOf<List<String>>()
        var commandBlock: suspend (List<String>) -> Result<String> = { Result.success("") }

        override suspend fun runCommand(urls: List<String>, args: List<String>, processId: String, onProgress: (Float, String) -> Unit): Result<String> {
            commands += args
            return commandBlock(args)
        }

        override suspend fun update(channel: YtDlpChannel): Result<YtDlpUpdateResult> = Result.success(YtDlpUpdateResult.AlreadyUpToDate)
        override fun version(): String? = null
    }

    private class FakeStorage : DownloadStorage {
        var archive: String? = null
        val cleaned = mutableListOf<String>()
        val deletedDirect = mutableListOf<String>()
        var directIds = emptySet<String>()
        var usable = Long.MAX_VALUE
        var workRoot = ""
        override fun environment(taskId: String, av1HardwareDecoding: Boolean) = DownloadEnvironment(
            stagingDir = "$workRoot/stage/$taskId", tempDir = "$workRoot/tmp/$taskId", cacheDir = "/cache", cookiesFile = "/c", archiveFile = "/a",
            configFile = "/cfg", av1HardwareDecoding = av1HardwareDecoding,
        )
        override fun readArchive() = archive
        override fun writeArchive(content: String) { archive = content }
        override fun writeConfigFile(taskId: String, content: String) = Unit
        override fun stagingDir(taskId: String) = File("$workRoot/stage/$taskId")
        var directRoot = File("/direct")
        override fun directDir(taskId: String) = File(directRoot, taskId)
        override fun deleteDirectDir(taskId: String) { deletedDirect += taskId }
        override fun directDirIds() = directIds
        val resume = mutableMapOf<String, Pair<String, String>>()
        override fun saveResume(taskId: String, request: String, infoJson: String) { resume[taskId] = request to infoJson }
        override fun readResume(taskId: String) = resume[taskId]
        override fun usableBytes(dir: File) = usable
        override fun cleanup(taskId: String) { cleaned += taskId }
        override fun cleanupAll() { cleaned += "*" }
        override fun clearTempFiles(activeTaskIds: Set<String>) = 0
        val infoJson = mutableMapOf<String, String>()
        override fun saveInfoJson(key: String, json: String) = "/info/${key.hashCode()}.json".also { infoJson[it] = json }
        override fun readInfoJson(path: String) = infoJson[path]
        override fun deleteInfoJson(path: String) { infoJson.remove(path) }
    }

    private class FakeExporter : OutputExporter {
        var result: Result<List<ExportedFile>> =
            Result.success(listOf(ExportedFile("Hello.mp4", "content://media/1", "video/mp4", true)))
        val dirs = mutableListOf<File>()
        var beforeResult: suspend () -> Unit = {}
        override suspend fun export(stagingDir: File, isAudio: Boolean, settings: DownloadSettings): Result<List<ExportedFile>> {
            dirs += stagingDir
            beforeResult()
            return result
        }
    }

    private class FakeHistory : DownloadHistoryDao {
        val rows = mutableListOf<DownloadedVideoEntity>()
        override suspend fun insertAll(items: List<DownloadedVideoEntity>) { rows += items }
        override fun observeAll(): Flow<List<DownloadedVideoEntity>> = emptyFlow()
        override suspend fun getAll() = rows.toList()
        override suspend fun deleteByIds(ids: List<Long>) = Unit
    }

    private class Fixture(scope: TestScope) {
        val client = FakeClient()
        val storage = FakeStorage()
        val exporter = FakeExporter()
        val history = FakeHistory()
        private val device = object : DeviceCapabilities { override val av1HardwareDecoding = false }
        private val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val fetcher = MediaInfoFetcher(client, storage, device, scope, dispatcher)
        val engine = FakeEngine()
        var engineLoads = 0
        val probe = DirectProbe(dagger.Lazy { engine }, scope, dispatcher)
        val manager = DownloadManager(
            client, fetcher, storage, exporter, history, device, probe, dagger.Lazy { engineLoads++; engine },
            StreamDownloader(dagger.Lazy { engine }, storage), scope, dispatcher,
        )
        fun state(id: String) = manager.tasks.value.first { it.id == id }.state
    }

    private fun Fixture.directLink(name: String = "file.zip", total: ULong? = 100uL): Fixture = apply {
        engine.probeResult = Result.success(engine.direct(name, total))
    }

    private fun request(info: VideoInfo? = null, settings: DownloadSettings = DownloadSettings()) =
        DownloadRequest("https://e.com/v", settings, DownloadRequestOptions(), info)

    // ---- tests ---------------------------------------------------------------------------------

    @Test
    fun `successful download fetches info, exports files, records history and cleans up`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        val state = f.state(id)
        assertTrue(state is DownloadState.Completed)
        assertEquals("content://media/1", (state as DownloadState.Completed).files.single().location)
        val task = f.manager.tasks.value.single()
        assertEquals("Hello", task.title)
        assertEquals("Alice", task.author)
        assertEquals("https://e.com/t.jpg", task.thumbnailUrl)
        assertEquals(61, task.durationSeconds)
        assertEquals("Hello", f.history.rows.single().title)
        assertEquals("Youtube", f.history.rows.single().extractor)
        assertTrue(id in f.storage.cleaned)
    }

    @Test
    fun `pre-fetched info skips the fetch step`() = runTest {
        val f = Fixture(this) // infoResult stays a failure: it must not be called

        val id = f.manager.enqueue(request(info = video))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
    }

    @Test
    fun `fetch failure is reported as FetchInfo`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.failure(RuntimeException("WARNING: noise\nERROR: boom\nsecond line")) }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        val state = f.state(id) as DownloadState.Failed
        assertEquals(FailureKind.FetchInfo, state.kind)
        assertEquals("ERROR: boom", state.message)
        assertEquals("WARNING: noise\nERROR: boom\nsecond line", state.report)
        assertTrue(f.history.rows.isEmpty())
    }

    @Test
    fun `an empty custom command template fails before starting a process`() = runTest {
        val f = Fixture(this)

        val id = f.manager.enqueue(
            DownloadRequest(
                "https://e.com/v",
                DownloadSettings(),
                DownloadRequestOptions(commandTemplate = ""),
            ),
        )
        advanceUntilIdle()

        val state = f.state(id) as DownloadState.Failed
        assertEquals(FailureKind.Generic, state.kind)
        assertTrue(state.message.contains("template is empty"))
        assertTrue(f.client.commands.isEmpty())
        assertEquals(0, f.engine.probeCount)
        assertEquals(0, f.client.fetchCount)
        assertTrue(f.exporter.dirs.isEmpty())
        assertTrue(f.storage.cleaned.contains(id))
    }

    @Test
    fun `a custom command runs without probing or fetching info`() = runTest {
        val f = Fixture(this)

        val id = f.manager.enqueue(
            DownloadRequest(
                "https://e.com/v",
                DownloadSettings(),
                DownloadRequestOptions(commandTemplate = "-f bv*+ba/b"),
            ),
        )
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(1, f.client.commands.size)
        assertTrue("-P" in f.client.commands.single())
        assertEquals(0, f.engine.probeCount)
        assertEquals(0, f.client.fetchCount)
        assertTrue(f.client.downloads.isEmpty())
        assertTrue(f.history.rows.isEmpty())
    }

    @Test
    fun `download failure is reported and nothing is exported`() = runTest {
        val f = Fixture(this).apply { client.downloadBlock = { _, _ -> Result.failure(RuntimeException("network down")) } }

        val id = f.manager.enqueue(request(info = video))
        advanceUntilIdle()

        assertEquals(FailureKind.Generic, (f.state(id) as DownloadState.Failed).kind)
        assertTrue(f.history.rows.isEmpty())
    }

    @Test
    fun `an unreachable SponsorBlock does not discard the download`() = runTest {
        val f = Fixture(this).apply {
            client.downloadBlock = { plan, _ ->
                if ("--no-sponsorblock" in plan.args) Result.success("") else Result.failure(RuntimeException("Unable to communicate with SponsorBlock API"))
            }
        }

        val id = f.manager.enqueue(request(info = video, settings = DownloadSettings(sponsorBlock = true)))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals("downloaded again without it", 2, f.client.downloads.size)
    }

    @Test
    fun `without a network an unreachable SponsorBlock is not a finished download`() = runTest {
        val f = Fixture(this).apply {
            client.downloadBlock = { plan, _ ->
                Result.failure(RuntimeException(if ("--no-sponsorblock" in plan.args) "Unable to download video data" else "Unable to communicate with SponsorBlock API"))
            }
        }

        val id = f.manager.enqueue(request(info = video, settings = DownloadSettings(sponsorBlock = true)))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Failed)
        assertTrue(f.exporter.dirs.isEmpty())
    }

    @Test
    fun `a download that ends without a file has failed`() = runTest {
        val f = Fixture(this).apply { exporter.result = Result.success(emptyList()) }

        val id = f.manager.enqueue(request(info = video))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Failed)
    }

    @Test
    fun `the same SponsorBlock error is fatal when SponsorBlock is off`() = runTest {
        val f = Fixture(this).apply {
            client.downloadBlock = { _, _ -> Result.failure(RuntimeException("Unable to communicate with SponsorBlock API")) }
        }

        val id = f.manager.enqueue(request(info = video, settings = DownloadSettings(sponsorBlock = false)))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Failed)
    }

    @Test
    fun `a video already in the archive is rejected without downloading`() = runTest {
        val f = Fixture(this).apply { storage.archive = "youtube v1\n" }

        val id = f.manager.enqueue(request(info = video, settings = DownloadSettings(useDownloadArchive = true)))
        advanceUntilIdle()

        assertEquals(FailureKind.AlreadyDownloaded, (f.state(id) as DownloadState.Failed).kind)
        assertTrue(f.client.downloads.isEmpty())
    }

    @Test
    fun `storage failure is reported as Storage`() = runTest {
        val f = Fixture(this).apply { exporter.result = Result.failure(java.io.IOException("disk full")) }

        val id = f.manager.enqueue(request(info = video))
        advanceUntilIdle()

        assertEquals(FailureKind.Storage, (f.state(id) as DownloadState.Failed).kind)
    }

    @Test
    fun `private mode keeps the download out of the history`() = runTest {
        val f = Fixture(this)

        val id = f.manager.enqueue(request(info = video, settings = DownloadSettings(privateMode = true)))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertTrue(f.history.rows.isEmpty())
    }

    @Test
    fun `progress updates are visible while running`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val f = Fixture(this).apply {
            client.downloadBlock = { _, progress -> progress(42f, "42%"); gate.await(); Result.success("") }
        }

        val id = f.manager.enqueue(request(info = video))
        runCurrent()

        assertEquals(DownloadState.Running(42f, "42%"), f.state(id))
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(f.state(id) is DownloadState.Completed)
    }

    @Test
    fun `cancel stops a running download and cleans up`() = runTest {
        val f = Fixture(this).apply {
            client.downloadBlock = { _, progress -> progress(10f, "10%"); CompletableDeferred<Unit>().await(); Result.success("") }
        }

        val id = f.manager.enqueue(request(info = video))
        runCurrent()
        f.manager.cancel(id)
        advanceUntilIdle()

        assertEquals(DownloadState.Canceled, f.state(id))
        assertTrue(id in f.storage.cleaned)
        assertTrue(f.history.rows.isEmpty())
    }

    @Test
    fun `retry runs a failed task again`() = runTest {
        var attempts = 0
        val f = Fixture(this).apply {
            client.downloadBlock = { _, _ -> if (++attempts == 1) Result.failure(RuntimeException("flaky")) else Result.success("") }
        }

        val id = f.manager.enqueue(request(info = video))
        advanceUntilIdle()
        assertTrue(f.state(id) is DownloadState.Failed)

        f.manager.retry(id)
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(2, attempts)
    }

    @Test
    fun `only the configured number of downloads run at once`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val f = Fixture(this).apply { client.downloadBlock = { _, _ -> gate.await(); Result.success("") } }

        val ids = List(DownloadManager.MAX_PARALLEL_DOWNLOADS + 1) { f.manager.enqueue(request(info = video)) }
        runCurrent()

        val states = ids.map { f.state(it) }
        assertEquals(DownloadManager.MAX_PARALLEL_DOWNLOADS, states.count { it is DownloadState.Running })
        assertEquals(1, states.count { it == DownloadState.Queued })

        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(ids.all { f.state(it) is DownloadState.Completed })
    }

    @Test
    fun `hasActiveTasks follows the queue`() = runTest {
        val f = Fixture(this)
        assertEquals(false, f.manager.hasActiveTasks.first())

        f.manager.enqueue(request(info = video))
        assertEquals(true, f.manager.hasActiveTasks.first())

        advanceUntilIdle()
        assertEquals(false, f.manager.hasActiveTasks.first())
    }

    @Test
    fun `remove deletes a task and clearFinished keeps active ones`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val f = Fixture(this).apply { client.downloadBlock = { _, _ -> gate.await(); Result.success("") } }

        val running = f.manager.enqueue(request(info = video))
        runCurrent()
        val other = f.manager.enqueue(request(info = video.copy(id = "v2")))
        runCurrent()
        f.manager.remove(other)
        advanceUntilIdle()
        assertEquals(listOf(running), f.manager.tasks.value.map { it.id })

        f.manager.clearFinished()
        assertEquals(listOf(running), f.manager.tasks.value.map { it.id })
        gate.complete(Unit)
        advanceUntilIdle()
        f.manager.clearFinished()
        assertTrue(f.manager.tasks.value.isEmpty())
    }

    @Test
    fun `interruptAll marks active tasks as failed`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val f = Fixture(this).apply { client.downloadBlock = { _, _ -> gate.await(); Result.success("") } }

        val id = f.manager.enqueue(request(info = video))
        runCurrent()
        f.manager.interruptAll("time limit")
        advanceUntilIdle()

        val state = f.state(id) as DownloadState.Failed
        assertEquals("time limit", state.message)
    }

    @Test
    fun `late progress does not revive an interrupted task`() = runTest {
        lateinit var report: (Float, String) -> Unit
        val f = Fixture(this).apply { client.downloadBlock = { _, progress -> report = progress; awaitCancellation() } }

        val id = f.manager.enqueue(request(info = video))
        runCurrent()
        f.manager.interruptAll("time limit")
        report(50f, "50%")
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Failed)
    }

    @Test
    fun `cancel during the export still lists the saved file`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val f = Fixture(this).apply { exporter.beforeResult = { gate.await() } }

        val id = f.manager.enqueue(request(info = video))
        runCurrent()
        f.manager.cancel(id)
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(1, f.history.rows.size)
    }

    @Test
    fun `a saved lookup that is gone falls back to the link`() = runTest {
        val f = Fixture(this)

        val id = f.manager.enqueue(request(info = video).copy(infoJsonPath = "/info/gone.json"))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(null, f.client.downloads.single().infoJsonPath)
    }

    @Test
    fun `editing the link does not stop a lookup that a download waits for`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val f = Fixture(this).apply {
            client.infoResult = Result.success(video)
            client.beforeMediaResult = { gate.await() }
        }
        val settings = DownloadSettings()

        f.fetcher.prefetch("https://e.com/v", settings)
        runCurrent()
        val id = f.manager.enqueue(request(settings = settings))
        runCurrent()
        f.fetcher.cancel("https://e.com/v", settings)
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(1, f.client.mediaFetchCount)
        assertEquals(0, f.client.fetchCount)
    }

    @Test
    fun `paused is not active and a direct request carries its size`() = runTest {
        assertFalse(DownloadState.Paused(50, 100).isActive)
        val f = Fixture(this)

        val id = f.manager.enqueue(request().copy(direct = DirectInfo("f.zip", 100)))

        assertEquals(100.0, f.manager.tasks.value.first { it.id == id }.sizeBytes)
    }

    // ---- direct links through the Rust engine --------------------------------------------------

    @Test
    fun `a direct link downloads through the engine, exports its folder and records a Direct history row`() = runTest {
        val f = Fixture(this).directLink()

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(f.client.downloads.isEmpty())
        assertEquals(listOf(id), f.engine.downloads)
        assertEquals(listOf(File("/direct/$id")), f.exporter.dirs)
        val row = f.history.rows.single()
        assertEquals("Direct", row.extractor)
        assertEquals("e.com", row.author)
        assertEquals("Hello.mp4", row.title)
        assertEquals(listOf(id), f.storage.deletedDirect)
        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals("file.zip", f.manager.tasks.value.single().title)
    }

    @Test
    fun `a failed or non-direct probe falls back to yt-dlp`() = runTest {
        val failed = Fixture(this).apply {
            client.infoResult = Result.success(video)
            engine.probeResult = Result.failure(EngineException.Network("x"))
        }
        val first = failed.manager.enqueue(request())
        advanceUntilIdle()

        assertEquals(1, failed.client.downloads.size)
        assertTrue(failed.engine.downloads.isEmpty())
        assertTrue(failed.state(first) is DownloadState.Completed)

        val plain = Fixture(this).apply { client.infoResult = Result.success(video) }
        val second = plain.manager.enqueue(request())
        advanceUntilIdle()

        assertEquals(1, plain.client.downloads.size)
        assertTrue(plain.engine.downloads.isEmpty())
        assertTrue(plain.state(second) is DownloadState.Completed)
    }

    @Test
    fun `pre-fetched info and playlist items skip the probe`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }
        f.directLink()

        f.manager.enqueue(request(info = video))
        f.manager.enqueue(request().copy(options = DownloadRequestOptions(playlistItem = 2)))
        advanceUntilIdle()

        assertEquals(0, f.engine.probeCount)
        assertTrue(f.engine.downloads.isEmpty())
    }

    @Test
    fun `engine progress shows size and speed`() = runTest {
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { id, observer ->
            observer.onProgress(id, 50uL, 100uL, 10uL)
            f.engine.pauseSignal.await()
            DownloadOutcome.Paused
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        val running = f.state(id) as DownloadState.Running
        assertEquals(50f, running.percent, 0.001f)
        assertTrue(running.line.contains(" / "))
        assertTrue(running.line.endsWith("/s"))

        f.manager.pause(id)
        advanceUntilIdle()
    }

    @Test
    fun `pause stops the download as Paused and retry resumes the same task`() = runTest {
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { id, observer ->
            observer.onProgress(id, 50uL, 100uL, 10uL)
            f.engine.pauseSignal.await()
            DownloadOutcome.Paused
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()
        assertTrue(f.state(id) is DownloadState.Running)

        f.manager.pause(id)
        advanceUntilIdle()

        assertEquals(listOf(id), f.engine.paused)
        assertEquals(DownloadState.Paused(50, 100), f.state(id))

        f.manager.retry(id)
        advanceUntilIdle()

        assertEquals(listOf(id, id), f.engine.downloads)
        assertEquals(1, f.engine.probeCount)
    }

    @Test
    fun `cancel discards the saved state before showing Canceled`() = runTest {
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { _, _ -> awaitCancellation() }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()
        assertTrue(f.state(id) is DownloadState.Running)

        f.manager.cancel(id)
        advanceUntilIdle()

        assertEquals(listOf(id), f.engine.discarded)
        assertEquals(listOf(id), f.storage.deletedDirect)
        assertEquals(DownloadState.Canceled, f.state(id))
    }

    @Test
    fun `interruptAll keeps the partial direct download`() = runTest {
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { _, _ -> awaitCancellation() }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()
        f.manager.interruptAll("time limit")
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Failed)
        assertTrue(f.engine.discarded.isEmpty())
        assertTrue(f.storage.deletedDirect.isEmpty())
    }

    @Test
    fun `cancel and remove of a paused direct task discard it`() = runTest {
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { _, _ -> DownloadOutcome.Paused }

        val a = f.manager.enqueue(request())
        val b = f.manager.enqueue(request())
        advanceUntilIdle()
        assertTrue(f.state(a) is DownloadState.Paused)
        assertTrue(f.state(b) is DownloadState.Paused)

        f.manager.cancel(a)
        f.manager.remove(b)
        advanceUntilIdle()

        assertEquals(DownloadState.Canceled, f.state(a))
        assertTrue(f.manager.tasks.value.none { it.id == b })
        assertTrue(f.engine.discarded.containsAll(listOf(a, b)))
        assertTrue(f.storage.deletedDirect.containsAll(listOf(a, b)))
    }

    @Test
    fun `retry after a failed direct export does not download again`() = runTest {
        val f = Fixture(this).directLink()
        f.storage.directRoot = folder.root
        f.exporter.result = Result.failure(java.io.IOException("disk full"))
        f.engine.downloadBlock = { id, _ ->
            val file = File(folder.root, "$id/file.zip")
            file.parentFile!!.mkdirs()
            file.writeBytes(ByteArray(100))
            DownloadOutcome.Completed(file.path)
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()
        assertEquals(FailureKind.Storage, (f.state(id) as DownloadState.Failed).kind)

        f.exporter.result = Result.success(listOf(ExportedFile("file.zip", "content://media/2", "application/zip", false)))
        f.manager.retry(id)
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(listOf(id), f.engine.downloads)
    }

    @Test
    fun `a changed file restarts once from zero`() = runTest {
        var calls = 0
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { _, _ ->
            if (++calls == 1) throw EngineException.ResourceChanged() else DownloadOutcome.Completed("/direct/x/file.zip")
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertEquals(listOf(id), f.engine.discarded)
        assertEquals(2, f.engine.downloads.size)
        assertTrue(f.state(id) is DownloadState.Completed)

        val always = Fixture(this).directLink()
        always.engine.downloadBlock = { _, _ -> throw EngineException.ResourceChanged() }
        val other = always.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(always.state(other) is DownloadState.Failed)
        assertEquals(2, always.engine.downloads.size)
    }

    @Test
    fun `AlreadyRunning is retried once after a short wait`() = runTest {
        var calls = 0
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { _, _ ->
            if (++calls == 1) throw EngineException.AlreadyRunning() else DownloadOutcome.Completed("/direct/x/file.zip")
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertEquals(2, f.engine.downloads.size)
        assertTrue(f.state(id) is DownloadState.Completed)
    }

    @Test
    fun `too little free space fails with Storage before downloading`() = runTest {
        val f = Fixture(this).directLink(total = 100uL)
        f.storage.usable = 199

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        val state = f.state(id) as DownloadState.Failed
        assertEquals(FailureKind.Storage, state.kind)
        assertTrue(f.engine.downloads.isEmpty())

        val roomy = Fixture(this).directLink(total = 100uL)
        roomy.storage.usable = 200
        val other = roomy.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(roomy.state(other) is DownloadState.Completed)
    }

    @Test
    fun `an engine error fails the task and keeps its folder`() = runTest {
        val f = Fixture(this).directLink()
        f.engine.downloadBlock = { _, _ -> throw EngineException.Http(404u) }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        val state = f.state(id) as DownloadState.Failed
        assertEquals(FailureKind.Generic, state.kind)
        assertTrue(state.report.contains("404"))
        assertTrue(f.storage.deletedDirect.isEmpty())

        val crashing = Fixture(this).directLink()
        crashing.engine.downloadBlock = { _, _ -> throw RuntimeException("panic") }
        val other = crashing.manager.enqueue(request())
        advanceUntilIdle()

        assertEquals(FailureKind.Generic, (crashing.state(other) as DownloadState.Failed).kind)
    }

    @Test
    fun `private mode keeps direct downloads out of the history`() = runTest {
        val f = Fixture(this).directLink()

        val id = f.manager.enqueue(request(settings = DownloadSettings(privateMode = true)))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertTrue(f.history.rows.isEmpty())
    }

    @Test
    fun `paused direct downloads come back after a restart`() = runTest {
        val f = Fixture(this)
        f.storage.directIds = setOf("t1")
        f.engine.resumable = Result.success(listOf(ResumableTask("t1", "https://e.com/f.zip", "/direct/t1/f.zip", 50uL, 100uL)))

        f.manager.restorePaused(DownloadSettings())

        val task = f.manager.tasks.value.single()
        assertEquals("t1", task.id)
        assertEquals("f.zip", task.title)
        assertEquals(DownloadState.Paused(50, 100), task.state)
        assertEquals(DirectInfo("f.zip", 100), task.request.direct)

        f.manager.retry("t1")
        advanceUntilIdle()

        assertEquals(listOf("t1"), f.engine.downloads)
        assertEquals(0, f.engine.probeCount)
    }

    @Test
    fun `leftover folders and folderless saved state are cleaned up`() = runTest {
        val f = Fixture(this)
        f.storage.directIds = setOf("t1", "orphan")
        f.engine.resumable = Result.success(
            listOf(
                ResumableTask("t1", "https://e.com/f.zip", "/direct/t1/f.zip", 50uL, 100uL),
                ResumableTask("gone", "https://e.com/g.zip", "/direct/gone/g.zip", 1uL, 2uL),
            ),
        )

        f.manager.restorePaused(DownloadSettings())
        advanceUntilIdle()

        assertEquals(listOf("orphan"), f.storage.deletedDirect)
        assertEquals(listOf("gone"), f.engine.discarded)
        assertEquals(listOf("t1"), f.manager.tasks.value.map { it.id })
    }

    @Test
    fun `no direct folders means the engine is never loaded`() = runTest {
        val f = Fixture(this)

        f.manager.restorePaused(DownloadSettings())

        assertEquals(0, f.engineLoads)
        assertTrue(f.manager.tasks.value.isEmpty())
    }

    @Test
    fun `an engine error during restore restores nothing`() = runTest {
        val f = Fixture(this)
        f.storage.directIds = setOf("t1")
        f.engine.resumable = Result.failure(EngineException.Database("x"))

        f.manager.restorePaused(DownloadSettings())

        assertTrue(f.manager.tasks.value.isEmpty())
    }

    @Test
    fun `error summary prefers the last ERROR line, then the last line`() {
        assertEquals("ERROR: b", summarizeError("WARNING: a\nERROR: b\nnote"))
        assertEquals("ERROR: second", summarizeError("ERROR: first\nERROR: second"))
        assertEquals("last", summarizeError("one\n\nlast\n"))
        assertEquals("", summarizeError(""))
    }

    // ---- lookups: sharing, saved info, expiry --------------------------------------------------

    @Test
    fun `the download starts from the saved lookup instead of extracting again`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(1, f.client.fetchCount)
        val plan = f.client.downloads.single()
        assertTrue(plan.infoJsonPath!!.endsWith(".json"))
    }

    @Test
    fun `a lookup started earlier is reused by the download`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }

        f.fetcher.prefetch("https://e.com/v", DownloadSettings())
        advanceUntilIdle()
        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(1, f.client.mediaFetchCount)
        assertEquals(0, f.client.fetchCount)
        assertTrue(f.client.downloads.single().infoJsonPath != null)
    }

    @Test
    fun `an expired saved lookup is retried through the url`() = runTest {
        var attempt = 0
        val f = Fixture(this).apply {
            client.infoResult = Result.success(video)
            client.downloadBlock = { _, _ ->
                if (++attempt == 1) Result.failure(RuntimeException("ERROR: unable to download: HTTP Error 403: Forbidden")) else Result.success("")
            }
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(2, f.client.downloads.size)
        assertTrue(f.client.downloads[0].infoJsonPath != null)
        assertEquals(null, f.client.downloads[1].infoJsonPath)
    }

    @Test
    fun `other download errors are not retried`() = runTest {
        val f = Fixture(this).apply {
            client.infoResult = Result.success(video)
            client.downloadBlock = { _, _ -> Result.failure(RuntimeException("ERROR: Postprocessing: Conversion failed!")) }
        }

        val id = f.manager.enqueue(request())
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Failed)
        assertEquals(1, f.client.downloads.size)
    }

    @Test
    fun `the same link is only looked up once and failures are not cached`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }
        val settings = DownloadSettings()

        assertTrue(f.fetcher.fetch("https://e.com/v", settings).isSuccess)
        assertTrue(f.fetcher.fetch("https://e.com/v", settings).isSuccess)
        assertEquals(1, f.client.mediaFetchCount)

        // Settings that change what the site returns need a new lookup; cosmetic ones do not.
        assertTrue(f.fetcher.fetch("https://e.com/v", settings.copy(extractAudio = true)).isSuccess)
        assertEquals(1, f.client.mediaFetchCount)
        assertTrue(f.fetcher.fetch("https://e.com/v", settings.copy(useProxy = true, proxyUrl = "socks5://x")).isSuccess)
        assertEquals(2, f.client.mediaFetchCount)

        f.client.infoResult = Result.failure(RuntimeException("offline"))
        assertTrue(f.fetcher.fetch("https://e.com/other", settings).isFailure)
        f.client.infoResult = Result.success(video)
        assertTrue(f.fetcher.fetch("https://e.com/other", settings).isSuccess)
        assertEquals(4, f.client.mediaFetchCount)
    }

    @Test
    fun `a lookup that fails for lack of a network is tried once more`() = runTest {
        val f = Fixture(this)
        f.client.infoResult = Result.failure(IllegalStateException("ERROR: Unable to download webpage: [Errno 7] No address associated with hostname"))
        f.client.beforeMediaResult = { if (f.client.mediaFetchCount == 2) f.client.infoResult = Result.success(video) }

        assertTrue(f.fetcher.fetch("https://e.com/v", DownloadSettings()).isSuccess)
        assertEquals(2, f.client.mediaFetchCount)
    }

    @Test
    fun `a link that points to a playlist falls back to a video lookup for downloading`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }
        // Looks like a playlist to the flat lookup: simulate by pre-loading a playlist result.
        f.fetcher.prefetch("https://e.com/v", DownloadSettings())
        advanceUntilIdle()

        val result = f.fetcher.fetchVideo("https://e.com/v", DownloadSettings(), playlistItem = 2)

        assertTrue(result.getOrThrow().info is VideoInfo)
        assertEquals(1, f.client.fetchCount) // a playlist item always needs its own video lookup
    }

    /** A dubbed video: the lookup may resolve to the audio stream, but the formats include video. */
    private val dubbed = video.copy(
        vcodec = "none",
        formatId = "251-7",
        fileSize = 4.0,
        formats = listOf(
            Format(formatId = "251-7", ext = "webm", vcodec = "none", acodec = "opus", fileSize = 4.0),
            Format(formatId = "315", ext = "webm", vcodec = "vp9", acodec = "none", fileSize = 900.0),
        ),
    )

    @Test
    fun `an audio download followed by a video download of the same link downloads video without a second lookup`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(dubbed) }
        val audio = DownloadSettings(extractAudio = true)

        f.fetcher.prefetch("https://e.com/v", audio)
        advanceUntilIdle()
        f.manager.enqueue(request(settings = audio))
        advanceUntilIdle()
        f.manager.enqueue(request(settings = DownloadSettings())) // Auto
        advanceUntilIdle()
        val fetched = f.fetcher.fetch("https://e.com/v", DownloadSettings()).getOrThrow() // Custom, suggested formats
        f.manager.enqueue(request(info = fetched.info as VideoInfo))
        advanceUntilIdle()

        val plans = f.client.downloads
        assertEquals(listOf(true, false, false), plans.map { it.isAudio })
        assertEquals(listOf(true, false, false), plans.map { "-x" in it.args })
        assertEquals(1, f.client.mediaFetchCount + f.client.fetchCount)
        // The audio task shows the audio size, even though one lookup serves both types.
        assertEquals(4.0, f.manager.tasks.value.first().sizeBytes!!, 0.0)
    }

    @Test
    fun `yt-dlp progress shows a steady speed without the byte counters`() = runTest {
        val f = Fixture(this).apply {
            client.downloadBlock = { _, onProgress ->
                onProgress(1f, "[download]   1.0% of  100.00MiB at    1.00MiB/s ETA 01:39 {1048576/104857600}")
                awaitCancellation()
            }
        }
        val id = f.manager.enqueue(request(info = video))
        runCurrent()

        assertEquals("[download]   1.0% of  100.00MiB at    1.00MiB/s ETA 01:39", (f.state(id) as DownloadState.Running).line)
        f.manager.cancel(id)
        advanceUntilIdle()
    }

    @Test
    fun `changing the quality after the lookup picks the formats again without asking the site`() = runTest {
        val low = Format(formatId = "303", ext = "webm", vcodec = "vp9", acodec = "none", fileSize = 100.0)
        val high = Format(formatId = "315", ext = "webm", vcodec = "vp9", acodec = "none", fileSize = 900.0)
        val found = video.copy(originalUrl = "https://e.com/o", formats = listOf(low, high), requestedFormats = listOf(high))
        val f = Fixture(this).apply {
            client.infoResult = Result.success(found)
            client.reselected = found.copy(originalUrl = null, requestedFormats = listOf(low))
        }
        val hd = DownloadSettings(videoResolution = VideoResolutionPreference.P1080)

        f.fetcher.prefetch("https://e.com/v", DownloadSettings())
        val info = f.fetcher.fetch("https://e.com/v", hd).getOrThrow().info as VideoInfo
        f.fetcher.fetch("https://e.com/v", hd)
        val before = f.fetcher.fetch("https://e.com/v", DownloadSettings()).getOrThrow().info as VideoInfo

        assertEquals(listOf("303"), info.requestedFormats!!.map { it.formatId })
        assertEquals("https://e.com/o", info.sourceUrl)
        assertEquals(listOf("315"), before.requestedFormats!!.map { it.formatId })
        assertEquals(1, f.client.mediaFetchCount)
        assertEquals(1, f.client.reselectCount)
    }

    @Test
    fun `a failed new pick shows no stale formats`() = runTest {
        val high = Format(formatId = "315", ext = "webm", vcodec = "vp9", acodec = "none")
        val f = Fixture(this).apply { client.infoResult = Result.success(video.copy(formats = listOf(high), requestedFormats = listOf(high))) }

        f.fetcher.prefetch("https://e.com/v", DownloadSettings())
        val info = f.fetcher.fetch("https://e.com/v", DownloadSettings(videoResolution = VideoResolutionPreference.P480)).getOrThrow().info

        assertEquals(null, (info as VideoInfo).requestedFormats)
        assertEquals(1, info.formats!!.size)
    }

    private val bigJson = """{"formats":[
        {"format_id":"251","url":"https://r1.googlevideo.com/a?x=1","protocol":"https","filesize":9000000,"downloader_options":{"http_chunk_size":10485760}},
        {"format_id":"315","url":"https://r1.googlevideo.com/v?x=1","protocol":"https","filesize":943718400,"downloader_options":{"http_chunk_size":10485760}}]}"""
    private val big = video.copy(requestedFormats = listOf(
        Format(formatId = "315", vcodec = "vp9", acodec = "none"), Format(formatId = "251", vcodec = "none", acodec = "opus"),
    ))

    private fun TestScope.bigDownload(f: Fixture, settings: DownloadSettings = DownloadSettings()): String {
        f.storage.infoJson["/info/big.json"] = bigJson
        val id = f.manager.enqueue(request(info = big, settings = settings).copy(infoJsonPath = "/info/big.json"))
        advanceUntilIdle()
        return id
    }

    @Test
    fun `a large YouTube stream is fetched in parallel pieces of the chosen formats`() = runTest {
        val f = Fixture(this)
        var used: String? = null
        f.client.downloadBlock = { plan, _ -> used = f.storage.infoJson[plan.infoJsonPath]; Result.success("") }

        val id = bigDownload(f)

        assertTrue(f.state(id) is DownloadState.Completed)
        val args = f.client.downloads.single().args
        assertEquals("315+251", args[args.indexOf("-f") + 1])
        assertTrue("--abort-on-unavailable-fragments" in args)
        assertEquals("8", args[args.indexOf("--concurrent-fragments") + 1])
        assertTrue(used!!.contains("range=0-10485759"))
        assertEquals(setOf("/info/big.json"), f.storage.infoJson.keys) // the rewritten copy is removed again
    }

    @Test
    fun `failing pieces fall back to the plain download`() = runTest {
        val f = Fixture(this)
        var attempt = 0
        f.client.downloadBlock = { _, _ ->
            if (++attempt == 1) Result.failure(RuntimeException("ValueError: write to closed file")) else Result.success("")
        }

        val id = bigDownload(f)

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(2, f.client.downloads.size)
        assertEquals("/info/big.json", f.client.downloads[1].infoJsonPath)
    }

    @Test
    fun `a postprocessing error after parallel pieces does not download again`() = runTest {
        val f = Fixture(this)
        f.client.downloadBlock = { _, _ -> Result.failure(RuntimeException("ERROR: Postprocessing: Conversion failed!")) }

        val id = bigDownload(f)

        assertTrue(f.state(id) is DownloadState.Failed)
        assertEquals(1, f.client.downloads.size)
    }

    @Test
    fun `audio, aria2c, speed limits and a single connection keep the plain download`() = runTest {
        listOf(
            DownloadSettings(extractAudio = true),
            DownloadSettings(useAria2c = true),
            DownloadSettings(rateLimit = true),
            DownloadSettings(concurrentFragments = 1),
        ).forEach { settings ->
            val f = Fixture(this)
            bigDownload(f, settings)
            assertEquals("/info/big.json", f.client.downloads.single().infoJsonPath)
        }
    }

    // ---- video and audio streams through the Rust engine -----------------------------------------

    private fun streamsJson(sig: String) = """{"id":"v1","title":"Hello","webpage_url":"https://e.com/v","formats":[
        {"format_id":"251","ext":"webm","url":"https://r1.googlevideo.com/a?sig=$sig","protocol":"https","filesize":10,"downloader_options":{"http_chunk_size":10485760}},
        {"format_id":"315","ext":"webm","url":"https://r1.googlevideo.com/v?sig=$sig","protocol":"https","filesize":100,"http_headers":{"User-Agent":"UA"}}]}"""

    /** A download whose streams the engine can fetch; the engine writes real files into [folder]. */
    private fun TestScope.streamFixture(): Fixture = Fixture(this).apply {
        storage.workRoot = folder.root.invariantSeparatorsPath
        storage.directRoot = File(folder.root, "rust_dl")
        storage.infoJson["/info/s.json"] = streamsJson("old")
        client.outputPath = Result.success("${storage.workRoot}/stage/ID/Hello [v1].webm")
        // Long enough for yt-dlp to name the file meanwhile.
        engine.downloadBlock = { id, _ -> delay(2_000); writeStream(id) }
    }

    private fun Fixture.writeStream(engineId: String): DownloadOutcome {
        val file = File(storage.directDir(engineId.substringBefore('.')), engineId.substringAfter('.') + ".webm")
        file.parentFile!!.mkdirs()
        file.writeText(engineId)
        return DownloadOutcome.Completed(file.path)
    }

    private fun Fixture.start(settings: DownloadSettings = DownloadSettings()): String {
        val id = manager.enqueue(request(info = big, settings = settings).copy(infoJsonPath = "/info/s.json"))
        client.outputPath = client.outputPath.map { it.replace("ID", id) }
        return id
    }

    @Test
    fun `the engine fetches video and audio and yt-dlp only merges them`() = runTest {
        val f = streamFixture()
        var found = emptyList<String>()
        f.client.downloadBlock = { _, _ -> found = File(folder.root, "tmp").walk().filter { it.isFile }.map { it.name }.sorted().toList(); Result.success("") }

        val id = f.start()
        advanceUntilIdle()

        assertTrue(f.state(id).toString(), f.state(id) is DownloadState.Completed)
        assertEquals(listOf("$id.0", "$id.1"), f.engine.downloads)
        assertEquals(mapOf("User-Agent" to "UA"), f.engine.requests[0].second.headers)
        assertEquals(10485760uL, f.engine.requests[1].second.maxRequestBytes)
        assertEquals(listOf("Hello [v1].f251.webm", "Hello [v1].f315.webm"), found)
        val plan = f.client.downloads.single()
        assertEquals("/info/s.json", plan.infoJsonPath)
        assertEquals("315+251", plan.args[plan.args.lastIndexOf("-f") + 1])
        assertEquals("force", plan.args[plan.args.indexOf("--fixup") + 1])
        assertEquals(listOf(id), f.storage.deletedDirect)
    }

    @Test
    fun `without a known name yt-dlp reads the finished streams from disk`() = runTest {
        val f = streamFixture()
        f.client.outputPath = Result.failure(IllegalStateException("x"))
        var json = ""
        f.client.downloadBlock = { plan, _ -> json = f.storage.infoJson.getValue(plan.infoJsonPath!!); Result.success("") }

        val id = f.start()
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertTrue("--enable-file-urls" in f.client.downloads.single().args)
        assertFalse(json.contains("googlevideo"))
        assertTrue(json, json.contains("file:///") && json.contains("/$id/0.webm"))
    }

    @Test
    fun `an expired link is looked up again and the finished parts are kept`() = runTest {
        val f = streamFixture()
        f.client.infoResult = Result.success(video)
        f.client.videoJson = streamsJson("new")
        f.engine.downloadBlock = { id, _ ->
            val link = f.engine.requests.last().first
            when {
                id.endsWith(".1") -> f.writeStream(id)
                link.contains("sig=old") -> { delay(10); throw EngineException.Http(403u) }
                else -> f.writeStream(id)
            }
        }

        val id = f.start()
        advanceUntilIdle()

        assertTrue(f.state(id).toString(), f.state(id) is DownloadState.Completed)
        assertEquals(1, f.client.fetchCount)
        assertEquals("the audio is not fetched twice", listOf("$id.0", "$id.1", "$id.0"), f.engine.downloads)
        assertTrue(f.engine.discarded.isEmpty())
    }

    @Test
    fun `a site that serves only the start of a file is not looked up again and again`() = runTest {
        val f = streamFixture()
        f.client.infoResult = Result.success(video)
        f.client.videoJson = streamsJson("new")
        var saved = 0uL
        f.engine.downloadBlock = { id, _ ->
            saved++
            f.engine.resumable = Result.success(listOf(ResumableTask(id, "u", "d", saved, 100uL)))
            throw EngineException.Http(403u)
        }

        val id = f.start()
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(0, f.client.fetchCount)
        assertEquals("yt-dlp downloads it", "/info/s.json", f.client.downloads.single().infoJsonPath)
    }

    @Test
    fun `a small file is handed over without waiting for its name`() = runTest {
        val f = streamFixture()
        f.engine.downloadBlock = { id, _ -> delay(300); f.writeStream(id) }

        val id = f.start()
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(0, f.client.outputPathCount)
        assertTrue("--enable-file-urls" in f.client.downloads.single().args)
    }

    @Test
    fun `pause also stops streams that have not started yet`() = runTest {
        val f = streamFixture()
        f.client.infoResult = Result.success(video)
        f.client.videoJson = streamsJson("new")
        f.client.beforeVideoResult = { delay(5_000) }
        f.engine.downloadBlock = { id, _ -> if (id.endsWith(".1")) f.writeStream(id) else { delay(10); throw EngineException.Http(403u) } }
        val id = f.start()
        advanceTimeBy(1_000)
        assertEquals("the new lookup runs", 1, f.client.fetchCount)

        f.manager.pause(id)
        advanceUntilIdle()

        assertTrue(f.state(id).toString(), f.state(id) is DownloadState.Paused)
        assertEquals(2, f.engine.downloads.size)
    }

    @Test
    fun `a link refused from the start goes to yt-dlp without another lookup`() = runTest {
        val f = streamFixture()
        f.engine.downloadBlock = { _, _ -> throw EngineException.Http(403u) }

        val id = f.start()
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(0, f.client.fetchCount)
        assertEquals("/info/s.json", f.client.downloads.single().infoJsonPath)
        assertFalse("--enable-file-urls" in f.client.downloads.single().args)
        assertEquals(listOf("$id.0", "$id.1"), f.engine.discarded)
        assertTrue(f.manager.tasks.value.single().engineIds.isEmpty())
    }

    @Test
    fun `a lost connection fails with a clear cause and Retry carries on`() = runTest {
        val f = streamFixture()
        f.engine.downloadBlock = { id, _ -> if (id.endsWith(".1")) f.writeStream(id) else { delay(10); throw EngineException.Network("x") } }
        val id = f.start()
        advanceUntilIdle()

        assertEquals(FailureKind.Network, (f.state(id) as DownloadState.Failed).kind)
        assertTrue(f.client.downloads.isEmpty() && f.engine.discarded.isEmpty() && f.storage.deletedDirect.isEmpty())

        f.engine.downloadBlock = { engineId, _ -> f.writeStream(engineId) }
        f.manager.retry(id)
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(listOf("$id.0", "$id.1", "$id.0"), f.engine.downloads)
    }

    @Test
    fun `streams can be paused, survive a restart, and carry on`() = runTest {
        val f = streamFixture()
        f.engine.downloadBlock = { id, _ -> if (id.endsWith(".1")) f.writeStream(id) else { f.engine.pauseSignal.await(); DownloadOutcome.Paused } }
        val id = f.start()
        runCurrent()
        assertTrue(f.manager.tasks.value.single().canPause)
        f.manager.pause(id)
        advanceUntilIdle()
        assertTrue(f.state(id) is DownloadState.Paused)
        assertTrue(f.engine.discarded.isEmpty())

        val next = streamFixture()
        next.storage.infoJson.clear()
        next.storage.resume += f.storage.resume
        next.storage.directIds = setOf(id)
        next.engine.resumable = Result.success(listOf(ResumableTask("$id.0", "https://r1.googlevideo.com/v", "x/0.webm", 60uL, 100uL)))
        next.manager.restorePaused(DownloadSettings())
        advanceUntilIdle()
        val paused = next.state(id) as DownloadState.Paused
        assertEquals(60 + "$id.1".length.toLong(), paused.downloaded)
        assertTrue(next.engine.discarded.isEmpty() && next.storage.deletedDirect.isEmpty())

        next.manager.retry(id)
        next.client.outputPath = next.client.outputPath.map { it.replace("ID", id) }
        advanceUntilIdle()
        assertTrue(next.state(id).toString(), next.state(id) is DownloadState.Completed)
        assertEquals(listOf("$id.0"), next.engine.downloads)
        assertEquals("no new lookup", 0, next.client.fetchCount)
    }

    @Test
    fun `cancel forgets both streams`() = runTest {
        val f = streamFixture()
        f.engine.downloadBlock = { _, _ -> awaitCancellation() }
        val id = f.start()
        runCurrent()

        f.manager.cancel(id)
        advanceUntilIdle()

        assertEquals(DownloadState.Canceled, f.state(id))
        assertEquals(listOf("$id.0", "$id.1"), f.engine.discarded)
        assertEquals(listOf(id), f.storage.deletedDirect)
    }

    @Test
    fun `a failed merge keeps the streams for the retry`() = runTest {
        val f = streamFixture()
        f.client.downloadBlock = { _, _ -> Result.failure(RuntimeException("ERROR: Postprocessing: Conversion failed!")) }
        val id = f.start()
        advanceUntilIdle()
        assertTrue(f.state(id) is DownloadState.Failed)

        f.client.downloadBlock = { _, _ -> Result.success("") }
        f.manager.retry(id)
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(listOf("$id.0", "$id.1"), f.engine.downloads)
    }

    @Test
    fun `streams that cannot be merged twice are downloaded again`() = runTest {
        val f = streamFixture()
        f.client.downloadBlock = { _, _ -> Result.failure(RuntimeException("ERROR: Postprocessing: Conversion failed!")) }
        val id = f.start()
        advanceUntilIdle()
        f.manager.retry(id)
        advanceUntilIdle()
        assertEquals(2, f.engine.downloads.size)
        assertEquals(listOf(id), f.storage.deletedDirect)
        assertTrue(f.manager.tasks.value.single().engineIds.isEmpty())
    }

    /** A post on X that yt-dlp would download as HLS, but that is also there as one file. */
    private suspend fun TestScope.startPost(f: Fixture, settings: DownloadSettings = DownloadSettings(), formatId: String = ""): String {
        val json = """{"id":"p1","title":"Post","extractor_key":"Twitter","webpage_url":"https://x.com/a/status/1",
            "requested_formats":[{"format_id":"hls-1","protocol":"m3u8_native","vcodec":"avc1.64","acodec":"none","height":1080}],
            "formats":[{"format_id":"hls-1","url":"https://v/1.m3u8","protocol":"m3u8_native","ext":"mp4","vcodec":"avc1.64","acodec":"none","height":1080},
            {"format_id":"http-10368","url":"https://v/1.mp4","protocol":"https","ext":"mp4","height":1080,"tbr":10368}]}"""
        f.storage.infoJson["/info/p.json"] = json
        val id = f.manager.enqueue(
            request(info = YtDlpJson.decodeFromString<VideoInfo>(json), settings = settings)
                .copy(infoJsonPath = "/info/p.json", options = DownloadRequestOptions(formatId = formatId)),
        )
        advanceUntilIdle()
        return id
    }

    private fun formatOf(plan: DownloadPlan): String? = plan.args.lastIndexOf("-f").takeIf { it >= 0 }?.let { plan.args[it + 1] }

    @Test
    fun `a post on X is fetched as one file by the engine`() = runTest {
        val f = streamFixture()
        val id = startPost(f)

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals(listOf("$id.0"), f.engine.downloads)
        assertEquals("http-10368", formatOf(f.client.downloads.single()))
    }

    @Test
    fun `a post on X falls back to HLS when its file is refused`() = runTest {
        val f = streamFixture()
        f.engine.downloadBlock = { _, _ -> throw EngineException.Http(403u) }
        f.client.downloadBlock = { plan, _ ->
            if (formatOf(plan) == "http-10368") Result.failure(RuntimeException("unable to download video data: HTTP Error 403: Forbidden")) else Result.success("")
        }

        val id = startPost(f)

        assertTrue(f.state(id) is DownloadState.Completed)
        assertEquals("yt-dlp picks HLS itself", listOf("http-10368", null), f.client.downloads.map(::formatOf))
        assertTrue("the shared lookup is kept", "/info/p.json" in f.storage.infoJson)
    }

    @Test
    fun `on X the file is also preferred without the engine, but never over the user's choice`() = runTest {
        val limited = streamFixture()
        startPost(limited, DownloadSettings(rateLimit = true))
        assertTrue(limited.engine.downloads.isEmpty())
        assertEquals("http-10368", formatOf(limited.client.downloads.single()))

        val chosen = streamFixture()
        startPost(chosen, formatId = "hls-1")
        assertEquals("hls-1", formatOf(chosen.client.downloads.single()))
    }

    @Test
    fun `settings the engine does not support leave the streams to yt-dlp`() = runTest {
        listOf(
            DownloadSettings(useProxy = true, proxyUrl = "http://p"), DownloadSettings(rateLimit = true),
            DownloadSettings(useAria2c = true), DownloadSettings(forceIpv4 = true),
        ).forEach { settings ->
            val f = streamFixture()
            f.start(settings)
            advanceUntilIdle()
            assertTrue("$settings", f.engine.downloads.isEmpty() && f.client.downloads.isNotEmpty())
        }
    }
}
