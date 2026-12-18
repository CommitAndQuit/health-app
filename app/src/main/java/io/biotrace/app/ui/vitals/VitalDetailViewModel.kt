package io.biotrace.app.ui.vitals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.biotrace.app.data.healthconnect.HealthConnectManager
import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.VitalDetailUiState
import io.biotrace.app.domain.model.VitalMetricType
import io.biotrace.app.domain.repository.VitalsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BodyMetricsEditState(
    val showDialog: Boolean = false,
    val initialWeightKg: Double? = null,
    val initialHeightCm: Double? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val requestWritePermission: Boolean = false
)

@HiltViewModel
class VitalDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val vitalsRepository: VitalsRepository,
    private val healthConnectManager: HealthConnectManager
) : ViewModel() {

    private val metricTypeArg: String = checkNotNull(savedStateHandle["metricType"])
    val metricType: VitalMetricType = runCatching {
        VitalMetricType.valueOf(metricTypeArg)
    }.getOrDefault(VitalMetricType.HEART_RATE)

    private val _uiState = MutableStateFlow(
        VitalDetailUiState(
            metricType = metricType,
            isLoading = true
        )
    )
    val uiState: StateFlow<VitalDetailUiState> = _uiState.asStateFlow()

    private val _editBodyState = MutableStateFlow(BodyMetricsEditState())
    val editBodyState: StateFlow<BodyMetricsEditState> = _editBodyState.asStateFlow()

    private var pendingBodyMetricsSave: Pair<Double?, Double?>? = null

    init {
        loadData(MetricTimeRange.DAY)
    }

    fun selectRange(range: MetricTimeRange) {
        if (_uiState.value.selectedRange == range && !_uiState.value.isLoading) return
        loadData(range)
    }

    fun refresh() {
        loadData(_uiState.value.selectedRange)
    }

    fun openEditBodyDialog() {
        viewModelScope.launch {
            val (weightKg, heightCm) = vitalsRepository.getLatestBodyMetrics()
            _editBodyState.update {
                it.copy(
                    showDialog = true,
                    initialWeightKg = weightKg,
                    initialHeightCm = heightCm,
                    errorMessage = null
                )
            }
        }
    }

    fun dismissEditBodyDialog() {
        pendingBodyMetricsSave = null
        _editBodyState.update {
            it.copy(
                showDialog = false,
                isSaving = false,
                errorMessage = null
            )
        }
    }

    fun saveBodyMetrics(weightKg: Double?, heightCm: Double?) {
        viewModelScope.launch {
            if (!healthConnectManager.hasBodyWritePermissions()) {
                pendingBodyMetricsSave = weightKg to heightCm
                _editBodyState.update { it.copy(requestWritePermission = true) }
                return@launch
            }
            performSaveBodyMetrics(weightKg, heightCm)
        }
    }

    fun onBodyWritePermissionResult() {
        _editBodyState.update { it.copy(requestWritePermission = false) }
        val pending = pendingBodyMetricsSave ?: return
        pendingBodyMetricsSave = null
        viewModelScope.launch {
            if (healthConnectManager.hasBodyWritePermissions()) {
                performSaveBodyMetrics(pending.first, pending.second)
            } else {
                _editBodyState.update {
                    it.copy(errorMessage = "Health Connect write access required")
                }
            }
        }
    }

    private suspend fun performSaveBodyMetrics(weightKg: Double?, heightCm: Double?) {
        _editBodyState.update { it.copy(isSaving = true, errorMessage = null) }
        val result = vitalsRepository.saveBodyMetrics(weightKg, heightCm)
        if (result.isSuccess) {
            _editBodyState.update {
                it.copy(
                    showDialog = false,
                    isSaving = false,
                    errorMessage = null
                )
            }
            loadData(_uiState.value.selectedRange)
        } else {
            _editBodyState.update {
                it.copy(
                    isSaving = false,
                    errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to save"
                )
            }
        }
    }

    private fun loadData(range: MetricTimeRange) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, selectedRange = range) }
            try {
                val data = vitalsRepository.getMetricDetailData(metricType, range)
                _uiState.value = data.copy(isLoading = false)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to load metric details"
                    )
                }
            }
        }
    }
}
