package com.whale.app.ui.feature.settings.pages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.data.db.CommandTemplateDao
import com.whale.app.data.db.CommandTemplateEntity
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.domain.model.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

@HiltViewModel
class CommandTemplatesViewModel @Inject constructor(
    private val dao: CommandTemplateDao,
    private val repository: SettingsRepository,
) : ViewModel() {

    val templates: StateFlow<List<CommandTemplateEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val appSettings: StateFlow<AppSettings> =
        repository.appSettings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppSettings())

    init {
        viewModelScope.launch {
            if (dao.getAll().isEmpty()) {
                dao.insert(CommandTemplateEntity(name = "Default", template = "-f bv*+ba/b"))
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateAppSettings { it.copy(customCommandEnabled = enabled) } }
    }

    fun select(id: Long) {
        viewModelScope.launch { repository.updateAppSettings { it.copy(selectedTemplateId = id) } }
    }

    fun delete(templates: List<CommandTemplateEntity>) {
        viewModelScope.launch { dao.deleteByIds(templates.map { it.id }) }
    }

    /** Inserts a new template or updates an existing one; returns its id. */
    suspend fun save(template: CommandTemplateEntity): Long =
        if (template.id == 0L) {
            dao.insert(template)
        } else {
            dao.update(template)
            template.id
        }

    fun exportToClipboardText(templates: List<CommandTemplateEntity>): String = json.encodeToString(templates)

    /** Imports templates with fresh ids; returns how many were added, or -1 when the text is not JSON. */
    suspend fun importFromText(text: String): Int {
        val imported = try {
            json.decodeFromString<List<CommandTemplateEntity>>(text)
        } catch (e: SerializationException) {
            return -1
        }
        dao.insertAll(imported.map { it.copy(id = 0) })
        return imported.size
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
