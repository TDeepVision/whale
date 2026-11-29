package com.whale.app.ui.feature.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.core.download.DirectProbe
import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadRequest
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.device.NetworkMonitor
import com.whale.app.core.download.FetchedInfo
import com.whale.app.core.download.MediaInfoFetcher
import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.PlaylistInfo
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.data.db.CommandTemplateDao
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.FormatSelection
import com.whale.app.domain.model.UrlInput
import com.whale.app.domain.model.VideoClip
import com.whale.app.domain.model.VideoResolutionPreference
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the download screen is currently showing on top of the URL form. */
sealed interface Sheet {
    data object None : Sheet
    /** An empty [selection] means the suggested formats: yt-dlp picks them from the user preferences. */
    data class Formats(
        val info: VideoInfo,
        val jsonPath: String,
        val selection: FormatSelection,
        val subtitles: Set<String> = emptySet(),
        val clip: VideoClip? = null,
    ) : Sheet

    /** [selected] holds 1-based playlist positions, matching yt-dlp's `--playlist-items`. */
    data class Playlist(val url: String, val info: PlaylistInfo, val selected: Set<Int>) : Sheet

    /** The "configure before download" sheet. */
    data object Configure : Sheet
}

data class DownloadUiState(
    val url: String = "",
    val isFetching: Boolean = false,
    val sheet: Sheet = Sheet.None,
    val inputError: InputError? = null,
    /** Full error text from a failed lookup; shown with a localized title. */
    val fetchError: String? = null,
    /** True while asking whether to download on a metered (mobile) connection. */
    val showMeteredPrompt: Boolean = false,
    /** True while the link is being looked up in the background, before Download is tapped. */
    val isPreparing: Boolean = false,
    val settings: DownloadSettings = DownloadSettings(),
    val appSettings: AppSettings = AppSettings(),
    val currentTask: DownloadTask? = null,
    val activeCount: Int = 0,
)

enum class InputError { Empty, NotAUrl }

@HiltViewModel
class DownloadViewModel @Inject constructor(
    private val manager: DownloadManager,
    private val fetcher: MediaInfoFetcher,
    private val repository: SettingsRepository,
    private val network: NetworkMonitor,
    private val probe: DirectProbe,
    private val templateDao: CommandTemplateDao,
) : ViewModel() {

    private val local = MutableStateFlow(LocalState())
    private var fetchJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetched: Pair<String, DownloadSettings>? = null

    val uiState: StateFlow<DownloadUiState> = combine(
        local, repository.downloadSettings, repository.appSettings, manager.tasks,
    ) { local, settings, app, tasks ->
        DownloadUiState(
            url = local.url,
            isFetching = local.isFetching,
            sheet = local.sheet,
            inputError = local.inputError,
            fetchError = local.fetchError,
            showMeteredPrompt = local.showMeteredPrompt,
            isPreparing = local.isPreparing,
            settings = settings,
            appSettings = app,
            currentTask = currentTaskOf(tasks, local.dismissedAtMillis),
            activeCount = tasks.count { it.state.isActive },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DownloadUiState())

    // ---- URL form ------------------------------------------------------------------------------

    fun onUrlChange(url: String) {
        local.update { state ->
            if (state.url != url) {
                state.copy(url = url, inputError = null, fetchError = null, dismissedAtMillis = System.currentTimeMillis())
            } else {
                state.copy(url = url, inputError = null, fetchError = null)
            }
        }
        schedulePrefetch(url)
    }

    /** Starts the lookup shortly after the link stops changing, hiding most of its waiting time. */
    private fun schedulePrefetch(url: String) {
        prefetchJob?.cancel()
        prefetched?.let { (previousUrl, settings) -> if (previousUrl != UrlInput.normalize(url)) fetcher.cancel(previousUrl, settings) }
        val trimmed = UrlInput.normalize(url)
        if (validate(trimmed) != null) {
            local.update { it.copy(isPreparing = false) }
            return
        }
        prefetchJob = viewModelScope.launch {
            delay(PREFETCH_DELAY_MILLIS)
            val app = repository.currentAppSettings()
            if (app.customCommandEnabled || !app.prepareAutomatically) return@launch
            val settings = repository.currentDownloadSettings()
            prefetched = trimmed to settings
            local.update { it.copy(isPreparing = true) }
            try {
                // The yt-dlp lookup and the direct-file probe run at the same time; a plain file needs no lookup.
                fetcher.prefetch(trimmed, settings)
                if (probe.probe(trimmed, settings) != null) fetcher.cancel(trimmed, settings) else fetcher.fetch(trimmed, settings)
            } finally {
                local.update { it.copy(isPreparing = false) }
            }
        }
    }

    fun onDownloadClicked() {
        if (local.value.isFetching) return
        val url = UrlInput.normalize(local.value.url)
        val error = validate(url)
        if (error != null) {
            local.update { it.copy(inputError = error) }
            return
        }
        viewModelScope.launch {
            val settings = repository.currentDownloadSettings()
            if (!settings.allowCellular && network.isMetered()) {
                local.update { it.copy(showMeteredPrompt = true) }
                return@launch
            }
            startDownload(url, settings)
        }
    }

    fun onMeteredConfirmed() {
        local.update { it.copy(showMeteredPrompt = false) }
        val url = UrlInput.normalize(local.value.url)
        viewModelScope.launch { startDownload(url, repository.currentDownloadSettings()) }
    }

    fun onMeteredDismissed() = local.update { it.copy(showMeteredPrompt = false) }

    private suspend fun startDownload(url: String, settings: DownloadSettings) {
        val app = repository.currentAppSettings()
        if (app.customCommandEnabled) {
            enqueueCustomCommand(url, settings, app)
            return
        }
        local.update { it.copy(isFetching = true, fetchError = null) }
        val direct = probe.probe(url, settings)
        when (downloadPath(direct != null, app.configureBeforeDownload, app.formatSelection, settings.downloadPlaylist)) {
            DownloadPath.Direct -> direct?.let { file ->
                fetcher.cancel(url, settings)
                manager.enqueue(DownloadRequest(url, settings, direct = file, titleHint = file.fileName))
                local.update { it.copy(isFetching = false, url = "") }
            }
            DownloadPath.Configure -> local.update { it.copy(isFetching = false, sheet = Sheet.Configure) }
            DownloadPath.Quick -> {
                local.update { it.copy(isFetching = false) }
                enqueueQuick(url, settings)
            }
            DownloadPath.Lookup -> fetchThenShow(url, settings)
        }
    }

    private fun enqueueQuick(url: String, settings: DownloadSettings) {
        manager.enqueue(DownloadRequest(url, settings))
        local.update { it.copy(url = "") }
    }

    private suspend fun enqueueCustomCommand(url: String, settings: DownloadSettings, app: AppSettings) {
        val template = templateDao.getById(app.selectedTemplateId) ?: templateDao.getAll().firstOrNull()
        manager.enqueue(
            DownloadRequest(
                url = url,
                settings = settings,
                options = DownloadRequestOptions(commandTemplate = template?.template.orEmpty()),
                titleHint = url,
            ),
        )
        local.update { it.copy(isFetching = false, url = "") }
    }

    private fun fetchThenShow(url: String, settings: DownloadSettings) {
        fetchJob?.cancel()
        local.update { it.copy(isFetching = true, fetchError = null) }
        fetchJob = viewModelScope.launch {
            val app = repository.currentAppSettings()
            if (app.customCommandEnabled) {
                enqueueCustomCommand(url, settings, app)
                return@launch
            }
            fetcher.prefetch(url, settings)
            val direct = probe.probe(url, settings)
            if (direct != null) {
                // A plain file has no formats to pick: download it right away.
                fetcher.cancel(url, settings)
                manager.enqueue(DownloadRequest(url, settings, direct = direct, titleHint = direct.fileName))
                local.update { it.copy(isFetching = false, url = "") }
                return@launch
            }
            fetcher.fetch(url, settings)
                .onSuccess { fetched ->
                    local.update { it.copy(isFetching = false, sheet = sheetFor(url, fetched)) }
                }
                .onFailure { error ->
                    local.update { it.copy(isFetching = false, fetchError = error.message ?: error.toString()) }
                }
        }
    }

    private fun sheetFor(url: String, fetched: FetchedInfo): Sheet = when (val info = fetched.info) {
        is PlaylistInfo -> Sheet.Playlist(url, info, selected = emptySet())
        is VideoInfo -> Sheet.Formats(info, fetched.jsonPath, FormatSelection())
    }

    fun dismissSheet() {
        fetchJob?.cancel()
        local.update { it.copy(sheet = Sheet.None, isFetching = false) }
    }

    fun clearFetchError() = local.update { it.copy(fetchError = null) }

    // ---- configure sheet ----

    /** Starts the download from the configure sheet; [custom] is remembered as the default choice. */
    fun onConfigureConfirmed(custom: Boolean) {
        local.update { it.copy(sheet = Sheet.None) }
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(formatSelection = custom) }
            val url = UrlInput.normalize(local.value.url)
            val settings = repository.currentDownloadSettings()
            when (downloadPath(isDirect = false, configureFirst = false, custom = custom, playlist = settings.downloadPlaylist)) {
                DownloadPath.Lookup -> fetchThenShow(url, settings)
                else -> enqueueQuick(url, settings)
            }
        }
    }

    // ---- format sheet --------------------------------------------------------------------------

    fun onFormatToggled(format: Format) = local.update { state ->
        val sheet = state.sheet as? Sheet.Formats ?: return@update state
        val selection = sheet.selection.toggle(format, multiAudio = uiState.value.appSettings.mergeAudioStream)
        state.copy(sheet = sheet.copy(selection = selection))
    }

    fun onSuggestedSelected() = local.update { state ->
        val sheet = state.sheet as? Sheet.Formats ?: return@update state
        state.copy(sheet = sheet.copy(selection = FormatSelection()))
    }

    fun onClipChanged(clip: VideoClip?) = local.update { state ->
        val sheet = state.sheet as? Sheet.Formats ?: return@update state
        state.copy(sheet = sheet.copy(clip = clip))
    }

    fun onSubtitleToggled(code: String) = local.update { state ->
        val sheet = state.sheet as? Sheet.Formats ?: return@update state
        val next = if (code in sheet.subtitles) sheet.subtitles - code else sheet.subtitles + code
        state.copy(sheet = sheet.copy(subtitles = next))
    }

    fun onFormatsConfirmed() {
        val sheet = local.value.sheet as? Sheet.Formats ?: return
        viewModelScope.launch {
            val settings = repository.currentDownloadSettings()
            val app = repository.currentAppSettings()
            val selection = sheet.selection
            val request = DownloadRequest(
                url = UrlInput.normalize(local.value.url),
                settings = withSubtitles(
                    settings.copy(extractAudio = settings.extractAudio || selection.isAudioOnly),
                    sheet.subtitles,
                ),
                options = DownloadRequestOptions(
                    formatId = selection.formatIdString,
                    mergeAudioStreams = app.mergeAudioStream && selection.mergeAudioStreams,
                    videoClips = if (app.videoClip) listOfNotNull(sheet.clip) else emptyList(),
                ),
                info = sheet.info.copy(fileSize = selection.approxSizeBytes ?: sheet.info.approxSizeBytes),
                infoJsonPath = sheet.jsonPath,
            )
            manager.enqueue(request)
            local.update { it.copy(url = "", sheet = Sheet.None) }
        }
    }

    // ---- playlist sheet ------------------------------------------------------------------------

    fun onPlaylistItemToggled(position: Int) = local.update { state ->
        val sheet = state.sheet as? Sheet.Playlist ?: return@update state
        val next = if (position in sheet.selected) sheet.selected - position else sheet.selected + position
        state.copy(sheet = sheet.copy(selected = next))
    }

    fun onPlaylistSelectAll(select: Boolean) = local.update { state ->
        val sheet = state.sheet as? Sheet.Playlist ?: return@update state
        val all = sheet.info.entries.orEmpty().indices.map { it + 1 }.toSet()
        state.copy(sheet = sheet.copy(selected = if (select) all else emptySet()))
    }

    fun onPlaylistConfirmed() {
        val sheet = local.value.sheet as? Sheet.Playlist ?: return
        viewModelScope.launch {
            val settings = repository.currentDownloadSettings().copy(downloadPlaylist = true)
            val entries = sheet.info.entries.orEmpty()
            sheet.selected.sorted().forEach { position ->
                manager.enqueue(
                    DownloadRequest(
                        url = sheet.url,
                        settings = settings,
                        options = DownloadRequestOptions(playlistUrl = sheet.url, playlistItem = position),
                        titleHint = entries.getOrNull(position - 1)?.title,
                    ),
                )
            }
            local.update { it.copy(url = "", sheet = Sheet.None) }
        }
    }

    // ---- quick toggles -------------------------------------------------------------------------

    fun setExtractAudio(value: Boolean) = update { it.copy(extractAudio = value) }
    fun setDownloadPlaylist(value: Boolean) = update { it.copy(downloadPlaylist = value) }
    fun setDownloadSubtitle(value: Boolean) = update { it.copy(downloadSubtitle = value) }
    fun setCreateThumbnail(value: Boolean) = update { it.copy(createThumbnail = value) }
    fun setVideoResolution(value: VideoResolutionPreference) = update { it.copy(videoResolution = value) }
    fun setAudioCodec(value: AudioCodecPreference) = update { it.copy(audioCodec = value) }

    private fun update(transform: (DownloadSettings) -> DownloadSettings) {
        viewModelScope.launch { repository.updateDownloadSettings(transform) }
    }

    // ---- task actions --------------------------------------------------------------------------

    fun cancel(taskId: String) = manager.cancel(taskId)

    private fun validate(url: String): InputError? = when {
        url.isEmpty() -> InputError.Empty
        !UrlInput.isValid(url) -> InputError.NotAUrl
        else -> null
    }

    private data class LocalState(
        val url: String = "",
        val isFetching: Boolean = false,
        val sheet: Sheet = Sheet.None,
        val inputError: InputError? = null,
        val fetchError: String? = null,
        val showMeteredPrompt: Boolean = false,
        val isPreparing: Boolean = false,
        val dismissedAtMillis: Long = 0L,
    )

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val PREFETCH_DELAY_MILLIS = 700L
    }
}







