package com.whale.app.ui.feature.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.core.device.NetworkMonitor
import com.whale.app.core.download.DirectProbe
import com.whale.app.core.download.DownloadManager
import com.whale.app.core.download.DownloadRequest
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.download.MediaInfoFetcher
import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.PlaylistInfo
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.data.db.CommandTemplateDao
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.data.settings.StoredSettings
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadRequestOptions
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.FormatSelection
import com.whale.app.domain.model.UrlInput
import com.whale.app.domain.model.VideoClip
import com.whale.app.ui.components.copy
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

    /** The work a tap on Download started: probing and looking up the link. */
    private var startJob: Job? = null
    private var prefetchJob: Job? = null

    /** The lookup that belongs to the link in the field; no download uses it yet. */
    private var lookup: Pair<String, DownloadSettings>? = null

    val uiState: StateFlow<DownloadUiState> = combine(local, repository.settings, manager.tasks, ::uiStateOf)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            uiStateOf(local.value, repository.latest, manager.tasks.value),
        )

    private fun uiStateOf(local: LocalState, stored: StoredSettings, tasks: List<DownloadTask>) = DownloadUiState(
        url = local.url,
        isFetching = local.isFetching,
        sheet = local.sheet,
        inputError = local.inputError,
        fetchError = local.fetchError,
        showMeteredPrompt = local.showMeteredPrompt,
        isPreparing = local.isPreparing,
        settings = stored.download,
        appSettings = stored.app,
        currentTask = currentTaskOf(tasks, local.dismissedAtMillis),
        activeCount = tasks.count { it.state.isActive },
    )

    // ---- URL form ------------------------------------------------------------------------------

    /** A new link replaces everything that belonged to the old one, including an open sheet. */
    fun onUrlChange(url: String) {
        startJob?.cancel()
        // More than one new character at once is a paste or a shared link: it is complete, so there is nothing to wait for.
        val isPasted = url.length - local.value.url.length > 1
        local.update { state ->
            LocalState(
                url = url,
                isPreparing = state.isPreparing,
                dismissedAtMillis = if (state.url != url) System.currentTimeMillis() else state.dismissedAtMillis,
            )
        }
        schedulePrefetch(UrlInput.normalize(url), if (isPasted) 0 else TYPING_PAUSE_MILLIS)
    }

    /** Starts the lookup once the link stops changing, hiding most of its waiting time. */
    private fun schedulePrefetch(url: String, delayMillis: Long) {
        prefetchJob?.cancel()
        lookup?.let { (previousUrl, settings) -> if (previousUrl != url) fetcher.cancel(previousUrl, settings) }
        if (validate(url) != null) return
        prefetchJob = viewModelScope.launch {
            delay(delayMillis)
            val app = repository.currentAppSettings()
            if (app.customCommandEnabled || !app.prepareAutomatically) return@launch
            val settings = repository.currentDownloadSettings()
            lookup = url to settings
            local.update { it.copy(isPreparing = true) }
            try {
                // The yt-dlp lookup and the direct-file probe run at the same time; a plain file needs no lookup.
                fetcher.prefetch(url, settings)
                if (probe.probe(url, settings) != null) fetcher.cancel(url, settings) else fetcher.fetch(url, settings)
            } finally {
                local.update { it.copy(isPreparing = false) }
            }
        }
    }

    fun onDownloadClicked() {
        if (local.value.isFetching) return
        val url = UrlInput.normalize(local.value.url)
        val error = validate(url)
        if (error != null) local.update { it.copy(inputError = error) } else start(url, askWhenMetered = true)
    }

    fun onMeteredConfirmed() = start(UrlInput.normalize(local.value.url), askWhenMetered = false)

    fun onMeteredDismissed() = local.update { it.copy(showMeteredPrompt = false) }

    /** Marks the form busy before anything else, so a double tap cannot start the same download twice. */
    private fun startWork(block: suspend () -> Unit) {
        local.update { it.copy(isFetching = true, fetchError = null, showMeteredPrompt = false, sheet = Sheet.None) }
        startJob?.cancel()
        startJob = viewModelScope.launch { block() }
    }

    private fun start(url: String, askWhenMetered: Boolean) = startWork {
        val settings = repository.currentDownloadSettings()
        val app = repository.currentAppSettings()
        when {
            askWhenMetered && !settings.allowCellular && network.isMetered() ->
                local.update { it.copy(isFetching = false, showMeteredPrompt = true) }
            app.customCommandEnabled -> enqueue(customCommandRequest(url, settings, app))
            else -> startWithYtDlpOrEngine(url, settings, app)
        }
    }

    private suspend fun startWithYtDlpOrEngine(url: String, settings: DownloadSettings, app: AppSettings) {
        // The configure sheet may still change the settings, so it is too early to look the link up for it.
        if (!app.configureBeforeDownload) {
            lookup = url to settings
            fetcher.prefetch(url, settings)
        }
        val direct = probe.probe(url, settings)
        when (downloadPath(direct != null, app.configureBeforeDownload, app.formatSelection, settings.downloadPlaylist)) {
            DownloadPath.Direct -> {
                fetcher.cancel(url, settings)
                enqueue(DownloadRequest(url, settings, direct = direct, titleHint = direct?.fileName))
            }
            DownloadPath.Configure -> local.update { it.copy(isFetching = false, sheet = Sheet.Configure) }
            DownloadPath.Quick -> enqueue(DownloadRequest(url, settings))
            DownloadPath.Lookup -> showChoices(url, settings)
        }
    }

    private suspend fun customCommandRequest(url: String, settings: DownloadSettings, app: AppSettings): DownloadRequest {
        val template = templateDao.getById(app.selectedTemplateId) ?: templateDao.getAll().firstOrNull()
        return DownloadRequest(url, settings, DownloadRequestOptions(commandTemplate = template?.template.orEmpty()), titleHint = url)
    }

    /** Looks the link up, then opens the format page or the playlist sheet. */
    private suspend fun showChoices(url: String, settings: DownloadSettings) {
        lookup = url to settings
        fetcher.fetch(url, settings)
            .onSuccess { fetched ->
                val sheet = when (val info = fetched.info) {
                    is PlaylistInfo -> Sheet.Playlist(url, info, selected = emptySet())
                    is VideoInfo -> Sheet.Formats(info, fetched.jsonPath, FormatSelection())
                }
                local.update { it.copy(isFetching = false, sheet = sheet) }
            }
            .onFailure { error -> local.update { it.copy(isFetching = false, fetchError = error.message ?: error.toString()) } }
    }

    /** Hands the link over to the queue and empties the form. The downloads now own its lookup. */
    private fun enqueue(vararg requests: DownloadRequest) {
        prefetchJob?.cancel()
        lookup = null
        requests.forEach(manager::enqueue)
        local.update { it.copy(url = "", isFetching = false) }
    }

    fun dismissSheet() {
        startJob?.cancel()
        local.update { it.copy(sheet = Sheet.None, isFetching = false) }
    }

    fun cancel(taskId: String) = manager.cancel(taskId)

    // ---- configure sheet -----------------------------------------------------------------------

    fun updateSettings(transform: (DownloadSettings) -> DownloadSettings) {
        viewModelScope.launch { repository.updateDownloadSettings(transform) }
    }

    /** Starts the download from the configure sheet; [custom] is remembered as the default choice. */
    fun onConfigureConfirmed(custom: Boolean) {
        if (local.value.sheet != Sheet.Configure) return
        val url = UrlInput.normalize(local.value.url)
        startWork {
            repository.updateAppSettings { it.copy(formatSelection = custom) }
            val settings = repository.currentDownloadSettings()
            if (custom || settings.downloadPlaylist) showChoices(url, settings) else enqueue(DownloadRequest(url, settings))
        }
    }

    // ---- format page ---------------------------------------------------------------------------

    private inline fun <reified T : Sheet> updateSheet(transform: (T) -> T) = local.update { state ->
        val sheet = state.sheet as? T ?: return@update state
        state.copy(sheet = transform(sheet))
    }

    fun onFormatToggled(format: Format) =
        updateSheet<Sheet.Formats> { it.copy(selection = it.selection.toggle(format, multiAudio = repository.latest.app.mergeAudioStream)) }

    fun onSuggestedSelected() = updateSheet<Sheet.Formats> { it.copy(selection = FormatSelection()) }

    fun onClipChanged(clip: VideoClip?) = updateSheet<Sheet.Formats> { it.copy(clip = clip) }

    fun onSubtitleToggled(code: String) =
        updateSheet<Sheet.Formats> { it.copy(subtitles = if (code in it.subtitles) it.subtitles - code else it.subtitles + code) }

    fun onFormatsConfirmed() {
        val sheet = local.value.sheet as? Sheet.Formats ?: return
        val url = UrlInput.normalize(local.value.url)
        startWork { enqueue(formatsRequest(url, repository.currentDownloadSettings(), repository.currentAppSettings(), sheet)) }
    }

    // ---- playlist sheet ------------------------------------------------------------------------

    fun onPlaylistItemToggled(position: Int) =
        updateSheet<Sheet.Playlist> { it.copy(selected = if (position in it.selected) it.selected - position else it.selected + position) }

    fun onPlaylistSelectAll(select: Boolean) =
        updateSheet<Sheet.Playlist> { it.copy(selected = if (select) (1..it.info.entries.orEmpty().size).toSet() else emptySet()) }

    fun onPlaylistConfirmed() {
        val sheet = local.value.sheet as? Sheet.Playlist ?: return
        startWork {
            val settings = repository.currentDownloadSettings().copy(downloadPlaylist = true)
            val requests = sheet.selected.sorted().map { position ->
                DownloadRequest(
                    url = sheet.url,
                    settings = settings,
                    options = DownloadRequestOptions(playlistUrl = sheet.url, playlistItem = position),
                    titleHint = sheet.info.entries.orEmpty().getOrNull(position - 1)?.title,
                )
            }
            enqueue(*requests.toTypedArray())
        }
    }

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

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val TYPING_PAUSE_MILLIS = 700L
    }
}
