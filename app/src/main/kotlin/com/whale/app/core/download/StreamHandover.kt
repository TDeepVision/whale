package com.whale.app.core.download

import com.whale.app.core.ytdlp.DownloadPlan
import com.whale.app.core.ytdlp.MediaStream
import com.whale.app.core.ytdlp.MediaStreams
import java.io.File

/**
 * Gives yt-dlp the streams the engine fetched, so that it only merges and tags them.
 *
 * yt-dlp skips a stream whose file is already in its temporary folder, so the files are moved there under the names
 * it would use. When a name is not known, yt-dlp reads the file from where it is instead, which costs a copy.
 */
class StreamHandover private constructor(
    /** The command to run. */
    val plan: DownloadPlan,
    private val moved: List<Pair<File, File>>,
    private val storage: DownloadStorage,
    private val changedInfoPath: String?,
) {
    /** Puts files that yt-dlp has not used up back, so that a retry does not download them again. */
    fun undo() {
        moved.forEach { (from, to) -> if (to.isFile) to.renameTo(from) }
        changedInfoPath?.let(storage::deleteInfoJson)
    }

    companion object {
        /** [plan] names the formats of [streams]; [outputPath] is the final path according to yt-dlp, or null when it did not say. */
        fun of(taskId: String, plan: DownloadPlan, tempDir: File, outputPath: String?, streams: List<MediaStream>, files: List<File>, storage: DownloadStorage): StreamHandover {
            // yt-dlp only repairs known faults, such as YouTube's m4a container, in files it downloaded itself.
            val pinned = plan.copy(args = plan.args + listOf("--fixup", "force"))
            val moves = files.zip(temporaryFiles(tempDir, plan.outputDir, outputPath, streams).orEmpty())
            if (moves.isNotEmpty() && moveAll(moves)) return StreamHandover(pinned, moves, storage, null)

            val json = plan.infoJsonPath?.let(storage::readInfoJson)
                ?.let { MediaStreams.withFiles(it, streams.map { stream -> stream.formatId }.zip(files).toMap()) }
                ?: error("The saved lookup is gone")
            val path = storage.saveInfoJson("$taskId#files", json)
            return StreamHandover(pinned.copy(args = pinned.args + "--enable-file-urls", infoJsonPath = path), emptyList(), storage, path)
        }

        /** Where yt-dlp looks for each stream: `name.f137.mp4` before merging, `name.mp4` for a single one. */
        internal fun temporaryFiles(tempDir: File, outputDir: String, outputPath: String?, streams: List<MediaStream>): List<File>? {
            val relative = outputPath?.removePrefix("$outputDir/")?.takeIf { it != outputPath && it.isNotEmpty() } ?: return null
            val name = relative.substringBeforeLast('.')
            return streams.map { File(tempDir, if (streams.size > 1) "$name.f${it.formatId}.${it.ext}" else "$name.${it.ext}") }
        }

        private fun moveAll(moves: List<Pair<File, File>>): Boolean {
            val done = moves.takeWhile { (from, to) ->
                to.parentFile?.mkdirs()
                from.renameTo(to)
            }
            if (done.size == moves.size) return true
            done.forEach { (from, to) -> to.renameTo(from) }
            return false
        }
    }
}
