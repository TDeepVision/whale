package com.whale.app.ui.feature.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.R
import com.whale.app.core.device.NetworkMonitor
import com.whale.app.core.download.DownloadManager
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
import java.io.IOException
import javax.inject.Inject

data class SettingsUiState(
    val download: DownloadSettings = DownloadSettings(),
    val app: AppSettings = AppSettings(),
    val ytDlpVersion: String? = null,
    val isUpdating: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val client: YtDlpClient,
    private val updater: YtDlpUpdater,
    private val storage: DownloadStorage,
    private val downloads: DownloadManager,
    network: NetworkMonitor,
) : ViewModel() {
    private val version = MutableStateFlow<String?>(null)
    private val isUpdating = MutableStateFlow(false)

    val isMetered: Boolean = network.isMetered()

    // Starts from the stored values, so switches do not animate from the defaults when a page opens.
    val uiState: StateFlow<SettingsUiState> = combine(repository.settings, version, isUpdating) { stored, version, updating ->
        SettingsUiState(stored.download, stored.app, version, updating)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        repository.latest.let { SettingsUiState(it.download, it.app) },
    )

    init {
        viewModelScope.launch { client.initialize().onSuccess { version.value = client.version() } }
    }

    fun updateDownload(transform: (DownloadSettings) -> DownloadSettings) {
        viewModelScope.launch { repository.updateDownloadSettings(transform) }
    }

    fun updateApp(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.updateAppSettings(transform) }
    }

    /** Updates yt-dlp and reports the message to show. */
    fun updateYtDlp(onDone: (messageRes: Int) -> Unit) {
        if (!isUpdating.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            val result = updater.updateNow()
            version.update { client.version() ?: it }
            isUpdating.value = false
            onDone(
                when (result.getOrNull()) {
                    is YtDlpUpdateResult.Updated -> R.string.ytdlp_updated
                    YtDlpUpdateResult.AlreadyUpToDate -> R.string.ytdlp_up_to_date
                    null -> R.string.ytdlp_update_failed
                },
            )
        }
    }

    /** Content of the yt-dlp download archive; a missing file reads as empty. */
    suspend fun readArchive(): String = withContext(Dispatchers.IO) { storage.readArchive().orEmpty() }

    fun saveArchive(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                storage.writeArchive(text)
            } catch (e: IOException) {
                Log.w("SettingsViewModel", "Could not save the download archive", e)
            }
        }
    }

    /** Deletes temporary files of finished tasks and reports the count. */
    fun clearTempFiles(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val inUse = downloads.tasks.value.filterNot { it.state.isFinished }.map { it.id }.toSet()
            onDone(withContext(Dispatchers.IO) { storage.clearTempFiles(inUse) })
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
