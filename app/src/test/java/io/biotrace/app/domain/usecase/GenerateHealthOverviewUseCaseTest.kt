package io.biotrace.app.domain.usecase

import io.biotrace.app.domain.llm.LlmApiException
import io.biotrace.app.domain.llm.LlmClient
import io.biotrace.app.domain.model.HealthOverviewInput
import io.biotrace.app.domain.model.HealthOverviewOutcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class GenerateHealthOverviewUseCaseTest {

    private val llmClient: LlmClient = mock()
    private val useCase = GenerateHealthOverviewUseCase(llmClient)

    @Test
    fun `returns NotConfigured when Gemini API key is missing`() = runTest {
        whenever(llmClient.isConfigured()).thenReturn(false)

        val outcome = useCase.execute(HealthOverviewInput(latestHeartRateBpm = 72))

        assertEquals(HealthOverviewOutcome.NotConfigured, outcome)
        verify(llmClient, never()).generateContent(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `returns NoData when Health Connect input has no metrics`() = runTest {
        whenever(llmClient.isConfigured()).thenReturn(true)

        val outcome = useCase.execute(HealthOverviewInput())

        assertEquals(HealthOverviewOutcome.NoData, outcome)
        verify(llmClient, never()).generateContent(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
    }

    @Test
    fun `builds grounded prompt and parses JSON response into Success`() = runTest {
        whenever(llmClient.isConfigured()).thenReturn(true)
        whenever(
            llmClient.generateContent(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        ).thenReturn(
            """{"status_label":"Balanced","summary":"Resting heart rate is steady at 58 bpm with 7h 15m of sleep and 6,420 steps so far. Keep steady hydration and aim for your evening wind-down."}"""
        )

        val input = HealthOverviewInput(
            latestHeartRateBpm = 68,
            restingHeartRateBpm = 58,
            heartRateMinBpm = 52,
            heartRateMaxBpm = 114,
            latestHrvMs = 44.0,
            sleepDurationFormatted = "7h 15m",
            sleepDeepPct = 21,
            sleepRemPct = 24,
            sleepLightPct = 55,
            steps = "6,420",
            spo2 = "98%",
            activeCalories = "310",
            distance = "4.80 km",
            weightKg = 71.5
        )

        val outcome = useCase.execute(input)

        assertTrue(outcome is HealthOverviewOutcome.Success)
        val success = outcome as HealthOverviewOutcome.Success
        assertEquals("Balanced", success.overview.statusLabel)
        assertTrue(success.overview.summary.contains("58 bpm"))

        val promptCaptor = argumentCaptor<String>()
        verify(llmClient).generateContent(
            prompt = promptCaptor.capture(),
            systemInstructionOverride = anyOrNull(),
            responseSchema = anyOrNull(),
            responseMimeType = anyOrNull(),
            temperature = anyOrNull()
        )
        val prompt = promptCaptor.firstValue
        assertTrue(prompt.contains("Latest Heart Rate: 68 bpm"))
        assertTrue(prompt.contains("Resting Heart Rate: 58 bpm"))
        assertTrue(prompt.contains("Sleep: 7h 15m (Deep 21%, REM 24%, Light 55%)"))
        assertTrue(prompt.contains("Steps today: 6,420"))
        assertTrue(prompt.contains("Blood Oxygen (SpO2): 98%"))
    }

    @Test
    fun `returns Error when Gemini request fails`() = runTest {
        whenever(llmClient.isConfigured()).thenReturn(true)
        whenever(
            llmClient.generateContent(any(), anyOrNull(), anyOrNull(), anyOrNull(), anyOrNull())
        ).thenAnswer {
            throw LlmApiException("Rate limit exceeded. Please wait a moment.")
        }

        val outcome = useCase.execute(HealthOverviewInput(latestHeartRateBpm = 70))

        assertTrue(outcome is HealthOverviewOutcome.Error)
        assertEquals("Rate limit exceeded. Please wait a moment.", (outcome as HealthOverviewOutcome.Error).message)
    }
}
