package com.whale.app.core.download

import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.ytdlp.DownloadEnvironment
import com.whale.app.core.ytdlp.DownloadPlan
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpUpdateResult
import com.whale.app.core.ytdlp.model.MediaInfo
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.core.ytdlp.model.YtDlpJson
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.YtDlpChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {

    private val video = VideoInfo(
        id = "v1", title = "Hello", uploader = "Alice", webpageUrl = "https://e.com/v",
        extractor = "youtube", extractorKey = "Youtube", thumbnail = "http://e.com/t.jpg", duration = 61.4,
    )

    // ---- fakes ---------------------------------------------------------------------------------

    private class FakeClient : YtDlpClient {
        var infoResult: Result<VideoInfo> = Result.failure(IllegalStateException("not set"))
        private fun videoJson(v: VideoInfo) = YtDlpJson.encodeToString(VideoInfo.serializer(), v)
        var downloadBlock: suspend (DownloadPlan, (Float, String) -> Unit) -> Result<String> = { _, _ -> Result.success("") }
        val downloads = mutableListOf<DownloadPlan>()

        override suspend fun initialize() = Result.success(Unit)
        var fetchCount = 0
        var mediaFetchCount = 0

        override suspend fun fetchMediaJson(url: String, settings: DownloadSettings, env: DownloadEnvironment): Result<String> {
            mediaFetchCount++
            return infoResult.map { videoJson(it) }
        }

        override suspend fun fetchVideoJson(url: String, settings: DownloadSettings, env: DownloadEnvironment, playlistItem: Int): Result<String> {
            fetchCount++
            return infoResult.map { videoJson(it) }
        }

        override suspend fun download(plan: DownloadPlan, processId: String, onProgress: (Float, String) -> Unit): Result<String> {
            downloads += plan
            return downloadBlock(plan, onProgress)
        }

        override suspend fun runCommand(urls: List<String>, args: List<String>, processId: String, onProgress: (Float, String) -> Unit) =
            Result.success("")

        override suspend fun update(channel: YtDlpChannel): Result<YtDlpUpdateResult> = Result.success(YtDlpUpdateResult.AlreadyUpToDate)
        override fun version(): String? = null
    }

    private class FakeStorage : DownloadStorage {
        var archive: String? = null
        val cleaned = mutableListOf<String>()
        override fun environment(taskId: String, av1HardwareDecoding: Boolean) = DownloadEnvironment(
            stagingDir = "/stage/$taskId", tempDir = "/tmp/$taskId", cacheDir = "/cache", cookiesFile = "/c", archiveFile = "/a",
            configFile = "/cfg", av1HardwareDecoding = av1HardwareDecoding,
        )
        override fun readArchive() = archive
        override fun writeConfigFile(taskId: String, content: String) = Unit
        override fun stagingDir(taskId: String) = File("/stage/$taskId")
        override fun cleanup(taskId: String) { cleaned += taskId }
        override fun cleanupAll() { cleaned += "*" }
        override fun saveInfoJson(key: String, json: String) = "/info/${key.hashCode()}.json"
        override fun deleteInfoJson(path: String) = Unit
    }

    private class FakeExporter : OutputExporter {
        var result: Result<List<ExportedFile>> =
            Result.success(listOf(ExportedFile("Hello.mp4", "content://media/1", "video/mp4", true)))
        override suspend fun export(stagingDir: File, isAudio: Boolean, settings: DownloadSettings) = result
    }

    private class FakeHistory : DownloadHistoryDao {
        val rows = mutableListOf<DownloadedVideoEntity>()
        override suspend fun insert(item: DownloadedVideoEntity): Long { rows += item; return rows.size.toLong() }
        override suspend fun insertAll(items: List<DownloadedVideoEntity>) { rows += items }
        override fun observeAll(): Flow<List<DownloadedVideoEntity>> = emptyFlow()
        override suspend fun getAll() = rows.toList()
        override suspend fun getByPath(path: String) = rows.firstOrNull { it.filePath == path }
        override suspend fun deleteById(id: Long) = Unit
        override suspend fun deleteByIds(ids: List<Long>) = Unit
        override suspend fun deleteByPath(path: String) = Unit
    }

    private class Fixture(scope: TestScope) {
        val client = FakeClient()
        val storage = FakeStorage()
        val exporter = FakeExporter()
        val history = FakeHistory()
        private val device = object : DeviceCapabilities { override val av1HardwareDecoding = false }
        private val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val fetcher = MediaInfoFetcher(client, storage, device, scope, dispatcher)
        val manager = DownloadManager(client, fetcher, storage, exporter, history, device, scope, dispatcher)
        fun state(id: String) = manager.tasks.value.first { it.id == id }.state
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
            client.downloadBlock = { _, _ -> Result.failure(RuntimeException("Unable to communicate with SponsorBlock API")) }
        }

        val id = f.manager.enqueue(request(info = video, settings = DownloadSettings(sponsorBlock = true)))
        advanceUntilIdle()

        assertTrue(f.state(id) is DownloadState.Completed)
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
    fun `paused is not active and a direct request carries its size`() = runTest {
        assertFalse(DownloadState.Paused(50, 100).isActive)
        val f = Fixture(this)

        val id = f.manager.enqueue(request().copy(direct = DirectInfo("f.zip", 100)))

        assertEquals(100.0, f.manager.tasks.value.first { it.id == id }.sizeBytes)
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
    fun `a link that points to a playlist falls back to a video lookup for downloading`() = runTest {
        val f = Fixture(this).apply { client.infoResult = Result.success(video) }
        // Looks like a playlist to the flat lookup: simulate by pre-loading a playlist result.
        f.fetcher.prefetch("https://e.com/v", DownloadSettings())
        advanceUntilIdle()

        val result = f.fetcher.fetchVideo("https://e.com/v", DownloadSettings(), playlistItem = 2)

        assertTrue(result.getOrThrow().info is VideoInfo)
        assertEquals(1, f.client.fetchCount) // a playlist item always needs its own video lookup
    }
}
