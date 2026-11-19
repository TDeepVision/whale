package com.whale.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        DownloadedVideoEntity::class,
        CommandTemplateEntity::class,
        CookieProfileEntity::class,
        OptionShortcutEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class WhaleDatabase : RoomDatabase() {
    abstract fun downloadHistoryDao(): DownloadHistoryDao
    abstract fun commandTemplateDao(): CommandTemplateDao
    abstract fun cookieProfileDao(): CookieProfileDao
    abstract fun optionShortcutDao(): OptionShortcutDao
}
