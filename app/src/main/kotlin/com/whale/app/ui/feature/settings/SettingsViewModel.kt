package com.whale.app.ui.feature.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadStorage
import com.whale.app.core.ytdlp.YtDlpClient
import com.whale.app.core.ytdlp.YtDlpUpdateResult
import com.whale.app.core.ytdlp.YtDlpUpdater
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Running : UpdateStatus
    data class Updated(val version: String?) : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

data class SettingsUiState(
    val download: DownloadSettings = DownloadSettings(),
    val app: AppSettings = AppSettings(),
    val ytDlpVersion: String? = null,
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val client: YtDlpClient,
    private val updater: YtDlpUpdater,
    private val storage: DownloadStorage,
    private val downloads: DownloadManager,
) : ViewModel() {

    private val extra = MutableStateFlow(ExtraState())

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.downloadSettings, repository.appSettings, extra,
    ) { download, app, extra ->
        SettingsUiState(download, app, extra.version, extra.status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState())

    init {
        viewModelScope.launch {
            client.initialize().onSuccess { extra.update { it.copy(version = client.version()) } }
        }
    }

    fun updateDownload(transform: (DownloadSettings) -> DownloadSettings) {
        viewModelScope.launch { repository.updateDownloadSettings(transform) }
    }

    fun updateApp(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.updateAppSettings(transform) }
    }

    fun updateYtDlp() {
        if (extra.value.status == UpdateStatus.Running) return
        extra.update { it.copy(status = UpdateStatus.Running) }
        viewModelScope.launch {
            val status = updater.updateNow().fold(
                onSuccess = { result ->
                    when (result) {
                        is YtDlpUpdateResult.Updated -> UpdateStatus.Updated(result.version)
                        YtDlpUpdateResult.AlreadyUpToDate -> UpdateStatus.UpToDate
                    }
                },
                onFailure = { UpdateStatus.Failed(it.message.orEmpty().lineSequence().firstOrNull { l -> l.isNotBlank() }.orEmpty()) },
            )
            extra.update { it.copy(status = status, version = client.version() ?: it.version) }
        }
    }

    /** Content of the yt-dlp download archive; a missing file reads as empty. */
    suspend fun readArchive(): String = withContext(Dispatchers.IO) { storage.readArchive().orEmpty() }

    /** Deletes temporary files of finished tasks and reports the count on the main thread. */
    fun clearTempFiles(onDone: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val active = downloads.tasks.value
                .filter { it.state.isActive || it.state is DownloadState.Paused }
                .map { it.id }
                .toSet()
            val count = storage.clearTempFiles(active)
            withContext(Dispatchers.Main) { onDone(count) }
        }
    }

    fun saveArchive(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                File(storage.environment(ARCHIVE_TASK_ID, false).archiveFile).writeText(text)
            }.onFailure { Log.w(TAG, "Could not save the download archive", it) }
        }
    }

    private data class ExtraState(val version: String? = null, val status: UpdateStatus = UpdateStatus.Idle)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val ARCHIVE_TASK_ID = "settings"
        const val TAG = "SettingsViewModel"
    }
}
