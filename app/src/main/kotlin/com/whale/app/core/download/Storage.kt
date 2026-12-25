package com.whale.app.core.download

import com.whale.app.core.ytdlp.DownloadEnvironment
import com.whale.app.domain.model.DownloadSettings
import java.io.File

/** A finished file the user can open. [location] is a `content://` URI or an absolute path. */
data class ExportedFile(
    val displayName: String,
    val location: String,
    val mimeType: String,
    /** True for the main media file; false for side files such as thumbnails and subtitles. */
    val isMedia: Boolean,
)

/** Where downloads are staged and which helper files they use. */
interface DownloadStorage {
    fun environment(taskId: String, av1HardwareDecoding: Boolean): DownloadEnvironment

    /** Current content of the download archive, or null if it does not exist. */
    fun readArchive(): String?

    fun writeArchive(content: String)

    fun writeConfigFile(taskId: String, content: String)

    /** Saves a lookup result so a later download can start from it. Returns the file path. */
    fun saveInfoJson(key: String, json: String): String

    /** A saved lookup result, or null when it is gone. */
    fun readInfoJson(path: String): String?

    fun deleteInfoJson(path: String)

    fun stagingDir(taskId: String): File

    /** Folder for a direct-link download: `rust_dl/<taskId>`, created if missing. Never deleted by [cleanup] or [cleanupAll]. */
    fun directDir(taskId: String): File

    /** Deletes the folder of a direct-link or stream download and its resume data; no error if they are missing. */
    fun deleteDirectDir(taskId: String)

    /** Task ids that have a direct-link folder under `rust_dl/` (empty if there is none). */
    fun directDirIds(): Set<String>

    /** Keeps what is needed to carry on with a stream download after an app restart: the [request] and its lookup. */
    fun saveResume(taskId: String, request: String, infoJson: String)

    /** The saved request and lookup, or null when there are none. */
    fun readResume(taskId: String): Pair<String, String>?

    /** Free bytes on the volume holding [dir]. */
    fun usableBytes(dir: File): Long

    /** Deletes every staging, temp and helper file. Used at app start, when no task can be running. */
    fun cleanupAll()

    /** Deletes the staging directory and any per-task helper files. */
    fun cleanup(taskId: String)

    /** Deletes temporary files except those of [activeTaskIds]; returns how many regular files were deleted. */
    fun clearTempFiles(activeTaskIds: Set<String>): Int
}

/** Moves finished files from the staging directory to their final, user-visible location. */
interface OutputExporter {
    suspend fun export(
        stagingDir: File,
        isAudio: Boolean,
        settings: DownloadSettings,
    ): Result<List<ExportedFile>>
}


