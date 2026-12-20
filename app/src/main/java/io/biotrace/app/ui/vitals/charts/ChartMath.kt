package io.biotrace.app.ui.vitals.charts

import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.VitalMetricType
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

data class ChartViewport(
    val startMs: Long,
    val endMs: Long
) {
    val spanMs: Long
        get() = (endMs - startMs).coerceAtLeast(1L)
}

data class AxisScale(
    val min: Float,
    val max: Float,
    val ticks: List<Float>
) {
    val span: Float
        get() = (max - min).coerceAtLeast(1e-3f)
}

data class TimeTick(
    val epochMs: Long,
    val label: String
)

object ChartMath {

    private val SLEEP_STEP_CANDIDATES_MIN = listOf(15f, 30f, 60f, 120f, 180f, 240f, 360f, 480f)

    private val TIME_FMT_HM = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val TIME_FMT_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val TIME_FMT_DAY_HM = DateTimeFormatter.ofPattern("MMM d\nHH:mm", Locale.getDefault())
    private val TOOLTIP_FMT_DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
    private val TOOLTIP_FMT_DATETIME = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault())

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L

    fun zoomViewport(
        full: ChartViewport,
        current: ChartViewport,
        zoomFactor: Float,
        anchorFraction: Float,
        minSpanMs: Long
    ): ChartViewport {
        if (full.endMs <= full.startMs || zoomFactor <= 0f) return full
        val fullSpan = full.spanMs
        val clampedMinSpan = minSpanMs.coerceIn(1L, fullSpan)
        val clampedAnchor = anchorFraction.coerceIn(0f, 1f)

        val targetSpan = (current.spanMs.toDouble() / zoomFactor.toDouble())
            .toLong()
            .coerceIn(clampedMinSpan, fullSpan)

        val anchorMs = current.startMs + (current.spanMs * clampedAnchor).toLong()
        var newStart = anchorMs - (targetSpan * clampedAnchor).toLong()
        var newEnd = newStart + targetSpan

        if (newStart < full.startMs) {
            newStart = full.startMs
            newEnd = newStart + targetSpan
        }
        if (newEnd > full.endMs) {
            newEnd = full.endMs
            newStart = (newEnd - targetSpan).coerceAtLeast(full.startMs)
        }
        return ChartViewport(newStart, newEnd)
    }

    fun panViewport(
        full: ChartViewport,
        current: ChartViewport,
        deltaFraction: Float
    ): ChartViewport {
        val span = current.spanMs
        if (span >= full.spanMs) return full
        val deltaMs = (span.toDouble() * deltaFraction.toDouble()).toLong()
        var newStart = current.startMs + deltaMs
        var newEnd = newStart + span
        if (newStart < full.startMs) {
            newStart = full.startMs
            newEnd = newStart + span
        }
        if (newEnd > full.endMs) {
            newEnd = full.endMs
            newStart = newEnd - span
        }
        return ChartViewport(newStart, newEnd)
    }

    fun zoomFactor(full: ChartViewport, current: ChartViewport): Float {
        return (full.spanMs.toDouble() / current.spanMs.toDouble()).toFloat().coerceAtLeast(1f)
    }

    fun minSpanMs(metricType: VitalMetricType, range: MetricTimeRange): Long {
        return when (range) {
            MetricTimeRange.DAY -> when (metricType) {
                VitalMetricType.HEART_RATE -> 15L * MINUTE_MS
                VitalMetricType.STEPS, VitalMetricType.CALORIES_DISTANCE -> 3L * HOUR_MS
                else -> 1L * HOUR_MS
            }
            MetricTimeRange.WEEK -> 12L * HOUR_MS
            MetricTimeRange.MONTH -> 2L * DAY_MS
            MetricTimeRange.THREE_MONTHS -> 5L * DAY_MS
        }
    }

    fun computeNiceYScale(
        values: List<Float>,
        referenceLine: Float? = null,
        forceZeroBaseline: Boolean = false,
        hardMin: Float? = null,
        hardMax: Float? = null,
        preferredSteps: List<Float>? = null,
        targetTickCount: Int = 5
    ): AxisScale {
        val finiteValues = values.filter { it.isFinite() }
        val combined = if (referenceLine != null && referenceLine.isFinite()) {
            finiteValues + referenceLine
        } else {
            finiteValues
        }

        if (combined.isEmpty()) {
            val fallbackMin = hardMin ?: 0f
            val fallbackMax = hardMax ?: 100f
            val mid = (fallbackMin + fallbackMax) / 2f
            return AxisScale(fallbackMin, fallbackMax, listOf(fallbackMin, mid, fallbackMax))
        }

        var rawMin = if (forceZeroBaseline) 0f else combined.minOrNull()!!
        var rawMax = combined.maxOrNull()!!

        if (rawMax <= rawMin) {
            val base = rawMax
            val pad = if (forceZeroBaseline) {
                max(abs(base) * 0.2f, 10f)
            } else {
                max(abs(base) * 0.1f, 2f)
            }
            rawMin = if (forceZeroBaseline) 0f else base - pad
            rawMax = base + pad
        } else {
            val span = rawMax - rawMin
            val topPad = span * 0.12f
            val bottomPad = if (forceZeroBaseline) 0f else span * 0.12f
            rawMin -= bottomPad
            rawMax += topPad
        }

        if (hardMin != null) rawMin = max(rawMin, hardMin)
        if (hardMax != null) rawMax = rawMax.coerceAtMost(hardMax)
        if (rawMax <= rawMin) {
            rawMax = if (hardMax != null) hardMax else rawMin + 1f
            rawMin = if (hardMin != null) max(hardMin, rawMax - 1f) else rawMax - 1f
        }

        val intervals = (targetTickCount - 1).coerceAtLeast(2)
        val roughStep = (rawMax - rawMin) / intervals

        val step = if (!preferredSteps.isNullOrEmpty()) {
            preferredSteps.firstOrNull { it >= roughStep } ?: preferredSteps.last()
        } else {
            niceStep(roughStep)
        }

        var niceMin = if (forceZeroBaseline) 0f else floor(rawMin / step) * step
        var niceMax = ceil(rawMax / step) * step

        if (hardMin != null && niceMin < hardMin) {
            niceMin = hardMin
        }
        if (hardMax != null && niceMax > hardMax) {
            niceMax = hardMax
            // Ensure we have at least one full step of headroom
            if (niceMax - niceMin < step) {
                niceMin = if (hardMin != null) {
                    max(hardMin, niceMax - step)
                } else {
                    niceMax - step
                }
            }
        }

        if (niceMax <= niceMin) {
            niceMax = niceMin + step
        }

        val ticks = mutableListOf<Float>()
        val count = ((niceMax - niceMin) / step).roundToInt().coerceAtLeast(1)
        for (i in 0..count) {
            val tick = niceMin + i * step
            if (tick <= niceMax + step * 0.01f) {
                ticks.add(tick.coerceAtMost(niceMax))
            }
        }
        // If hardMax cut off a partial top interval, ensure hardMax itself appears cleanly
        if (hardMax != null && ticks.isNotEmpty() && abs(ticks.last() - niceMax) > step * 0.15f) {
            ticks.add(niceMax)
        }
        if (ticks.size == 1) {
            ticks.add(niceMax)
        }

        return AxisScale(niceMin, niceMax, ticks)
    }

    fun scaleForMetric(
        metricType: VitalMetricType,
        values: List<Float>,
        referenceLine: Float?
    ): AxisScale {
        return when (metricType) {
            VitalMetricType.SPO2 -> computeNiceYScale(
                values = values,
                referenceLine = referenceLine,
                forceZeroBaseline = false,
                hardMin = 0f,
                hardMax = 100f,
                targetTickCount = 5
            )
            VitalMetricType.STEPS, VitalMetricType.CALORIES_DISTANCE -> computeNiceYScale(
                values = values,
                referenceLine = referenceLine,
                forceZeroBaseline = true,
                hardMin = 0f,
                targetTickCount = 5
            )
            VitalMetricType.SLEEP -> computeNiceYScale(
                values = values,
                referenceLine = referenceLine,
                forceZeroBaseline = true,
                hardMin = 0f,
                preferredSteps = SLEEP_STEP_CANDIDATES_MIN,
                targetTickCount = 5
            )
            VitalMetricType.HEART_RATE, VitalMetricType.RESTING_HEART_RATE -> computeNiceYScale(
                values = values,
                referenceLine = referenceLine,
                forceZeroBaseline = false,
                hardMin = 20f,
                targetTickCount = 5
            )
            VitalMetricType.BODY_METRICS -> computeNiceYScale(
                values = values,
                referenceLine = referenceLine,
                forceZeroBaseline = false,
                hardMin = 0f,
                targetTickCount = 5
            )
        }
    }

    private fun niceStep(roughStep: Float): Float {
        if (roughStep <= 0f || !roughStep.isFinite()) return 1f
        val exponent = floor(log10(roughStep.toDouble())).toInt()
        val power = 10.0.pow(exponent).toFloat()
        val fraction = roughStep / power
        val niceFraction = when {
            fraction <= 1f -> 1f
            fraction <= 2f -> 2f
            fraction <= 2.5f -> 2.5f
            fraction <= 5f -> 5f
            else -> 10f
        }
        return niceFraction * power
    }

    fun computeTimeTicks(
        visibleStartMs: Long,
        visibleEndMs: Long,
        zoneId: ZoneId,
        maxTicks: Int = 5
    ): List<TimeTick> {
        if (visibleEndMs <= visibleStartMs) {
            val zdt = Instant.ofEpochMilli(visibleStartMs).atZone(zoneId)
            return listOf(TimeTick(visibleStartMs, TIME_FMT_DAY.format(zdt)))
        }

        val spanMs = visibleEndMs - visibleStartMs
        val candidates = listOf(
            15L * MINUTE_MS to false,
            30L * MINUTE_MS to false,
            1L * HOUR_MS to false,
            2L * HOUR_MS to false,
            3L * HOUR_MS to false,
            4L * HOUR_MS to false,
            6L * HOUR_MS to false,
            12L * HOUR_MS to false,
            1L * DAY_MS to true,
            2L * DAY_MS to true,
            5L * DAY_MS to true,
            7L * DAY_MS to true,
            14L * DAY_MS to true,
            30L * DAY_MS to true
        )

        val chosen = candidates.firstOrNull { (stepMs, _) ->
            (spanMs / stepMs) <= maxTicks
        } ?: candidates.last()

        val stepMs = chosen.first
        val isDayStep = chosen.second

        val startZdt = Instant.ofEpochMilli(visibleStartMs).atZone(zoneId)
        var cursor: ZonedDateTime = alignStart(startZdt, stepMs)
        while (cursor.toInstant().toEpochMilli() < visibleStartMs) {
            cursor = advance(cursor, stepMs, isDayStep)
        }

        val formatter = when {
            spanMs <= 36L * HOUR_MS -> TIME_FMT_HM
            !isDayStep -> TIME_FMT_DAY_HM
            else -> TIME_FMT_DAY
        }

        val ticks = mutableListOf<TimeTick>()
        var guard = 0
        while (cursor.toInstant().toEpochMilli() <= visibleEndMs && guard < 32) {
            ticks.add(TimeTick(cursor.toInstant().toEpochMilli(), formatter.format(cursor)))
            cursor = advance(cursor, stepMs, isDayStep)
            guard++
        }

        if (ticks.isEmpty()) {
            val midMs = visibleStartMs + spanMs / 2L
            val midZdt = Instant.ofEpochMilli(midMs).atZone(zoneId)
            ticks.add(TimeTick(midMs, formatter.format(midZdt)))
        }
        return ticks
    }

    private fun alignStart(startZdt: ZonedDateTime, stepMs: Long): ZonedDateTime {
        return when {
            stepMs < HOUR_MS -> {
                val stepMin = (stepMs / MINUTE_MS).toInt()
                val alignedMin = (startZdt.minute / stepMin) * stepMin
                startZdt.withMinute(alignedMin).withSecond(0).withNano(0)
            }
            stepMs < DAY_MS -> {
                val stepHour = (stepMs / HOUR_MS).toInt()
                val alignedHour = (startZdt.hour / stepHour) * stepHour
                startZdt.withHour(alignedHour).withMinute(0).withSecond(0).withNano(0)
            }
            else -> startZdt.truncatedTo(ChronoUnit.DAYS)
        }
    }

    private fun advance(zdt: ZonedDateTime, stepMs: Long, isDayStep: Boolean): ZonedDateTime {
        return if (isDayStep) {
            zdt.plusDays((stepMs / DAY_MS).coerceAtLeast(1L))
        } else {
            zdt.plus(stepMs, ChronoUnit.MILLIS)
        }
    }

    fun xForTimestamp(tsMs: Long, viewport: ChartViewport, plotWidth: Float): Float {
        if (plotWidth <= 0f) return 0f
        return (((tsMs - viewport.startMs).toDouble() / viewport.spanMs.toDouble()) * plotWidth).toFloat()
    }

    fun timestampForX(x: Float, viewport: ChartViewport, plotWidth: Float): Long {
        if (plotWidth <= 0f) return viewport.startMs
        val fraction = (x / plotWidth).coerceIn(0f, 1f).toDouble()
        return viewport.startMs + (viewport.spanMs.toDouble() * fraction).toLong()
    }

    fun findNearestIndex(
        targetMs: Long,
        sortedTimestampsMs: List<Long>,
        maxDistanceMs: Long = Long.MAX_VALUE
    ): Int? {
        if (sortedTimestampsMs.isEmpty()) return null
        if (sortedTimestampsMs.size == 1) {
            return if (abs(sortedTimestampsMs[0] - targetMs) <= maxDistanceMs) 0 else null
        }

        var lo = 0
        var hi = sortedTimestampsMs.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sortedTimestampsMs[mid] < targetMs) lo = mid + 1 else hi = mid
        }

        val candidates = listOfNotNull(
            lo.takeIf { it in sortedTimestampsMs.indices },
            (lo - 1).takeIf { it in sortedTimestampsMs.indices }
        )
        val best = candidates.minByOrNull { abs(sortedTimestampsMs[it] - targetMs) } ?: return null
        return if (abs(sortedTimestampsMs[best] - targetMs) <= maxDistanceMs) best else null
    }

    fun formatAxisValue(metricType: VitalMetricType, value: Float): String {
        return when (metricType) {
            VitalMetricType.SLEEP -> {
                val mins = value.roundToInt()
                if (mins % 60 == 0) "${mins / 60}h" else "${mins / 60}h${mins % 60}m"
            }
            VitalMetricType.STEPS -> {
                val n = value.roundToInt()
                if (abs(n) >= 1000) {
                    val k = n / 1000f
                    if (abs(k - k.roundToInt()) < 0.05f) "${k.roundToInt()}k"
                    else String.format(Locale.US, "%.1fk", k)
                } else {
                    "$n"
                }
            }
            VitalMetricType.SPO2 -> {
                if (abs(value - value.roundToInt()) < 0.05f) "${value.roundToInt()}%"
                else String.format(Locale.US, "%.1f%%", value)
            }
            VitalMetricType.BODY_METRICS -> {
                if (abs(value - value.roundToInt()) < 0.05f) "${value.roundToInt()}"
                else String.format(Locale.US, "%.1f", value)
            }
            else -> "${value.roundToInt()}"
        }
    }

    fun formatMetricValue(
        metricType: VitalMetricType,
        value: Float,
        includeUnit: Boolean = true
    ): String {
        return when (metricType) {
            VitalMetricType.HEART_RATE, VitalMetricType.RESTING_HEART_RATE -> {
                if (includeUnit) "${value.roundToInt()} bpm" else "${value.roundToInt()}"
            }
            VitalMetricType.SPO2 -> {
                val num = if (abs(value - value.roundToInt()) < 0.05f) {
                    "${value.roundToInt()}"
                } else {
                    String.format(Locale.US, "%.1f", value)
                }
                if (includeUnit) "$num%" else num
            }
            VitalMetricType.SLEEP -> {
                val totalMin = value.roundToInt().coerceAtLeast(0)
                val h = totalMin / 60
                val m = totalMin % 60
                if (h > 0) "${h}h ${m}m" else "${m}m"
            }
            VitalMetricType.STEPS -> {
                val num = String.format(Locale.US, "%,d", value.roundToInt())
                if (includeUnit) "$num steps" else num
            }
            VitalMetricType.CALORIES_DISTANCE -> {
                val num = String.format(Locale.US, "%,d", value.roundToInt())
                if (includeUnit) "$num kcal" else num
            }
            VitalMetricType.BODY_METRICS -> {
                val num = String.format(Locale.US, "%.1f", value)
                if (includeUnit) "$num kg" else num
            }
        }
    }

    fun formatTooltipTimestamp(epochMs: Long, isHourlyView: Boolean, zoneId: ZoneId): String {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        return if (isHourlyView) TOOLTIP_FMT_DATETIME.format(zdt) else TOOLTIP_FMT_DAY.format(zdt)
    }

    fun formatRangeCaption(viewport: ChartViewport, zoneId: ZoneId): String {
        val startZdt = Instant.ofEpochMilli(viewport.startMs).atZone(zoneId)
        val endZdt = Instant.ofEpochMilli(viewport.endMs).atZone(zoneId)
        return if (viewport.spanMs <= 36L * HOUR_MS) {
            "${TOOLTIP_FMT_DATETIME.format(startZdt)} – ${TOOLTIP_FMT_DATETIME.format(endZdt)}"
        } else {
            "${TIME_FMT_DAY.format(startZdt)} – ${TIME_FMT_DAY.format(endZdt)}"
        }
    }
}
