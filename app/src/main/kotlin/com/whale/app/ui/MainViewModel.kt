package com.whale.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.domain.model.DarkThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ThemeState(
    val darkTheme: DarkThemeMode,
    val seedColor: Int,
    val paletteStyleIndex: Int,
    val dynamicColor: Boolean,
    val highContrast: Boolean,
)

@HiltViewModel
class MainViewModel @Inject constructor(repository: SettingsRepository) : ViewModel() {
    /** `null` until the stored settings have been read. */
    val theme: StateFlow<ThemeState?> = repository.appSettings
        .map { ThemeState(it.darkTheme, it.seedColor, it.paletteStyleIndex, it.dynamicColor, it.highContrast) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
