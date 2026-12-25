package com.whale.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** One finished download. `filePath` is unique so the same file is never listed twice. */
@Entity(tableName = "downloaded_video", indices = [Index(value = ["filePath"], unique = true)])
@Serializable
data class DownloadedVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String,
    val url: String,
    val thumbnailUrl: String,
    val filePath: String,
    val extractor: String = "Unknown",
)

@Entity(tableName = "command_template")
@Serializable
data class CommandTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val template: String,
)

@Entity(tableName = "cookie_profile")
@Serializable
data class CookieProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val content: String,
)

/** Not used yet; the table is part of the installed database, so removing it needs a migration. */
@Entity(tableName = "option_shortcut")
@Serializable
data class OptionShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val option: String,
)
