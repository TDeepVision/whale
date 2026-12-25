package com.whale.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.whale.app.BuildConfig
import com.whale.app.core.device.AndroidDeviceCapabilities
import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.download.DownloadStorage
import com.whale.app.core.download.OutputExporter
import com.whale.app.core.ytdlp.YoutubeDlAndroidClient
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.data.db.WhaleDatabase
import com.whale.app.data.storage.AndroidDownloadStorage
import com.whale.app.data.storage.MediaStoreOutputExporter
import com.whale.rust.DownloadEngine
import com.whale.rust.DownloadEngineInterface
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** The implementations behind the interfaces that unit tests replace with fakes; the classes are singletons themselves. */
@Module
@InstallIn(SingletonComponent::class)
interface BindingsModule {
    @Binds
    fun ytDlpClient(impl: YoutubeDlAndroidClient): YtDlpClient

    @Binds
    fun downloadStorage(impl: AndroidDownloadStorage): DownloadStorage

    @Binds
    fun outputExporter(impl: MediaStoreOutputExporter): OutputExporter

    @Binds
    fun deviceCapabilities(impl: AndroidDeviceCapabilities): DeviceCapabilities
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    /** An unreadable file falls back to the defaults; without the handler the app could never start again. */
    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) {
            context.preferencesDataStoreFile("settings")
        }

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): WhaleDatabase =
        Room.databaseBuilder(context, WhaleDatabase::class.java, "whale.db").build()

    @Provides
    @Singleton
    fun httpClient(): OkHttpClient = OkHttpClient.Builder().callTimeout(HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS).build()

    @Provides
    fun historyDao(db: WhaleDatabase) = db.downloadHistoryDao()

    @Provides
    fun commandTemplateDao(db: WhaleDatabase) = db.commandTemplateDao()

    @Provides
    fun cookieProfileDao(db: WhaleDatabase) = db.cookieProfileDao()

    /**
     * Consumers inject `dagger.Lazy<DownloadEngineInterface>` so the native library is loaded on first use rather than
     * at app start; `filesDir/rust_core` sits outside every folder `cleanupAll()` deletes.
     */
    @Provides
    @Singleton
    fun downloadEngine(@ApplicationContext context: Context): DownloadEngineInterface =
        DownloadEngine(File(context.filesDir, "rust_core").path, "whale/${BuildConfig.VERSION_NAME}")

    /** For a whole request, from connecting to the last byte. */
    private const val HTTP_TIMEOUT_SECONDS = 15L
}
