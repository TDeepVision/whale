package com.whale.app.ui.feature.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whale.app.core.update.AppUpdate
import com.whale.app.core.update.AppUpdateChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class UpdateStatus { Idle, Checking, UpToDate, Available, Failed }

/** [offer] is the update the dialog shows; it is gone once the dialog closes. */
data class UpdateUiState(val status: UpdateStatus = UpdateStatus.Idle, val offer: AppUpdate? = null)

@HiltViewModel
class UpdateViewModel @Inject constructor(private val checker: AppUpdateChecker) : ViewModel() {
    private val state = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = state.asStateFlow()
    private var started = false

    /** The quiet check, once per start of the app: only a new version shows anything. */
    fun onAppStart() {
        if (started) return
        started = true
        viewModelScope.launch {
            checker.checkIfDue()?.let { state.value = UpdateUiState(UpdateStatus.Available, it) }
        }
    }

    /** The check the user asked for; every outcome is shown. */
    fun checkNow() {
        if (state.value.status == UpdateStatus.Checking) return
        state.value = UpdateUiState(UpdateStatus.Checking)
        viewModelScope.launch {
            state.value = checker.check().fold(
                onSuccess = { UpdateUiState(if (it == null) UpdateStatus.UpToDate else UpdateStatus.Available, it) },
                onFailure = { UpdateUiState(UpdateStatus.Failed) },
            )
        }
    }

    fun closeOffer() = state.update { it.copy(offer = null) }
}
