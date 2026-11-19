package com.whale.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadHistoryDao {
    /** Returns the new row id, or -1 when a row with the same file path already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: DownloadedVideoEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<DownloadedVideoEntity>)

    @Query("SELECT * FROM downloaded_video ORDER BY id DESC")
    fun observeAll(): Flow<List<DownloadedVideoEntity>>

    @Query("SELECT * FROM downloaded_video ORDER BY id DESC")
    suspend fun getAll(): List<DownloadedVideoEntity>

    @Query("SELECT * FROM downloaded_video WHERE filePath = :path")
    suspend fun getByPath(path: String): DownloadedVideoEntity?

    @Query("DELETE FROM downloaded_video WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloaded_video WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM downloaded_video WHERE filePath = :path")
    suspend fun deleteByPath(path: String)
}

@Dao
interface CommandTemplateDao {
    @Query("SELECT * FROM command_template ORDER BY id")
    fun observeAll(): Flow<List<CommandTemplateEntity>>

    @Query("SELECT * FROM command_template ORDER BY id")
    suspend fun getAll(): List<CommandTemplateEntity>

    @Query("SELECT * FROM command_template WHERE id = :id")
    suspend fun getById(id: Long): CommandTemplateEntity?

    @Insert
    suspend fun insert(template: CommandTemplateEntity): Long

    @Insert
    suspend fun insertAll(templates: List<CommandTemplateEntity>)

    @Update
    suspend fun update(template: CommandTemplateEntity)

    @Delete
    suspend fun delete(template: CommandTemplateEntity)

    @Query("DELETE FROM command_template WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface CookieProfileDao {
    @Query("SELECT * FROM cookie_profile ORDER BY id")
    fun observeAll(): Flow<List<CookieProfileEntity>>

    @Query("SELECT * FROM cookie_profile WHERE id = :id")
    suspend fun getById(id: Long): CookieProfileEntity?

    @Insert
    suspend fun insert(profile: CookieProfileEntity): Long

    @Update
    suspend fun update(profile: CookieProfileEntity)

    @Delete
    suspend fun delete(profile: CookieProfileEntity)
}

@Dao
interface OptionShortcutDao {
    @Query("SELECT * FROM option_shortcut ORDER BY id")
    fun observeAll(): Flow<List<OptionShortcutEntity>>

    @Query("SELECT * FROM option_shortcut ORDER BY id")
    suspend fun getAll(): List<OptionShortcutEntity>

    @Insert
    suspend fun insert(shortcut: OptionShortcutEntity): Long

    @Insert
    suspend fun insertAll(shortcuts: List<OptionShortcutEntity>)

    @Delete
    suspend fun delete(shortcut: OptionShortcutEntity)
}
