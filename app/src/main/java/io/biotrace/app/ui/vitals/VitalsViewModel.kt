package io.biotrace.app.ui.vitals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.biotrace.app.data.healthconnect.HealthConnectAvailability
import io.biotrace.app.data.healthconnect.HealthConnectManager
import io.biotrace.app.data.local.store.HealthOverviewCache
import io.biotrace.app.domain.llm.LlmClient
import io.biotrace.app.domain.model.ContinuousHeartRateHeroData
import io.biotrace.app.domain.model.HealthOverview
import io.biotrace.app.domain.model.HealthOverviewInput
import io.biotrace.app.domain.model.HealthOverviewOutcome
import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.VitalDetailUiState
import io.biotrace.app.domain.model.VitalMetricType
import io.biotrace.app.domain.model.VitalPoint
import io.biotrace.app.domain.model.VitalSummaryCardModel
import io.biotrace.app.domain.repository.VitalsRepository
import io.biotrace.app.domain.usecase.GenerateHealthOverviewUseCase
import kotlinx.coroutines.Job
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
    val healthOverview: HealthOverview? = null,
    val isLoadingOverview: Boolean = false,
    val isGeminiConfigured: Boolean = true,
    val hasHealthDataForOverview: Boolean = false,
    val overviewError: String? = null,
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
    private val healthConnectManager: HealthConnectManager,
    private val generateHealthOverviewUseCase: GenerateHealthOverviewUseCase,
    private val healthOverviewCache: HealthOverviewCache,
    private val llmClient: LlmClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VitalsUiState(healthOverview = healthOverviewCache.getLatest())
    )
    val uiState: StateFlow<VitalsUiState> = _uiState.asStateFlow()

    private var pendingBodyMetricsSave: Pair<Double?, Double?>? = null
    private var latestOverviewInput: HealthOverviewInput = HealthOverviewInput()
    private var overviewJob: Job? = null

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

                val hrvSparkline = computeHrvSparkline(hrvPoints)
                val sleepSplit = computeSleepSplit(sleepDetail)
                val input = buildOverviewInput(
                    cards = cards,
                    heroHr = heroHr,
                    hrvSparkline = hrvSparkline,
                    sleepSplit = sleepSplit,
                    weightKg = weightKg,
                    heightCm = heightCm
                )
                latestOverviewInput = input

                val isConfigured = runCatching { llmClient.isConfigured() }.getOrDefault(false)
                val cachedOverview = healthOverviewCache.getLatest()

                _uiState.update {
                    it.copy(
                        cards = cards,
                        heroHeartRate = heroHr,
                        hrvSparkline = hrvSparkline,
                        sleepSplit = sleepSplit,
                        healthOverview = cachedOverview,
                        isGeminiConfigured = isConfigured,
                        hasHealthDataForOverview = input.hasAnyData(),
                        latestWeightKg = weightKg,
                        latestHeightCm = heightCm,
                        isRefreshing = false,
                        lastSyncTime = Instant.now()
                    )
                }

                maybeGenerateOverview(input, isConfigured, force = false)
            } catch (_: Exception) {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun refreshHealthOverview() {
        viewModelScope.launch {
            val isConfigured = runCatching { llmClient.isConfigured() }.getOrDefault(false)
            _uiState.update {
                it.copy(
                    isGeminiConfigured = isConfigured,
                    hasHealthDataForOverview = latestOverviewInput.hasAnyData()
                )
            }
            maybeGenerateOverview(latestOverviewInput, isConfigured, force = true)
        }
    }

    private fun maybeGenerateOverview(
        input: HealthOverviewInput,
        isConfigured: Boolean,
        force: Boolean
    ) {
        if (!isConfigured) {
            _uiState.update {
                it.copy(
                    isLoadingOverview = false,
                    overviewError = null
                )
            }
            return
        }
        if (!input.hasAnyData()) {
            _uiState.update {
                it.copy(
                    isLoadingOverview = false,
                    overviewError = null
                )
            }
            return
        }

        val fingerprint = input.fingerprint()
        if (!force && healthOverviewCache.isFresh(fingerprint)) {
            return
        }
        if (!force && overviewJob?.isActive == true) {
            return
        }

        overviewJob?.cancel()
        overviewJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingOverview = true,
                    overviewError = null
                )
            }

            when (val outcome = generateHealthOverviewUseCase.execute(input)) {
                is HealthOverviewOutcome.Success -> {
                    healthOverviewCache.save(outcome.overview, fingerprint)
                    _uiState.update {
                        it.copy(
                            healthOverview = outcome.overview,
                            isLoadingOverview = false,
                            isGeminiConfigured = true,
                            overviewError = null
                        )
                    }
                }
                HealthOverviewOutcome.NotConfigured -> {
                    _uiState.update {
                        it.copy(
                            isLoadingOverview = false,
                            isGeminiConfigured = false,
                            overviewError = null
                        )
                    }
                }
                HealthOverviewOutcome.NoData -> {
                    _uiState.update {
                        it.copy(
                            isLoadingOverview = false,
                            hasHealthDataForOverview = false,
                            overviewError = null
                        )
                    }
                }
                is HealthOverviewOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingOverview = false,
                            overviewError = outcome.message
                        )
                    }
                }
            }
        }
    }

    private fun buildOverviewInput(
        cards: List<VitalSummaryCardModel>,
        heroHr: ContinuousHeartRateHeroData,
        hrvSparkline: DashboardHrvSparkline,
        sleepSplit: DashboardSleepSplit,
        weightKg: Double?,
        heightCm: Double?
    ): HealthOverviewInput {
        val byType = cards.associateBy { it.metricType }
        val rhrCard = byType[VitalMetricType.RESTING_HEART_RATE]
        val sleepCard = byType[VitalMetricType.SLEEP]
        val stepsCard = byType[VitalMetricType.STEPS]
        val spo2Card = byType[VitalMetricType.SPO2]
        val caloriesCard = byType[VitalMetricType.CALORIES_DISTANCE]

        val sleepDuration = when {
            sleepSplit.durationFormatted != "--" -> sleepSplit.durationFormatted
            !sleepCard?.badgeText.isNullOrBlank() && sleepCard?.badgeText != "No Session" -> sleepCard?.badgeText
            else -> null
        }

        return HealthOverviewInput(
            latestHeartRateBpm = heroHr.latestBpm,
            restingHeartRateBpm = heroHr.restingHrBpm ?: rhrCard?.primaryValue?.toIntOrNull(),
            heartRateMinBpm = heroHr.dailyMinBpm,
            heartRateMaxBpm = heroHr.dailyMaxBpm,
            latestHrvMs = hrvSparkline.latestHrvMs,
            sleepDurationFormatted = sleepDuration,
            sleepDeepPct = sleepSplit.deepPercentage.takeIf { sleepSplit.totalMinutes > 0 },
            sleepRemPct = sleepSplit.remPercentage.takeIf { sleepSplit.totalMinutes > 0 },
            sleepLightPct = sleepSplit.lightPercentage.takeIf { sleepSplit.totalMinutes > 0 },
            steps = stepsCard?.primaryValue?.takeIf { it != "--" && it != "0" },
            spo2 = spo2Card?.primaryValue?.takeIf { it != "--" },
            activeCalories = caloriesCard?.primaryValue?.takeIf { it != "--" && it != "0" },
            distance = caloriesCard?.secondaryText?.takeIf { it != "0.00 km" },
            weightKg = weightKg,
            heightCm = heightCm
        )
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
