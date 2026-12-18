package io.biotrace.app.ui.vitals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.biotrace.app.data.healthconnect.HealthConnectAvailability
import io.biotrace.app.data.healthconnect.HealthConnectManager
import io.biotrace.app.domain.model.ContinuousHeartRateHeroData
import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.VitalDetailUiState
import io.biotrace.app.domain.model.VitalMetricType
import io.biotrace.app.domain.model.VitalPoint
import io.biotrace.app.domain.model.VitalSummaryCardModel
import io.biotrace.app.domain.repository.VitalsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.roundToInt

data class DashboardHrvSparkline(
    val points: List<Float> = emptyList(),
    val latestHrvMs: Double? = null
)

data class DashboardSleepSplit(
    val durationFormatted: String = "--",
    val deepPercentage: Int = 0,
    val remPercentage: Int = 0,
    val lightPercentage: Int = 0,
    val totalMinutes: Int = 0
)

data class VitalsUiState(
    val cards: List<VitalSummaryCardModel> = emptyList(),
    val heroHeartRate: ContinuousHeartRateHeroData = ContinuousHeartRateHeroData(),
    val hrvSparkline: DashboardHrvSparkline = DashboardHrvSparkline(),
    val sleepSplit: DashboardSleepSplit = DashboardSleepSplit(),
    val isRefreshing: Boolean = false,
    val hasHealthConnectPermissions: Boolean = true,
    val availability: HealthConnectAvailability = HealthConnectAvailability.AVAILABLE,
    val lastSyncTime: Instant? = null,
    val latestWeightKg: Double? = null,
    val latestHeightCm: Double? = null,
    val showEditBodyDialog: Boolean = false,
    val isSavingBodyMetrics: Boolean = false,
    val bodyMetricsError: String? = null,
    val requestBodyWritePermission: Boolean = false
)

@HiltViewModel
class VitalsViewModel @Inject constructor(
    private val vitalsRepository: VitalsRepository,
    private val healthConnectManager: HealthConnectManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(VitalsUiState())
    val uiState: StateFlow<VitalsUiState> = _uiState.asStateFlow()

    private var pendingBodyMetricsSave: Pair<Double?, Double?>? = null

    init {
        checkStatusAndRefresh()
    }

    fun checkStatusAndRefresh() {
        viewModelScope.launch {
            val availability = healthConnectManager.checkAvailability()
            val hasPerms = healthConnectManager.hasAllPermissions()

            _uiState.update {
                it.copy(
                    availability = availability,
                    hasHealthConnectPermissions = hasPerms
                )
            }

            refreshDashboard()
        }
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                runCatching { vitalsRepository.syncFromHealthConnect(days = 7) }

                val cards = vitalsRepository.getVitalsDashboardSnapshot()
                val heroHr = vitalsRepository.getContinuousHeartRateHeroData()
                val (weightKg, heightCm) = vitalsRepository.getLatestBodyMetrics()

                val now = Instant.now()
                val sevenDaysAgo = now.minus(7, ChronoUnit.DAYS)
                val hrvPoints = vitalsRepository.getVitalsBetween("HRV_RMSSD", sevenDaysAgo, now).ifEmpty {
                    vitalsRepository.getVitalsBetween("HRV", sevenDaysAgo, now)
                }.sortedBy { it.timestamp }

                val sleepDetail = runCatching {
                    vitalsRepository.getMetricDetailData(VitalMetricType.SLEEP, MetricTimeRange.DAY)
                }.getOrNull()

                _uiState.update {
                    it.copy(
                        cards = cards,
                        heroHeartRate = heroHr,
                        hrvSparkline = computeHrvSparkline(hrvPoints),
                        sleepSplit = computeSleepSplit(sleepDetail),
                        latestWeightKg = weightKg,
                        latestHeightCm = heightCm,
                        isRefreshing = false,
                        lastSyncTime = Instant.now()
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun openEditBodyDialog() {
        viewModelScope.launch {
            val (weightKg, heightCm) = vitalsRepository.getLatestBodyMetrics()
            _uiState.update {
                it.copy(
                    latestWeightKg = weightKg ?: it.latestWeightKg,
                    latestHeightCm = heightCm ?: it.latestHeightCm,
                    bodyMetricsError = null,
                    showEditBodyDialog = true
                )
            }
        }
    }

    fun dismissEditBodyDialog() {
        pendingBodyMetricsSave = null
        _uiState.update {
            it.copy(
                showEditBodyDialog = false,
                bodyMetricsError = null,
                isSavingBodyMetrics = false
            )
        }
    }

    fun saveBodyMetrics(weightKg: Double?, heightCm: Double?) {
        viewModelScope.launch {
            if (!healthConnectManager.hasBodyWritePermissions()) {
                pendingBodyMetricsSave = weightKg to heightCm
                _uiState.update { it.copy(requestBodyWritePermission = true) }
                return@launch
            }

            performSaveBodyMetrics(weightKg, heightCm)
        }
    }

    fun onBodyWritePermissionResult() {
        _uiState.update { it.copy(requestBodyWritePermission = false) }
        val pending = pendingBodyMetricsSave ?: return
        pendingBodyMetricsSave = null
        viewModelScope.launch {
            if (healthConnectManager.hasBodyWritePermissions()) {
                performSaveBodyMetrics(pending.first, pending.second)
            } else {
                _uiState.update {
                    it.copy(bodyMetricsError = "Health Connect write access required")
                }
            }
        }
    }

    private suspend fun performSaveBodyMetrics(weightKg: Double?, heightCm: Double?) {
        _uiState.update { it.copy(isSavingBodyMetrics = true, bodyMetricsError = null) }
        val result = vitalsRepository.saveBodyMetrics(weightKg, heightCm)
        if (result.isSuccess) {
            _uiState.update {
                it.copy(
                    isSavingBodyMetrics = false,
                    showEditBodyDialog = false,
                    bodyMetricsError = null
                )
            }
            refreshDashboard()
        } else {
            _uiState.update {
                it.copy(
                    isSavingBodyMetrics = false,
                    bodyMetricsError = result.exceptionOrNull()?.localizedMessage ?: "Failed to save"
                )
            }
        }
    }

    private fun computeHrvSparkline(hrvPoints: List<VitalPoint>): DashboardHrvSparkline {
        if (hrvPoints.isEmpty()) return DashboardHrvSparkline()
        val latest = (hrvPoints.last().value * 10.0).roundToInt() / 10.0
        return DashboardHrvSparkline(
            points = hrvPoints.map { it.value.toFloat() },
            latestHrvMs = latest
        )
    }

    private fun computeSleepSplit(sleepDetail: VitalDetailUiState?): DashboardSleepSplit {
        val breakdown = sleepDetail?.sleepBreakdown
        if (breakdown == null || breakdown.totalMinutes <= 0) {
            val headline = sleepDetail?.headlineValue?.takeIf { it.isNotBlank() && it != "--" }
            return DashboardSleepSplit(durationFormatted = headline ?: "--")
        }
        val hours = breakdown.totalMinutes / 60
        val mins = breakdown.totalMinutes % 60
        return DashboardSleepSplit(
            durationFormatted = "${hours}h ${mins}m",
            deepPercentage = breakdown.deepPct,
            remPercentage = breakdown.remPct,
            lightPercentage = breakdown.lightPct,
            totalMinutes = breakdown.totalMinutes
        )
    }
}
