package com.whale.app.ui.feature.downloads

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.R
import com.whale.app.core.download.ExportedFile
import com.whale.app.core.files.FileOperations
import com.whale.app.core.files.readDocument
import com.whale.app.core.files.writeDocument
import com.whale.app.data.db.DownloadHistoryDao
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.ui.components.copy
import com.whale.app.ui.util.UiMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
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
    /** True until the history is read for the first time. */
    val isLoading: Boolean = false,
    /** True when the history is empty regardless of the filters. */
    val isHistoryEmpty: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
) {
    val isSelecting: Boolean get() = selectedIds.isNotEmpty()
    val selectionLevel: SelectionLevel get() = SelectionState(selectedIds).levelFor(items.map { it.id })
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val history: DownloadHistoryDao,
    private val fileOps: FileOperations,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val filters = MutableStateFlow(HistoryFilters())
    private val searchOpen = MutableStateFlow(false)
    private val selection = MutableStateFlow(SelectionState())
    private val stored = MutableStateFlow<Map<Long, StoredFile>>(emptyMap())
    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 1)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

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
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DownloadsUiState(isLoading = true))

    init {
        // Read file details for new history rows as they appear (needed for the type chips and sizes).
        viewModelScope.launch { history.observeAll().collect { all -> loadDetails(all.filter { it.id !in stored.value }) } }
    }

    /** Re-reads the known files, so files deleted or moved outside the app show as unavailable. */
    fun refreshFiles() {
        viewModelScope.launch { loadDetails(history.getAll().filter { it.id in stored.value }) }
    }

    private suspend fun loadDetails(items: List<DownloadedVideoEntity>) {
        if (items.isEmpty()) return
        val loaded = withContext(Dispatchers.IO) { items.associate { it.id to readFile(it) } }
        stored.update { it + loaded }
    }

    private fun readFile(item: DownloadedVideoEntity) = fileOps.details(item.filePath).let { StoredFile(it.exists, it.sizeBytes, it.mimeType) }

    // ---- filters and search --------------------------------------------------------------------

    fun toggleAudio() = filters.update { it.copy(audio = !it.audio) }

    fun toggleVideo() = filters.update { it.copy(video = !it.video) }

    /** Selects a platform chip; selecting the same chip again clears it. */
    fun togglePlatform(platform: String) = filters.update { it.copy(platform = if (it.platform == platform) null else platform) }

    fun onQueryChange(value: String) = filters.update { it.copy(query = value) }

    /** Closing the search also clears its text. */
    fun setSearchOpen(open: Boolean) {
        searchOpen.value = open
        if (!open) onQueryChange("")
    }

    // ---- selection and deletion ----------------------------------------------------------------

    fun toggleSelected(id: Long) = selection.update { it.toggle(id) }

    fun toggleSelectAll() = selection.update { it.toggleAll(uiState.value.items.map { item -> item.id }) }

    fun clearSelection() {
        selection.value = SelectionState()
    }

    /** Removes the entries [ids]; with [deleteFiles] their files are deleted from storage too. */
    fun delete(ids: Set<Long>, deleteFiles: Boolean) {
        viewModelScope.launch {
            if (deleteFiles) {
                val items = history.getAll().filter { it.id in ids }
                withContext(Dispatchers.IO) { items.forEach { fileOps.delete(it.filePath) } }
            }
            // SQLite on Android 10 and 11 allows 999 values in one statement.
            ids.chunked(MAX_IDS_PER_STATEMENT).forEach { history.deleteByIds(it) }
            clearSelection()
        }
    }

    // ---- files ---------------------------------------------------------------------------------

    /** The file to open for [item], or null when it is gone. */
    suspend fun fileOf(item: DownloadedVideoEntity): ExportedFile? {
        val file = withContext(Dispatchers.IO) { readFile(item) }
        stored.update { it + (item.id to file) }
        return if (file.exists) ExportedFile(item.title, item.filePath, file.mimeType, isMedia = true) else null
    }

    /** Writes the whole history to the document [uri]. */
    fun export(uri: Uri, type: BackupType) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.Default) { HistoryBackup.encode(history.getAll(), type) }
            val saved = context.writeDocument(uri, text).isSuccess
            _messages.emit(UiMessage(if (saved) R.string.export_done else R.string.export_failed))
        }
    }

    /** Adds the entries of the backup [uri] that are not in the history yet. */
    fun import(uri: Uri) {
        viewModelScope.launch {
            val items = context.readDocument(uri).mapCatching(HistoryBackup::decode).getOrNull()
            if (items == null) {
                _messages.emit(UiMessage(R.string.import_bad_file))
            } else {
                val before = history.getAll().size
                history.insertAll(items)
                _messages.emit(UiMessage(R.string.import_added, history.getAll().size - before))
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MAX_IDS_PER_STATEMENT = 900
    }
}
