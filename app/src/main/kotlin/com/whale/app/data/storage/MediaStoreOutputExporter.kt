package com.whale.app.data.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.FileUtils
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.whale.app.core.download.ExportedFile
import com.whale.app.core.download.OutputExporter
import com.whale.app.core.files.MimeTypes
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.components.copy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Exports to the public Downloads collection through MediaStore, or to a user-picked folder
 * (Storage Access Framework tree). No broad storage permission is needed for either.
 */
@Singleton
class MediaStoreOutputExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : OutputExporter {

    private val resolver: ContentResolver get() = context.contentResolver

    override suspend fun export(
        stagingDir: File,
        isAudio: Boolean,
        settings: DownloadSettings,
    ): Result<List<ExportedFile>> = withContext(io) {
        runCatching {
            val files = stagingDir.walkTopDown().filter { it.isFile }.toList()
            // Private mode keeps files inside the app (hidden from the gallery); they are also kept out of the history.
            if (settings.privateDirectory || settings.privateMode) return@runCatching moveToPrivate(stagingDir, files)
            val treeUri = when {
                settings.sdCardEnabled && settings.sdCardUri.isNotEmpty() -> settings.sdCardUri
                isAudio -> settings.audioFolderUri
                else -> settings.videoFolderUri
            }
            val tree = treeUri.takeIf { it.isNotEmpty() }?.let(::writableTree)

            files.map { file ->
                val relativeDir = file.parentFile?.relativeTo(stagingDir)?.path.orEmpty().replace('\\', '/')
                val mime = MimeTypes.fromExtension(file.name)
                val exported = if (tree != null) {
                    copyToTree(tree, relativeDir, file, mime)
                } else {
                    copyToDownloads(relativeDir, isAudio, file, mime)
                }
                file.delete()
                exported
            }
        }
    }

    private fun writableTree(treeUri: String): DocumentFile =
        DocumentFile.fromTreeUri(context, Uri.parse(treeUri))?.takeIf { it.canWrite() }
            ?: throw IOException("The chosen download folder is not available. Pick it again in settings.")

    /** "Private mode": files stay inside the app's own storage and are hidden from the gallery. */
    private fun moveToPrivate(stagingDir: File, files: List<File>): List<ExportedFile> {
        val root = File(context.getExternalFilesDir(null) ?: context.filesDir, "private").apply {
            mkdirs()
            File(this, ".nomedia").createNewFile()
        }
        return files.map { file ->
            val target = uniqueFile(File(root, file.relativeTo(stagingDir).path))
            target.parentFile?.mkdirs()
            // Both folders are on the same volume, so a rename is instant whatever the size.
            if (!file.renameTo(target)) {
                file.copyTo(target)
                file.delete()
            }
            ExportedFile(target.name, target.absolutePath, MimeTypes.fromExtension(target.name), MimeTypes.isMediaFile(target))
        }
    }

    private fun uniqueFile(file: File): File {
        val extension = if (file.extension.isEmpty()) "" else ".${file.extension}"
        return generateSequence(1) { it + 1 }
            .map { File(file.parentFile, "${file.nameWithoutExtension} ($it)$extension") }
            .let { sequenceOf(file) + it }
            .first { !it.exists() }
    }

    private fun copyToDownloads(relativeDir: String, isAudio: Boolean, file: File, mime: String): ExportedFile {
        val path = buildString {
            append(DOWNLOADS_ROOT)
            if (isAudio) append("/Audio")
            if (relativeDir.isNotEmpty()) append("/").append(relativeDir)
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, path)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create ${file.name} in Downloads")
        writeOrUndo(file, uri, undo = { resolver.delete(uri, null, null) })
        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        return ExportedFile(file.name, uri.toString(), mime, MimeTypes.isMediaFile(file))
    }

    private fun copyToTree(root: DocumentFile, relativeDir: String, file: File, mime: String): ExportedFile {
        var dir = root
        relativeDir.split('/').filter { it.isNotEmpty() }.forEach { name ->
            dir = dir.findFile(name)?.takeIf { it.isDirectory }
                ?: dir.createDirectory(name)
                ?: throw IOException("Could not create folder $name")
        }
        val target = dir.createFile(mime, file.name)
            ?: throw IOException("Could not create ${file.name}")
        writeOrUndo(file, target.uri, undo = { target.delete() })
        return ExportedFile(target.name ?: file.name, target.uri.toString(), mime, MimeTypes.isMediaFile(file))
    }

    /** Copies [file] to [uri]; when that fails, [undo] removes the unfinished copy. */
    private fun writeOrUndo(file: File, uri: Uri, undo: () -> Unit) {
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("Could not open ${file.name} for writing")
            // The kernel copies between the two files, without passing gigabytes through small app buffers.
            output.use { out -> file.inputStream().use { FileUtils.copy(it, out) } }
        } catch (e: Exception) {
            undo()
            throw e
        }
    }

    companion object {
        const val DOWNLOADS_ROOT = "Download/Whale"
    }
}
