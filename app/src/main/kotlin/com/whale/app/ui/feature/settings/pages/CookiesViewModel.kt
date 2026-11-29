package com.whale.app.ui.feature.settings.pages

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.R
import com.whale.app.data.cookies.CookiesRepository
import com.whale.app.data.cookies.WebViewCookieReader
import com.whale.app.data.db.CookieProfileDao
import com.whale.app.data.db.CookieProfileEntity
import com.whale.app.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class CookiesViewModel @Inject constructor(
    private val dao: CookieProfileDao,
    private val settings: SettingsRepository,
    private val repository: CookiesRepository,
    private val reader: WebViewCookieReader,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val profiles: StateFlow<List<CookieProfileEntity>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val useCookies: StateFlow<Boolean> = settings.downloadSettings
        .map { it.useCookies }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    private val _stats = MutableStateFlow(0 to 0)
    val stats: StateFlow<Pair<Int, Int>> = _stats.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val message: SharedFlow<String> = _message.asSharedFlow()

    init {
        viewModelScope.launch {
            profiles.collect { _stats.value = withContext(Dispatchers.IO) { repository.stats() } }
        }
    }

    fun setUseCookies(enabled: Boolean) {
        viewModelScope.launch { settings.updateDownloadSettings { it.copy(useCookies = enabled) } }
    }

    suspend fun addOrUpdateProfile(entity: CookieProfileEntity) {
        withContext(Dispatchers.IO) {
            val existing = if (entity.id == 0L && entity.content.isNotEmpty()) {
                dao.observeAll().first().firstOrNull { it.url == entity.url }
            } else {
                null
            }
            val profile = if (existing != null) entity.copy(id = existing.id) else entity
            if (profile.id == 0L) dao.insert(profile) else dao.update(profile)
            repository.rewriteFromProfiles()
        }
    }

    fun deleteProfile(profile: CookieProfileEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.delete(profile)
                repository.rewriteFromProfiles()
            }
        }
    }

    /** Exports the WebView cookies and returns the generated Netscape file content. */
    suspend fun exportFromWebView(): Result<String> {
        val result = withContext(Dispatchers.IO) {
            repository.exportFromWebView().mapCatching { repository.readContents() }
        }
        _stats.value = withContext(Dispatchers.IO) { repository.stats() }
        return result
    }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    repository.importText(readText(uri), displayName(uri)).getOrThrow()
                }
            }
            result
                .onSuccess { count -> _message.tryEmit(context.getString(R.string.pref_cookie_imported, count)) }
                .onFailure { failure ->
                    _message.tryEmit(failure.message ?: context.getString(R.string.pref_cookie_import_failed))
                }
            _stats.value = withContext(Dispatchers.IO) { repository.stats() }
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                reader.clearAll()
                repository.clear()
            }
            _stats.value = withContext(Dispatchers.IO) { repository.stats() }
        }
    }

    private fun readText(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException(context.getString(R.string.pref_cookie_import_failed))
        return stream.use {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            var total = 0
            while (true) {
                val read = it.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_IMPORT_BYTES) {
                    throw IllegalArgumentException(context.getString(R.string.pref_cookie_import_too_large))
                }
                out.write(buffer, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun displayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "cookies.txt"
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MAX_IMPORT_BYTES = 5 * 1024 * 1024
        const val BUFFER_SIZE = 8 * 1024
    }
}
