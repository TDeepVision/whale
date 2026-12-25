package com.whale.app.ui.feature.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadTask
import com.whale.app.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val manager: DownloadManager,
    repository: SettingsRepository,
) : ViewModel() {
    val tasks: StateFlow<List<DownloadTask>> = manager.tasks
        .map { list -> list.sortedByDescending { it.createdAtMillis } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), manager.tasks.value.sortedByDescending { it.createdAtMillis })

    val showThumbnail: StateFlow<Boolean> = repository.appSettings
        .map { !it.disablePreview }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), !repository.latest.app.disablePreview)

    fun cancel(taskId: String) = manager.cancel(taskId)
    fun pause(taskId: String) = manager.pause(taskId)
    fun retry(taskId: String) = manager.retry(taskId)
    fun remove(taskId: String) = manager.remove(taskId)
    fun clearFinished() = manager.clearFinished()
}
