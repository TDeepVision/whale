package com.whale.app.ui.feature.settings.pages

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.R
import com.whale.app.core.files.DocumentTooLargeException
import com.whale.app.core.files.documentName
import com.whale.app.core.files.readDocument
import com.whale.app.core.files.writeDocument
import com.whale.app.data.cookies.CookieStats
import com.whale.app.data.cookies.CookiesRepository
import com.whale.app.data.db.CookieProfileEntity
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.ui.components.copy
import com.whale.app.ui.util.UiMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class CookiesViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val repository: CookiesRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val profiles: StateFlow<List<CookieProfileEntity>> =
        repository.profiles.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val useCookies: StateFlow<Boolean> = settings.settings
        .map { it.download.useCookies }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), settings.latest.download.useCookies)

    val stats: StateFlow<CookieStats> = repository.stats

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 1)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    init {
        viewModelScope.launch { repository.refreshStats() }
    }

    fun setUseCookies(enabled: Boolean) {
        viewModelScope.launch { settings.updateDownloadSettings { it.copy(useCookies = enabled) } }
    }

    fun save(profile: CookieProfileEntity) {
        viewModelScope.launch { repository.save(profile) }
    }

    fun delete(profile: CookieProfileEntity) {
        viewModelScope.launch { repository.delete(profile) }
    }

    fun clearAll() {
        viewModelScope.launch { repository.clearAll() }
    }

    /** Saves the in-app browser's cookies as the profile of [url]. */
    suspend fun saveFromWebView(url: String): Boolean {
        val content = repository.webViewCookies().getOrNull() ?: return false
        repository.save(CookieProfileEntity(url = url, content = content))
        return true
    }

    fun export(uri: Uri) {
        viewModelScope.launch {
            val contents = withContext(Dispatchers.IO) { repository.readContents() }
            context.writeDocument(uri, contents).onFailure { _messages.emit(UiMessage(R.string.pref_cookie_export_failed)) }
        }
    }

    fun import(uri: Uri) {
        viewModelScope.launch {
            val message = context.readDocument(uri, MAX_IMPORT_BYTES).fold(
                onSuccess = { text ->
                    repository.importText(text, context.documentName(uri, "cookies.txt")).fold(
                        onSuccess = { count -> UiMessage(R.string.pref_cookie_imported, count) },
                        onFailure = { UiMessage(R.string.pref_cookie_import_failed) },
                    )
                },
                onFailure = {
                    UiMessage(if (it is DocumentTooLargeException) R.string.pref_cookie_import_too_large else R.string.pref_cookie_import_failed)
                },
            )
            _messages.emit(message)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MAX_IMPORT_BYTES = 5 * 1024 * 1024
    }
}
