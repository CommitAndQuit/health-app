package io.biotrace.app.ui.vitals

import io.biotrace.app.data.healthconnect.HealthConnectAvailability
import io.biotrace.app.data.healthconnect.HealthConnectManager
import io.biotrace.app.data.healthconnect.SyncResult
import io.biotrace.app.data.local.store.HealthOverviewCache
import io.biotrace.app.domain.llm.LlmClient
import io.biotrace.app.domain.model.ContinuousHeartRateHeroData
import io.biotrace.app.domain.model.HealthOverview
import io.biotrace.app.domain.model.HealthOverviewOutcome
import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.VitalDetailUiState
import io.biotrace.app.domain.model.VitalMetricType
import io.biotrace.app.domain.repository.VitalsRepository
import io.biotrace.app.domain.usecase.GenerateHealthOverviewUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class VitalsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val vitalsRepository: VitalsRepository = mock()
    private val healthConnectManager: HealthConnectManager = mock()
    private val generateHealthOverviewUseCase: GenerateHealthOverviewUseCase = mock()
    private val healthOverviewCache: HealthOverviewCache = mock()
    private val llmClient: LlmClient = mock()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun stubBaselineDashboard(heroHrBpm: Int = 72) {
        whenever(healthConnectManager.checkAvailability()).thenReturn(HealthConnectAvailability.AVAILABLE)
        whenever(healthConnectManager.hasAllPermissions()).thenReturn(true)
        whenever(vitalsRepository.syncFromHealthConnect(7)).thenReturn(SyncResult(0))
        whenever(vitalsRepository.getVitalsDashboardSnapshot()).thenReturn(emptyList())
        whenever(vitalsRepository.getContinuousHeartRateHeroData()).thenReturn(
            ContinuousHeartRateHeroData(latestBpm = heroHrBpm, restingHrBpm = 60)
        )
        whenever(vitalsRepository.getLatestBodyMetrics()).thenReturn(null to null)
        whenever(vitalsRepository.getVitalsBetween(any(), any(), any())).thenReturn(emptyList())
        whenever(vitalsRepository.getMetricDetailData(VitalMetricType.SLEEP, MetricTimeRange.DAY))
            .thenReturn(VitalDetailUiState(metricType = VitalMetricType.SLEEP, headlineValue = "--"))
        whenever(llmClient.isConfigured()).thenReturn(true)
    }

    @Test
    fun `uses fresh cached overview without calling Gemini on dashboard refresh`() = runTest {
        val cached = HealthOverview(
            statusLabel = "Balanced",
            summary = "Heart rate 72 bpm and RHR 60 bpm look steady today.",
            generatedAt = Instant.now()
        )
        stubBaselineDashboard()
        whenever(healthOverviewCache.getLatest()).thenReturn(cached)
        whenever(healthOverviewCache.isFresh(any(), any())).thenReturn(true)

        val vm = VitalsViewModel(
            vitalsRepository = vitalsRepository,
            healthConnectManager = healthConnectManager,
            generateHealthOverviewUseCase = generateHealthOverviewUseCase,
            healthOverviewCache = healthOverviewCache,
            llmClient = llmClient
        )
        advanceUntilIdle()

        assertEquals(cached, vm.uiState.value.healthOverview)
        assertNull(vm.uiState.value.overviewError)
        verify(generateHealthOverviewUseCase, never()).execute(any())
    }

    @Test
    fun `generates and caches overview when stale and supports manual refresh`() = runTest {
        val generated = HealthOverview(
            statusLabel = "Active",
            summary = "Heart rate is 72 bpm with resting HR 60 bpm.",
            generatedAt = Instant.now()
        )
        stubBaselineDashboard()
        whenever(healthOverviewCache.getLatest()).thenReturn(null)
        whenever(healthOverviewCache.isFresh(any(), any())).thenReturn(false)
        whenever(generateHealthOverviewUseCase.execute(any()))
            .thenReturn(HealthOverviewOutcome.Success(generated))

        val vm = VitalsViewModel(
            vitalsRepository = vitalsRepository,
            healthConnectManager = healthConnectManager,
            generateHealthOverviewUseCase = generateHealthOverviewUseCase,
            healthOverviewCache = healthOverviewCache,
            llmClient = llmClient
        )
        advanceUntilIdle()

        assertEquals(generated, vm.uiState.value.healthOverview)
        verify(healthOverviewCache).save(any(), any())
        verify(generateHealthOverviewUseCase, times(1)).execute(any())

        vm.refreshHealthOverview()
        advanceUntilIdle()

        verify(generateHealthOverviewUseCase, times(2)).execute(any())
    }
}
