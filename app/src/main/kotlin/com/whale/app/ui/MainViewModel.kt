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

@HiltViewModel
class MainViewModel @Inject constructor(repository: SettingsRepository) : ViewModel() {
    val darkTheme: StateFlow<DarkThemeMode> = repository.appSettings
        .map { it.darkTheme }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DarkThemeMode.FollowSystem)
}
