package io.biotrace.app.data.local.store

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import io.biotrace.app.domain.model.HealthOverview
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the latest generated Health Overview locally to avoid redundant Gemini API calls on resume.
 */
@Singleton
class HealthOverviewCache @Inject constructor(
    @ApplicationContext context: Context
) {
    companion object {
        private const val PREFS_NAME = "health_overview_cache"
        private const val KEY_STATUS_LABEL = "status_label"
        private const val KEY_SUMMARY = "summary"
        private const val KEY_GENERATED_AT = "generated_at_epoch_ms"
        private const val KEY_FINGERPRINT = "snapshot_fingerprint"
        private const val DEFAULT_TTL_MILLIS = 6L * 60L * 60L * 1000L
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLatest(): HealthOverview? {
        val summary = prefs.getString(KEY_SUMMARY, null)?.trim().orEmpty()
        val generatedAtMs = prefs.getLong(KEY_GENERATED_AT, 0L)
        if (summary.isBlank() || generatedAtMs <= 0L) return null
        val status = prefs.getString(KEY_STATUS_LABEL, null)?.trim().orEmpty().ifBlank { "Summary" }
        return HealthOverview(
            statusLabel = status,
            summary = summary,
            generatedAt = Instant.ofEpochMilli(generatedAtMs)
        )
    }

    fun isFresh(currentFingerprint: String, ttlMillis: Long = DEFAULT_TTL_MILLIS): Boolean {
        val cached = getLatest() ?: return false
        val savedFingerprint = prefs.getString(KEY_FINGERPRINT, null).orEmpty()
        if (savedFingerprint != currentFingerprint) return false
        val ageMillis = System.currentTimeMillis() - cached.generatedAt.toEpochMilli()
        return ageMillis in 0 until ttlMillis
    }

    fun save(overview: HealthOverview, fingerprint: String) {
        prefs.edit()
            .putString(KEY_STATUS_LABEL, overview.statusLabel)
            .putString(KEY_SUMMARY, overview.summary)
            .putLong(KEY_GENERATED_AT, overview.generatedAt.toEpochMilli())
            .putString(KEY_FINGERPRINT, fingerprint)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
