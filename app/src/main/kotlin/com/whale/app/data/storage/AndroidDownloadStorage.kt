package com.whale.app.data.storage

import android.content.Context
import com.whale.app.core.download.DownloadStorage
import com.whale.app.core.ytdlp.DownloadEnvironment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidDownloadStorage @Inject constructor(
    @ApplicationContext private val context: Context,
) : DownloadStorage {

    private val externalFiles: File get() = context.getExternalFilesDir(null) ?: context.filesDir
    private val stagingRoot: File get() = File(externalFiles, "staging").ensureDir()
    private val directRoot: File get() = File(externalFiles, "rust_dl")
    /** Internal and never backed up: a lookup can hold cookies of the site. */
    private val resumeRoot: File get() = File(context.noBackupFilesDir, "resume")
    private val tempRoot: File get() = File(externalFiles, "tmp")
    private val infoDir: File get() = File(context.cacheDir, "info-json").ensureDir()
    private val cacheRoot: File get() = File(context.cacheDir, "ytdlp")
    private val cookiesFile: File get() = File(context.filesDir, "cookies.txt")
    private val archiveFile: File get() = File(context.filesDir, "download_archive.txt")

    override fun environment(taskId: String, av1HardwareDecoding: Boolean) = DownloadEnvironment(
        stagingDir = stagingDir(taskId).absolutePath,
        tempDir = File(tempRoot, taskId).ensureDir().absolutePath,
        cacheDir = cacheRoot.ensureDir().absolutePath,
        cookiesFile = cookiesFile.absolutePath,
        archiveFile = archiveFile.absolutePath,
        configFile = configFile(taskId).absolutePath,
        av1HardwareDecoding = av1HardwareDecoding,
    )

    override fun readArchive(): String? = archiveFile.takeIf { it.isFile }?.readText()

    override fun writeArchive(content: String) = archiveFile.writeText(content)

    override fun writeConfigFile(taskId: String, content: String) {
        configFile(taskId).writeText(content)
    }

    override fun saveInfoJson(key: String, json: String): String {
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        val file = File(infoDir, "$name.json")
        file.writeText(json)
        return file.absolutePath
    }

    override fun readInfoJson(path: String): String? =
        File(path).takeIf { it.parentFile == infoDir && it.isFile }?.readText()

    override fun deleteInfoJson(path: String) {
        File(path).takeIf { it.parentFile == infoDir }?.delete()
    }

    override fun stagingDir(taskId: String): File = File(stagingRoot, taskId).ensureDir()

    override fun directDir(taskId: String): File = File(directRoot, taskId).ensureDir()

    override fun deleteDirectDir(taskId: String) {
        File(directRoot, taskId).deleteRecursively()
        File(resumeRoot, taskId).deleteRecursively()
    }

    override fun saveResume(taskId: String, request: String, infoJson: String) {
        val dir = File(resumeRoot, taskId).ensureDir()
        File(dir, "info.json").writeText(infoJson)
        File(dir, "request.json").writeText(request)
    }

    override fun readResume(taskId: String): Pair<String, String>? = runCatching {
        val dir = File(resumeRoot, taskId)
        File(dir, "request.json").readText() to File(dir, "info.json").readText()
    }.getOrNull()

    override fun directDirIds(): Set<String> =
        directRoot.listFiles { f -> f.isDirectory }?.map { it.name }?.toSet().orEmpty()

    override fun usableBytes(dir: File): Long = dir.usableSpace

    override fun cleanupAll() {
        stagingRoot.deleteRecursively()
        tempRoot.deleteRecursively()
        infoDir.deleteRecursively()
        context.cacheDir.listFiles { f -> f.name.startsWith("config_") }?.forEach { it.delete() }
    }

    override fun cleanup(taskId: String) {
        File(stagingRoot, taskId).deleteRecursively()
        File(tempRoot, taskId).deleteRecursively()
        configFile(taskId).delete()
    }

    override fun clearTempFiles(activeTaskIds: Set<String>): Int = deleteExcept(
        listOf(
            stagingRoot,
            tempRoot,
            directRoot,
            resumeRoot,
            infoDir,
            cacheRoot,
        ),
        activeTaskIds,
    )

    private fun configFile(taskId: String) = File(context.cacheDir, "config_$taskId.conf")

    private fun File.ensureDir(): File = also { it.mkdirs() }
}

/** Deletes every regular file under [roots] except children named after (or prefixed by) an id in [keep]. */
internal fun deleteExcept(roots: List<File>, keep: Set<String>): Int {
    var deleted = 0

    fun File.deleteCounting() {
        if (isFile) {
            if (delete()) deleted++
            return
        }
        listFiles().orEmpty().forEach { it.deleteCounting() }
        delete()
    }

    roots.forEach { root ->
        root.listFiles().orEmpty().forEach { child ->
            if (child.name !in keep && keep.none { child.name.startsWith(it) }) child.deleteCounting()
        }
    }
    return deleted
}
