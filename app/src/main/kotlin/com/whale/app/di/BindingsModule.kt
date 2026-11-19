package com.whale.app.di

import com.whale.app.core.device.AndroidDeviceCapabilities
import com.whale.app.core.device.AndroidNetworkMonitor
import com.whale.app.core.device.DeviceCapabilities
import com.whale.app.core.device.NetworkMonitor
import com.whale.app.core.download.DownloadStorage
import com.whale.app.core.download.OutputExporter
import com.whale.app.core.ytdlp.YoutubeDlAndroidClient
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.data.storage.AndroidDownloadStorage
import com.whale.app.data.storage.MediaStoreOutputExporter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    @Singleton
    abstract fun bindYtDlpClient(impl: YoutubeDlAndroidClient): YtDlpClient

    @Binds
    @Singleton
    abstract fun bindDownloadStorage(impl: AndroidDownloadStorage): DownloadStorage

    @Binds
    @Singleton
    abstract fun bindOutputExporter(impl: MediaStoreOutputExporter): OutputExporter

    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(impl: AndroidNetworkMonitor): NetworkMonitor

    @Binds
    @Singleton
    abstract fun bindDeviceCapabilities(impl: AndroidDeviceCapabilities): DeviceCapabilities
}

