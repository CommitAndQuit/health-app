package io.biotrace.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.biotrace.app.data.llm.GeminiClient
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
    val showClearConfirmDialog: Boolean = false,
    val hasGeminiKey: Boolean = false,
    val geminiKeyInput: String = "",
    val isTestingGeminiKey: Boolean = false,
    val geminiKeyStatusMessage: String? = null,
    val geminiKeyError: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val vitalsRepository: VitalsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        refreshGeminiKeyStatus()
    }

    fun refreshGeminiKeyStatus() {
        viewModelScope.launch {
            val configured = settingsRepository.hasApiKey(GeminiClient.PROVIDER_NAME)
            _uiState.update { it.copy(hasGeminiKey = configured) }
        }
    }

    fun onGeminiKeyInputChanged(value: String) {
        _uiState.update {
            it.copy(
                geminiKeyInput = value,
                geminiKeyError = null,
                geminiKeyStatusMessage = null
            )
        }
    }

    fun saveAndTestGeminiKey() {
        val candidate = _uiState.value.geminiKeyInput.trim()
        if (candidate.isBlank()) {
            _uiState.update { it.copy(geminiKeyError = "Enter a Gemini API key") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingGeminiKey = true,
                    geminiKeyError = null,
                    geminiKeyStatusMessage = null
                )
            }
            val result = settingsRepository.testApiKey(candidate)
            if (result.isSuccess) {
                settingsRepository.setApiKey(GeminiClient.PROVIDER_NAME, candidate)
                _uiState.update {
                    it.copy(
                        isTestingGeminiKey = false,
                        hasGeminiKey = true,
                        geminiKeyInput = "",
                        geminiKeyStatusMessage = "Gemini API key verified and saved"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isTestingGeminiKey = false,
                        geminiKeyError = result.exceptionOrNull()?.localizedMessage ?: "Verification failed"
                    )
                }
            }
        }
    }

    fun clearGeminiKey() {
        viewModelScope.launch {
            settingsRepository.deleteApiKey(GeminiClient.PROVIDER_NAME)
            val stillConfigured = settingsRepository.hasApiKey(GeminiClient.PROVIDER_NAME)
            _uiState.update {
                it.copy(
                    hasGeminiKey = stillConfigured,
                    geminiKeyInput = "",
                    geminiKeyError = null,
                    geminiKeyStatusMessage = if (stillConfigured) {
                        "Saved key cleared (build key active)"
                    } else {
                        "Gemini API key removed"
                    }
                )
            }
        }
    }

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
