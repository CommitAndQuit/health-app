package io.biotrace.app.domain.usecase

import io.biotrace.app.domain.llm.LlmClient
import io.biotrace.app.domain.llm.LlmNotConfiguredException
import io.biotrace.app.domain.model.HealthOverview
import io.biotrace.app.domain.model.HealthOverviewInput
import io.biotrace.app.domain.model.HealthOverviewOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Generates a short Gemini-backed health overview from synced Health Connect dashboard data.
 */
@Singleton
class GenerateHealthOverviewUseCase @Inject constructor(
    private val llmClient: LlmClient
) {

    companion object {
        private const val SYSTEM_INSTRUCTION =
            "You are VitalSync, a local-first health summary assistant powered by Health Connect data. " +
                "Write a crisp, grounded 2-3 sentence overview (max 50 words) summarizing the user's current vitals and recovery. " +
                "Use ONLY numbers explicitly provided in the input; never invent metrics or reference ranges. " +
                "Never mention any hardware brand, wearable vendor, or third-party app name. " +
                "Do not diagnose conditions; keep tone calm, practical, and non-alarmist."

        fun createOverviewSchema(): JSONObject = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("status_label", JSONObject().apply { put("type", "STRING") })
                put("summary", JSONObject().apply { put("type", "STRING") })
            })
            put("required", JSONArray().apply {
                put("status_label")
                put("summary")
            })
        }
    }

    suspend fun execute(input: HealthOverviewInput): HealthOverviewOutcome = withContext(Dispatchers.IO) {
        if (!llmClient.isConfigured()) {
            return@withContext HealthOverviewOutcome.NotConfigured
        }
        if (!input.hasAnyData()) {
            return@withContext HealthOverviewOutcome.NoData
        }

        val prompt = buildPrompt(input)

        try {
            val raw = llmClient.generateContent(
                prompt = prompt,
                systemInstructionOverride = SYSTEM_INSTRUCTION,
                responseSchema = createOverviewSchema(),
                responseMimeType = "application/json",
                temperature = 0.2
            )

            val overview = parseResponse(raw, Instant.now())
                ?: return@withContext HealthOverviewOutcome.Error("Empty summary returned")

            HealthOverviewOutcome.Success(overview)
        } catch (_: LlmNotConfiguredException) {
            HealthOverviewOutcome.NotConfigured
        } catch (e: Exception) {
            HealthOverviewOutcome.Error(e.message ?: "Unable to generate health overview")
        }
    }

    internal fun buildPrompt(input: HealthOverviewInput): String = buildString {
        appendLine("Health Connect snapshot:")
        input.latestHeartRateBpm?.let { appendLine("- Latest Heart Rate: $it bpm") }
        input.restingHeartRateBpm?.let { appendLine("- Resting Heart Rate: $it bpm") }
        if (input.heartRateMinBpm != null && input.heartRateMaxBpm != null) {
            appendLine("- Today Heart Rate Range: ${input.heartRateMinBpm}-${input.heartRateMaxBpm} bpm")
        }
        input.latestHrvMs?.let { appendLine("- HRV (RMSSD): ${it.roundToInt()} ms") }
        input.sleepDurationFormatted?.let { duration ->
            val stages = listOfNotNull(
                input.sleepDeepPct?.let { "Deep $it%" },
                input.sleepRemPct?.let { "REM $it%" },
                input.sleepLightPct?.let { "Light $it%" }
            ).joinToString(", ")
            if (stages.isNotEmpty()) {
                appendLine("- Sleep: $duration ($stages)")
            } else {
                appendLine("- Sleep: $duration")
            }
        }
        input.steps?.let { appendLine("- Steps today: $it") }
        input.spo2?.let { appendLine("- Blood Oxygen (SpO2): $it") }
        input.activeCalories?.let { kcal ->
            val dist = input.distance?.let { " ($it)" }.orEmpty()
            appendLine("- Active Calories: $kcal kcal$dist")
        }
        input.weightKg?.let {
            appendLine("- Weight: ${String.format(Locale.US, "%.1f", it)} kg")
        }
        input.heightCm?.let {
            appendLine("- Height: ${String.format(Locale.US, "%.0f", it)} cm")
        }
        appendLine()
        appendLine("Return JSON with:")
        appendLine("- status_label: 1-2 word state (e.g. Balanced, Recovering, Active, Low Sleep, Rest Needed)")
        appendLine("- summary: 2-3 short, specific sentences summarizing these metrics and one gentle next step.")
    }

    internal fun parseResponse(raw: String, generatedAt: Instant): HealthOverview? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        if (cleaned.isBlank()) return null

        return try {
            val json = JSONObject(cleaned)
            val status = json.optString("status_label", "Summary")
                .trim()
                .ifBlank { "Summary" }
            val summary = json.optString("summary", "").trim()
            if (summary.isBlank()) null
            else HealthOverview(statusLabel = status, summary = summary, generatedAt = generatedAt)
        } catch (_: Exception) {
            HealthOverview(
                statusLabel = "Summary",
                summary = cleaned.take(280),
                generatedAt = generatedAt
            )
        }
    }
}
