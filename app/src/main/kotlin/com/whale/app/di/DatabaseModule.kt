package com.whale.app.di

import android.content.Context
import androidx.room.Room
import com.whale.app.data.db.CommandTemplateDao
import com.whale.app.data.db.CookieProfileDao
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.OptionShortcutDao
import com.whale.app.data.db.WhaleDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): WhaleDatabase =
        Room.databaseBuilder(context, WhaleDatabase::class.java, "whale.db").build()

    @Provides
    fun provideDownloadHistoryDao(db: WhaleDatabase): DownloadHistoryDao = db.downloadHistoryDao()

    @Provides
    fun provideCommandTemplateDao(db: WhaleDatabase): CommandTemplateDao = db.commandTemplateDao()

    @Provides
    fun provideCookieProfileDao(db: WhaleDatabase): CookieProfileDao = db.cookieProfileDao()

    @Provides
    fun provideOptionShortcutDao(db: WhaleDatabase): OptionShortcutDao = db.optionShortcutDao()
}
