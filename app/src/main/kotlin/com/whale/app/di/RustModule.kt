package com.whale.app.di

import android.content.Context
import com.whale.app.BuildConfig
import com.whale.rust.DownloadEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * Consumers inject `dagger.Lazy<DownloadEngine>` so the native library is loaded on first use rather than at app start;
 * `filesDir/rust_core` sits outside every folder `cleanupAll()` deletes.
 */
@Module
@InstallIn(SingletonComponent::class)
object RustModule {
    @Provides
    @Singleton
    fun provideDownloadEngine(@ApplicationContext context: Context): DownloadEngine =
        DownloadEngine(File(context.filesDir, "rust_core").path, "whale/${BuildConfig.VERSION_NAME}")
}
