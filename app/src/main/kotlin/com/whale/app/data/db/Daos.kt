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
    /** Skips rows whose file path is already listed. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<DownloadedVideoEntity>)

    @Query("SELECT * FROM downloaded_video ORDER BY id DESC")
    fun observeAll(): Flow<List<DownloadedVideoEntity>>

    @Query("SELECT * FROM downloaded_video ORDER BY id DESC")
    suspend fun getAll(): List<DownloadedVideoEntity>

    @Query("DELETE FROM downloaded_video WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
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

    @Query("DELETE FROM command_template WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface CookieProfileDao {
    @Query("SELECT * FROM cookie_profile ORDER BY id")
    fun observeAll(): Flow<List<CookieProfileEntity>>

    @Query("UPDATE cookie_profile SET content = ''")
    suspend fun clearContents()

    @Insert
    suspend fun insert(profile: CookieProfileEntity): Long

    @Update
    suspend fun update(profile: CookieProfileEntity)

    @Delete
    suspend fun delete(profile: CookieProfileEntity)
}
