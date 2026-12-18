package io.biotrace.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.biotrace.app.domain.repository.SettingsRepository
import io.biotrace.app.domain.repository.VitalsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val showClearConfirmDialog: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val vitalsRepository: VitalsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun syncNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusMessage = null) }
            val result = runCatching { vitalsRepository.syncFromHealthConnect(days = 7) }
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    statusMessage = if (result.isSuccess) "Synced" else "Sync failed"
                )
            }
        }
    }

    fun showClearConfirm(show: Boolean) {
        _uiState.update { it.copy(showClearConfirmDialog = show) }
    }

    fun clearAllData() {
        viewModelScope.launch {
            settingsRepository.clearAllData()
            _uiState.update {
                it.copy(
                    showClearConfirmDialog = false,
                    statusMessage = "Local data cleared"
                )
            }
        }
    }
}
