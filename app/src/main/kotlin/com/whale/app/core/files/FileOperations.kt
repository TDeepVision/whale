package com.whale.app.core.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Checks and deletes downloaded files, whether they are `content://` URIs or plain paths. */
@Singleton
class FileOperations @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun exists(location: String): Boolean =
        if (location.isContentUri()) {
            runCatching { context.contentResolver.openFileDescriptor(Uri.parse(location), "r")?.use { true } ?: false }
                .getOrDefault(false)
        } else {
            File(location).exists()
        }

    /** Existence, size and type of a stored file, read in one pass. */
    fun details(location: String): StoredFileDetails {
        val mime = mimeType(location)
        if (!location.isContentUri()) {
            val file = File(location)
            return StoredFileDetails(file.exists(), file.takeIf { it.exists() }?.length(), mime)
        }
        return runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(location), "r")?.use { StoredFileDetails(true, it.statSize.takeIf { size -> size >= 0 }, mime) }
        }.getOrNull() ?: StoredFileDetails(false, null, mime)
    }

    /** The real MIME type of a stored file, so the right apps are offered to open it. */
    fun mimeType(location: String): String {
        if (location.isContentUri()) {
            runCatching { context.contentResolver.getType(Uri.parse(location)) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return MimeTypes.fromExtension(location.substringAfterLast('/').substringBefore('?'))
    }

    /** Returns true when the file is gone afterwards (including when it was already missing). */
    fun delete(location: String): Boolean {
        if (!location.isContentUri()) return File(location).let { !it.exists() || it.delete() }
        val uri = Uri.parse(location)
        return runCatching {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else {
                context.contentResolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false) || !exists(location)
    }

    private fun String.isContentUri() = startsWith("content://")
}

data class StoredFileDetails(val exists: Boolean, val sizeBytes: Long?, val mimeType: String)
