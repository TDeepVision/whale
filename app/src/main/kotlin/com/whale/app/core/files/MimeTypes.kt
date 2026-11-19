package com.whale.app.core.files

import android.webkit.MimeTypeMap
import java.io.File

object MimeTypes {
    private val SIDE_FILE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "srt", "vtt", "ass", "lrc")

    /** False for thumbnails and subtitle files that accompany a download. */
    fun isMediaFile(file: File): Boolean = file.extension.lowercase() !in SIDE_FILE_EXTENSIONS

    fun fromExtension(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mkv" -> "video/x-matroska"
            "opus" -> "audio/ogg"
            "m4a" -> "audio/mp4"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }
}
