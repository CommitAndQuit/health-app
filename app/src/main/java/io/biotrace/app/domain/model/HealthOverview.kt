package io.biotrace.app.domain.model

import java.time.Instant

data class HealthOverview(
    val statusLabel: String,
    val summary: String,
    val generatedAt: Instant
)

data class HealthOverviewInput(
    val latestHeartRateBpm: Int? = null,
    val restingHeartRateBpm: Int? = null,
    val heartRateMinBpm: Int? = null,
    val heartRateMaxBpm: Int? = null,
    val latestHrvMs: Double? = null,
    val sleepDurationFormatted: String? = null,
    val sleepDeepPct: Int? = null,
    val sleepRemPct: Int? = null,
    val sleepLightPct: Int? = null,
    val steps: String? = null,
    val spo2: String? = null,
    val activeCalories: String? = null,
    val distance: String? = null,
    val weightKg: Double? = null,
    val heightCm: Double? = null
) {
    fun hasAnyData(): Boolean =
        latestHeartRateBpm != null ||
            restingHeartRateBpm != null ||
            latestHrvMs != null ||
            !sleepDurationFormatted.isNullOrBlank() ||
            !steps.isNullOrBlank() ||
            !spo2.isNullOrBlank() ||
            !activeCalories.isNullOrBlank() ||
            weightKg != null ||
            heightCm != null

    fun fingerprint(): String = listOf(
        latestHeartRateBpm?.toString().orEmpty(),
        restingHeartRateBpm?.toString().orEmpty(),
        heartRateMinBpm?.toString().orEmpty(),
        heartRateMaxBpm?.toString().orEmpty(),
        latestHrvMs?.toString().orEmpty(),
        sleepDurationFormatted.orEmpty(),
        steps.orEmpty(),
        spo2.orEmpty(),
        activeCalories.orEmpty(),
        weightKg?.toString().orEmpty()
    ).joinToString("|")
}

sealed class HealthOverviewOutcome {
    data class Success(val overview: HealthOverview) : HealthOverviewOutcome()
    data object NotConfigured : HealthOverviewOutcome()
    data object NoData : HealthOverviewOutcome()
    data class Error(val message: String) : HealthOverviewOutcome()
}
