package com.whale.app.core.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

private const val BUFFER_SIZE = 8 * 1024

class DocumentTooLargeException : IOException("The document is too large")

/** The text of a document the user picked. */
suspend fun Context.readDocument(uri: Uri, maxBytes: Int = Int.MAX_VALUE): Result<String> = withContext(Dispatchers.IO) {
    documentResult {
        val stream = contentResolver.openInputStream(uri) ?: throw IOException("Could not open $uri")
        stream.use { input ->
            val text = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (text.size() > maxBytes - read) throw DocumentTooLargeException()
                text.write(buffer, 0, read)
            }
            text.toString(Charsets.UTF_8.name())
        }
    }
}

/** Replaces the content of a document the user picked. */
suspend fun Context.writeDocument(uri: Uri, text: String): Result<Unit> = withContext(Dispatchers.IO) {
    documentResult {
        val stream = contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Could not open $uri")
        stream.use { it.write(text.toByteArray()) }
    }
}

/** The file name of a document, or [default] when its provider does not tell. */
fun Context.documentName(uri: Uri, default: String): String =
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: default

/** Providers are other apps: besides I/O errors they may refuse access or reject the address. */
private inline fun <T> documentResult(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: IOException) {
    Result.failure(e)
} catch (e: SecurityException) {
    Result.failure(e)
} catch (e: IllegalArgumentException) {
    Result.failure(e)
}
