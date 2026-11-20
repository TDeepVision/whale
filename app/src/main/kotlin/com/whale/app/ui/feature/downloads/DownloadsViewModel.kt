package com.whale.app.ui.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.core.files.FileOperations
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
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
import javax.inject.Inject

data class DownloadsUiState(
    val filters: HistoryFilters = HistoryFilters(),
    val searchOpen: Boolean = false,
    /** The history after the type, platform and search filters. */
    val items: List<DownloadedVideoEntity> = emptyList(),
    /** Platform chips, most used first. */
    val platforms: List<String> = emptyList(),
    /** Size, existence and type of the files, filled in as they are read. */
    val files: Map<Long, StoredFile> = emptyMap(),
    /** True when the history is empty regardless of the filters. */
    val isHistoryEmpty: Boolean = true,
    val selectedIds: Set<Long> = emptySet(),
) {
    val isSelecting: Boolean get() = selectedIds.isNotEmpty()
    val selectionLevel: SelectionLevel get() = SelectionState(selectedIds).levelFor(items.map { it.id })
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val history: DownloadHistoryDao,
    private val fileOps: FileOperations,
) : ViewModel() {

    private val filters = MutableStateFlow(HistoryFilters())
    private val searchOpen = MutableStateFlow(false)
    private val selection = MutableStateFlow(SelectionState())
    private val stored = MutableStateFlow<Map<Long, StoredFile>>(emptyMap())

    val uiState: StateFlow<DownloadsUiState> = combine(history.observeAll(), filters, searchOpen, selection, stored) { all, f, search, selected, files ->
        DownloadsUiState(
            filters = f,
            searchOpen = search,
            items = HistoryFilter.apply(all, files, f),
            platforms = HistoryFilter.platforms(all),
            files = files,
            isHistoryEmpty = all.isEmpty(),
            selectedIds = selected.retainOnly(all.map { it.id }).ids,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DownloadsUiState())

    init {
        // Read file details for new history rows as they appear (needed for the type chips and sizes).
        viewModelScope.launch {
            history.observeAll().collect { all -> loadDetails(all, onlyMissing = true) }
        }
    }

    /** Re-reads every file, so files deleted or moved outside the app show as unavailable. */
    fun refreshFiles() {
        viewModelScope.launch { loadDetails(history.getAll(), onlyMissing = false) }
    }

    private suspend fun loadDetails(all: List<DownloadedVideoEntity>, onlyMissing: Boolean) {
        val known = stored.value.keys
        val targets = if (onlyMissing) all.filter { it.id !in known } else all
        if (targets.isEmpty()) return
        val loaded = withContext(Dispatchers.IO) {
            targets.associate { item ->
                val details = fileOps.details(item.filePath)
                item.id to StoredFile(details.exists, details.sizeBytes, details.mimeType)
            }
        }
        stored.update { it + loaded }
    }

    // ---- filters and search --------------------------------------------------------------------

    fun toggleAudio() = filters.update { it.copy(audio = !it.audio) }

    fun toggleVideo() = filters.update { it.copy(video = !it.video) }

    /** Selects a platform chip; selecting the same chip again clears it. */
    fun togglePlatform(platform: String) = filters.update { it.copy(platform = if (it.platform == platform) null else platform) }

    fun onQueryChange(value: String) = filters.update { it.copy(query = value) }

    fun openSearch() = searchOpen.update { true }

    /** Closes the search field and clears the search text. */
    fun closeSearch() {
        searchOpen.update { false }
        filters.update { it.copy(query = "") }
    }

    // ---- multi-selection -----------------------------------------------------------------------

    fun toggleSelected(id: Long) = selection.update { it.toggle(id) }

    fun toggleSelectAll() {
        val visible = uiState.value.items.map { it.id }
        selection.update { it.toggleAll(visible) }
    }

    fun clearSelection() = selection.update { SelectionState() }

    /** Removes the selected entries; with [deleteFiles] their files are deleted from storage too. */
    fun deleteSelected(deleteFiles: Boolean) {
        val ids = uiState.value.selectedIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            if (deleteFiles) {
                val paths = history.getAll().filter { it.id in ids }.map { it.filePath }
                withContext(Dispatchers.IO) { paths.forEach(fileOps::delete) }
            }
            history.deleteByIds(ids.toList())
            selection.update { SelectionState() }
        }
    }

    // ---- single items --------------------------------------------------------------------------

    /** Removes the entry; with [deleteFile] the downloaded file is deleted from storage too. */
    fun delete(item: DownloadedVideoEntity, deleteFile: Boolean) {
        viewModelScope.launch {
            if (deleteFile) withContext(Dispatchers.IO) { fileOps.delete(item.filePath) }
            history.deleteById(item.id)
        }
    }

    // ---- export / import -----------------------------------------------------------------------

    suspend fun exportHistory(type: BackupType): String = HistoryBackup.encode(history.getAll(), type)

    /** Adds the backup's entries that are not already in the history; reports how many were added, or null for a bad file. */
    fun importHistory(text: String, onResult: (Int?) -> Unit) {
        viewModelScope.launch {
            val items = try {
                HistoryBackup.decode(text)
            } catch (_: IllegalArgumentException) {
                onResult(null)
                return@launch
            }
            val before = history.getAll().size
            history.insertAll(items)
            onResult(history.getAll().size - before)
        }
    }

    suspend fun mimeType(item: DownloadedVideoEntity): String =
        withContext(Dispatchers.IO) { fileOps.mimeType(item.filePath) }

    suspend fun fileExists(item: DownloadedVideoEntity): Boolean =
        withContext(Dispatchers.IO) { fileOps.exists(item.filePath) }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
