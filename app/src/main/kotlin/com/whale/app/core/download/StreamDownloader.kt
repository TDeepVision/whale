package com.whale.app.core.download

import com.whale.app.core.diagnostics.PerfLog
import com.whale.app.core.ytdlp.MediaStream
import com.whale.rust.DownloadEngineInterface
import com.whale.rust.DownloadObserver
import com.whale.rust.DownloadOutcome
import com.whale.rust.EngineException
import com.whale.rust.RequestSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches the video and audio stream of one download at the same time with the Rust engine, into the task's
 * `rust_dl` folder. What is finished or half done stays there, so the next call carries on with it, also when the
 * streams have new links by then.
 */
@Singleton
class StreamDownloader @Inject constructor(
    private val engine: dagger.Lazy<DownloadEngineInterface>,
    private val storage: DownloadStorage,
) {
    sealed interface Outcome {
        data class Completed(val files: List<File>) : Outcome
        data class Paused(val downloaded: Long, val total: Long?) : Outcome
        data class Failed(val error: Throwable, val total: Long?) : Outcome
    }

    /** Tasks the user paused. The engine only knows downloads that run, not those that are about to start. */
    private val paused = MutableStateFlow(emptySet<String>())

    /** Call before a task starts or carries on. */
    fun resume(taskId: String) = paused.update { it - taskId }

    fun pause(taskId: String, engineIds: List<String>) {
        paused.update { it + taskId }
        engineIds.forEach { engine.get().pause(it) }
    }

    suspend fun download(
        taskId: String,
        streams: List<MediaStream>,
        connections: Int,
        onProgress: (DownloadState.Running) -> Unit,
    ): Outcome {
        val dir = storage.directDir(taskId)
        val files = streams.mapIndexed { index, stream -> File(dir, "$index.${stream.ext}") }
        val progress = TransferProgress(streams.map { it.sizeBytes })
        val shares = shareConnections(connections, streams)
        fun report(index: Int, bytes: Long, size: Long?, speed: Long) {
            progress.update(index, bytes, size, speed, PerfLog.now())?.let(onProgress)
        }
        return try {
            val completed = coroutineScope {
                streams.mapIndexed { index, stream ->
                    async {
                        // The engine renames a file to its final name only once it is complete.
                        if (files[index].isFile) {
                            report(index, files[index].length(), files[index].length(), 0)
                            return@async true
                        }
                        val outcome = fetch(taskId, idOf(taskId, index), stream, files[index], shares[index]) { bytes, size, speed -> report(index, bytes, size, speed) }
                        if (outcome is DownloadOutcome.Paused) pause(taskId, idsOf(taskId, streams.size))
                        outcome is DownloadOutcome.Completed
                    }
                }.awaitAll()
            }
            if (completed.all { it }) Outcome.Completed(files) else Outcome.Paused(progress.downloaded, progress.total)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Not only EngineException: a Rust panic arrives as a UniFFI internal exception.
            Outcome.Failed(e, progress.total)
        }
    }

    private suspend fun fetch(taskId: String, id: String, stream: MediaStream, file: File, connections: Int, report: (Long, Long?, Long) -> Unit): DownloadOutcome {
        stream.availableAt?.let { time ->
            withTimeoutOrNull((time * 1000 - System.currentTimeMillis()).coerceIn(0, MAX_AVAILABLE_WAIT_MILLIS)) { paused.first { taskId in it } }
        }
        val observer = object : DownloadObserver {
            override fun onProgress(taskId: String, downloaded: ULong, total: ULong?, speedBps: ULong) =
                report(downloaded.toLong(), total?.toLong(), speedBps.toLong())
        }
        val spec = RequestSpec(stream.headers, stream.maxRequestBytes?.toULong())
        var restarted = false
        var waits = 0
        while (true) {
            if (taskId in paused.value) return DownloadOutcome.Paused
            try {
                return engine.get().download(id, stream.url, spec, file.parent.orEmpty(), file.name, connections.toUByte(), observer)
            } catch (e: EngineException.ResourceChanged) {
                if (restarted) throw e
                restarted = true
                engine.get().discard(id)
            } catch (e: EngineException.AlreadyRunning) {
                // The previous run of this stream is still stopping.
                if (++waits > MAX_RUNNING_WAITS) throw e
                delay(RUNNING_WAIT_MILLIS)
            }
        }
    }

    /** Bytes of this task that are already on disk. */
    fun savedBytes(taskId: String): Long {
        val partial = runCatching { engine.get().listResumable() }.getOrDefault(emptyList())
        return partial.filter { taskIdOf(it.taskId) == taskId }.sumOf { it.downloaded.toLong() } + completedFiles(storage.directDir(taskId)).sumOf { it.length() }
    }

    companion object {
        private const val RUNNING_WAIT_MILLIS = 500L
        private const val MAX_RUNNING_WAITS = 6
        private const val MAX_AVAILABLE_WAIT_MILLIS = 60_000L
        private const val SMALL_STREAM_CONNECTIONS = 2

        /** The engine's id for one stream. Task ids are UUIDs, so they contain no dot themselves. */
        private fun idOf(taskId: String, index: Int) = "$taskId.$index"

        fun idsOf(taskId: String, count: Int): List<String> = List(count) { idOf(taskId, it) }

        fun taskIdOf(engineId: String): String = engineId.substringBefore('.')

        fun completedFiles(dir: File): List<File> = dir.listFiles { file -> file.isFile && file.extension != "part" }.orEmpty().toList()

        /** The largest stream gets all [connections]; audio next to a video needs only a few of its own. */
        internal fun shareConnections(connections: Int, streams: List<MediaStream>): List<Int> {
            // Without sizes the first one counts as the largest: yt-dlp names the video first.
            val largest = streams.indices.maxByOrNull { streams[it].sizeBytes ?: 0 }
            return streams.indices.map { if (it == largest) connections else minOf(SMALL_STREAM_CONNECTIONS, connections) }
        }
    }
}
