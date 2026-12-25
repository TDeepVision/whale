package com.whale.app.ui.feature.downloads

import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.ui.components.copy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What an export writes: the whole history (re-importable) or just the links. */
enum class BackupType { FullBackup, UrlList }

object HistoryBackup {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun encode(items: List<DownloadedVideoEntity>, type: BackupType): String = when (type) {
        BackupType.FullBackup -> json.encodeToString(items)
        BackupType.UrlList -> items.map { it.url }.distinct().joinToString("\n")
    }

    /** Reads a full backup; ids are reset so the database assigns new ones. Throws IllegalArgumentException on anything else. */
    fun decode(text: String): List<DownloadedVideoEntity> =
        try {
            json.decodeFromString<List<DownloadedVideoEntity>>(text).map { it.copy(id = 0) }
        } catch (e: SerializationException) {
            throw IllegalArgumentException("Not a whale history backup", e)
        }
}
