package com.whale.app.data.storage

import android.net.Uri
import android.provider.DocumentsContract

/** Human-readable path for a folder picked with the Storage Access Framework. */
fun displayPath(treeUri: String, default: String): String {
    if (treeUri.isEmpty()) return "/storage/emulated/0/$default"
    val uri = Uri.parse(treeUri)
    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
    if (docId.isNullOrEmpty() || !docId.contains(':')) return uri.lastPathSegment.orEmpty()
    return documentIdToPath(docId)
}

internal fun documentIdToPath(docId: String): String {
    val separator = docId.indexOf(':')
    if (separator < 0) return docId
    val volume = docId.substring(0, separator)
    val path = docId.substring(separator + 1)
    return if (volume == "primary") "/storage/emulated/0/$path" else "/storage/$volume/$path"
}
