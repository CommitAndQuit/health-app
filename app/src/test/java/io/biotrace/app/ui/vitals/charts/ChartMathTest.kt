package io.biotrace.app.ui.vitals.charts

import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.VitalMetricType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ChartMathTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun `spo2 scale caps at 100 and includes 95 reference line`() {
        val scale = ChartMath.scaleForMetric(
            metricType = VitalMetricType.SPO2,
            values = listOf(97f, 98f, 99f),
            referenceLine = 95f
        )
        assertTrue("Expected max <= 100, got ${scale.max}", scale.max <= 100f)
        assertTrue("Expected 95 inside scale [${scale.min}, ${scale.max}]", 95f in scale.min..scale.max)
        assertTrue(scale.ticks.size >= 2)
    }

    @Test
    fun `steps scale starts at zero and includes 8000 goal even when values are low`() {
        val scale = ChartMath.scaleForMetric(
            metricType = VitalMetricType.STEPS,
            values = listOf(1200f, 2400f),
            referenceLine = 8000f
        )
        assertEquals(0f, scale.min, 0.01f)
        assertTrue("Expected max >= 8000, got ${scale.max}", scale.max >= 8000f)
    }

    @Test
    fun `sleep scale uses hour-aligned ticks starting at zero`() {
        val scale = ChartMath.scaleForMetric(
            metricType = VitalMetricType.SLEEP,
            values = listOf(360f, 410f, 460f),
            referenceLine = 420f
        )
        assertEquals(0f, scale.min, 0.01f)
        assertTrue(scale.max >= 420f)
        assertTrue(scale.ticks.all { it % 60f == 0f || it % 30f == 0f })
    }

    @Test
    fun `flat single point scale avoids zero span`() {
        val scale = ChartMath.computeNiceYScale(
            values = listOf(72f),
            forceZeroBaseline = false
        )
        assertTrue(scale.max > scale.min)
        assertTrue(72f in scale.min..scale.max)
    }

    @Test
    fun `zoomViewport respects bounds and preserves anchor timestamp`() {
        val full = ChartViewport(startMs = 0L, endMs = 100_000L)
        val anchor = 0.25f
        val zoomed = ChartMath.zoomViewport(
            full = full,
            current = full,
            zoomFactor = 2f,
            anchorFraction = anchor,
            minSpanMs = 10_000L
        )
        assertEquals(50_000L, zoomed.spanMs)
        assertEquals(12_500L, zoomed.startMs)
        assertEquals(62_500L, zoomed.endMs)
        assertEquals(2f, ChartMath.zoomFactor(full, zoomed), 0.01f)
    }

    @Test
    fun `zoomViewport clamps to minSpanMs and never exceeds full range`() {
        val full = ChartViewport(startMs = 0L, endMs = 100_000L)
        val overZoomedIn = ChartMath.zoomViewport(
            full = full,
            current = full,
            zoomFactor = 1000f,
            anchorFraction = 0.5f,
            minSpanMs = 10_000L
        )
        assertEquals(10_000L, overZoomedIn.spanMs)

        val overZoomedOut = ChartMath.zoomViewport(
            full = full,
            current = overZoomedIn,
            zoomFactor = 0.01f,
            anchorFraction = 0.5f,
            minSpanMs = 10_000L
        )
        assertEquals(full, overZoomedOut)
    }

    @Test
    fun `panViewport clamps strictly within full bounds`() {
        val full = ChartViewport(startMs = 0L, endMs = 100_000L)
        val current = ChartViewport(startMs = 10_000L, endMs = 30_000L)

        val pannedLeft = ChartMath.panViewport(full, current, deltaFraction = -2f)
        assertEquals(0L, pannedLeft.startMs)
        assertEquals(20_000L, pannedLeft.endMs)

        val pannedRight = ChartMath.panViewport(full, current, deltaFraction = 10f)
        assertEquals(80_000L, pannedRight.startMs)
        assertEquals(100_000L, pannedRight.endMs)
    }

    @Test
    fun `time ticks adapt cleanly across hour day week and 90-day spans`() {
        val base = Instant.parse("2026-12-01T00:00:00Z").toEpochMilli()

        val hourTicks = ChartMath.computeTimeTicks(base, base + 2 * 3_600_000L, utc, maxTicks = 5)
        assertTrue(hourTicks.isNotEmpty())
        assertTrue(hourTicks.all { it.label.contains(":") })

        val dayTicks = ChartMath.computeTimeTicks(base, base + 86_400_000L, utc, maxTicks = 5)
        assertTrue(dayTicks.size in 2..6)
        assertTrue(dayTicks.all { it.label.contains(":") })

        val weekTicks = ChartMath.computeTimeTicks(base, base + 7 * 86_400_000L, utc, maxTicks = 5)
        assertTrue(weekTicks.size in 2..6)
        assertTrue(weekTicks.all { !it.label.contains(":") })

        val quarterTicks = ChartMath.computeTimeTicks(base, base + 90L * 86_400_000L, utc, maxTicks = 5)
        assertTrue(quarterTicks.size in 2..6)
    }

    @Test
    fun `findNearestIndex locates closest irregular timestamp and honors maxDistance`() {
        val timestamps = listOf(1000L, 1200L, 10_000L, 50_000L)
        assertEquals(1, ChartMath.findNearestIndex(1300L, timestamps, maxDistanceMs = 500L))
        assertEquals(2, ChartMath.findNearestIndex(9_900L, timestamps, maxDistanceMs = 500L))
        assertNull(ChartMath.findNearestIndex(30_000L, timestamps, maxDistanceMs = 1_000L))
        assertNotNull(ChartMath.findNearestIndex(30_000L, timestamps, maxDistanceMs = 25_000L))
        assertNull(ChartMath.findNearestIndex(1000L, emptyList()))
    }

    @Test
    fun `metric formatting preserves units and precision`() {
        assertEquals("72.4 kg", ChartMath.formatMetricValue(VitalMetricType.BODY_METRICS, 72.42f, true))
        assertEquals("98%", ChartMath.formatMetricValue(VitalMetricType.SPO2, 98f, true))
        assertEquals("97.5%", ChartMath.formatMetricValue(VitalMetricType.SPO2, 97.5f, true))
        assertEquals("8,420 steps", ChartMath.formatMetricValue(VitalMetricType.STEPS, 8420f, true))
        assertEquals("8k", ChartMath.formatAxisValue(VitalMetricType.STEPS, 8000f))
        assertEquals("7h 15m", ChartMath.formatMetricValue(VitalMetricType.SLEEP, 435f, true))
        assertEquals("7h", ChartMath.formatAxisValue(VitalMetricType.SLEEP, 420f))
        assertEquals("68 bpm", ChartMath.formatMetricValue(VitalMetricType.HEART_RATE, 68f, true))
    }

    @Test
    fun `minSpanMs scales with range`() {
        assertTrue(
            ChartMath.minSpanMs(VitalMetricType.HEART_RATE, MetricTimeRange.DAY) <
                ChartMath.minSpanMs(VitalMetricType.HEART_RATE, MetricTimeRange.WEEK)
        )
        assertTrue(
            ChartMath.minSpanMs(VitalMetricType.HEART_RATE, MetricTimeRange.WEEK) <
                ChartMath.minSpanMs(VitalMetricType.HEART_RATE, MetricTimeRange.THREE_MONTHS)
        )
    }
}
