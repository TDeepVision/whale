package com.whale.app.core.download

import com.whale.rust.DownloadEngineInterface
import com.whale.rust.DownloadObserver
import com.whale.rust.DownloadOutcome
import com.whale.rust.ProbeResult
import com.whale.rust.RequestSpec
import com.whale.rust.ResumableTask
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

class FakeEngine : DownloadEngineInterface {
    var probeResult: Result<ProbeResult> = Result.success(ProbeResult(false, null, false, "page", "text/html"))
    var probeCount = 0
    var probeDelayMillis = 0L

    override suspend fun probe(url: String): ProbeResult {
        probeCount++
        if (probeDelayMillis > 0) delay(probeDelayMillis)
        return probeResult.getOrThrow()
    }

    val pauseSignal = CompletableDeferred<Unit>()
    var downloadBlock: suspend (taskId: String, observer: DownloadObserver) -> DownloadOutcome =
        { id, _ -> DownloadOutcome.Completed("/direct/$id/file.zip") }
    val downloads = mutableListOf<String>()
    val requests = mutableListOf<Pair<String, RequestSpec>>()

    override suspend fun download(
        taskId: String,
        url: String,
        request: RequestSpec,
        destDir: String,
        fileName: String,
        connections: UByte,
        observer: DownloadObserver,
    ): DownloadOutcome {
        downloads += taskId
        requests += url to request
        return downloadBlock(taskId, observer)
    }

    val paused = mutableListOf<String>()

    override fun pause(taskId: String) {
        paused += taskId
        pauseSignal.complete(Unit)
    }

    val discarded = mutableListOf<String>()

    override suspend fun discard(taskId: String) {
        discarded += taskId
    }

    var resumable: Result<List<ResumableTask>> = Result.success(emptyList())

    override fun listResumable(): List<ResumableTask> = resumable.getOrThrow()

    fun direct(name: String = "file.zip", total: ULong? = 100uL) = ProbeResult(true, total, true, name, null)
}
