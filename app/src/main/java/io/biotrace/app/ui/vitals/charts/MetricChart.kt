package io.biotrace.app.ui.vitals.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.biotrace.app.domain.model.ChartPoint
import io.biotrace.app.domain.model.MetricTimeRange
import io.biotrace.app.domain.model.RangeBarItem
import io.biotrace.app.domain.model.SleepStageBarItem
import io.biotrace.app.domain.model.VitalDetailUiState
import io.biotrace.app.domain.model.VitalMetricType
import io.biotrace.app.ui.theme.AppFontFamily
import io.biotrace.app.ui.theme.CardBorder
import io.biotrace.app.ui.theme.CardSurface
import io.biotrace.app.ui.theme.DividerSubtle
import io.biotrace.app.ui.theme.InnerWellSurface
import io.biotrace.app.ui.theme.NumericFontFeature
import io.biotrace.app.ui.theme.PureWhite
import io.biotrace.app.ui.theme.SleepDeepColor
import io.biotrace.app.ui.theme.SleepLightColor
import io.biotrace.app.ui.theme.SleepRemColor
import io.biotrace.app.ui.theme.TextDark
import io.biotrace.app.ui.theme.TextMuted
import io.biotrace.app.ui.theme.TextSecondary
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PlotMode {
    LINE,
    RANGE_BAR,
    VERTICAL_BAR,
    STACKED_SLEEP
}

private data class SelectedTooltip(
    val primaryText: String,
    val timestampText: String,
    val secondaryText: String? = null,
    val badgeColor: Color
)

private val SleepAwakeColor = Color(0xFFF59E0B)
private val SleepOtherColor = Color(0xFF94A3B8)

private const val ONE_HOUR_MS = 3_600_000L
private const val ONE_DAY_MS = 86_400_000L

@Composable
fun MetricChartCard(uiState: VitalDetailUiState) {
    val plotMode = remember(uiState.metricType, uiState.sleepBars, uiState.rangeBars, uiState.points) {
        when {
            uiState.metricType == VitalMetricType.SLEEP && uiState.sleepBars.isNotEmpty() -> PlotMode.STACKED_SLEEP
            uiState.rangeBars.isNotEmpty() && (uiState.metricType == VitalMetricType.STEPS || uiState.metricType == VitalMetricType.CALORIES_DISTANCE) -> PlotMode.VERTICAL_BAR
            uiState.rangeBars.isNotEmpty() -> PlotMode.RANGE_BAR
            uiState.points.isNotEmpty() -> PlotMode.LINE
            else -> null
        }
    }

    val zoneId = remember { ZoneId.systemDefault() }

    val sortedPoints = remember(uiState.points) { uiState.points.sortedBy { it.timestamp } }
    val sortedRangeBars = remember(uiState.rangeBars) { uiState.rangeBars.sortedBy { it.date } }
    val sortedSleepBars = remember(uiState.sleepBars) { uiState.sleepBars.sortedBy { it.date } }

    val isHourlyBar = (uiState.metricType == VitalMetricType.STEPS || uiState.metricType == VitalMetricType.CALORIES_DISTANCE) &&
        uiState.selectedRange == MetricTimeRange.DAY

    val fullViewport = remember(
        uiState.chartWindowStart,
        uiState.chartWindowEnd,
        uiState.selectedRange,
        sortedPoints,
        sortedRangeBars,
        sortedSleepBars,
        plotMode
    ) {
        computeFullViewport(
            windowStartMs = uiState.chartWindowStart?.toEpochMilli(),
            windowEndMs = uiState.chartWindowEnd?.toEpochMilli(),
            range = uiState.selectedRange,
            points = sortedPoints,
            rangeBars = sortedRangeBars,
            sleepBars = sortedSleepBars,
            plotMode = plotMode
        )
    }

    val minSpanMs = remember(uiState.metricType, uiState.selectedRange) {
        ChartMath.minSpanMs(uiState.metricType, uiState.selectedRange)
    }

    var viewport by remember(uiState.metricType, uiState.selectedRange, fullViewport) {
        mutableStateOf(fullViewport)
    }
    var selectedIndex by remember(uiState.metricType, uiState.selectedRange, plotMode, sortedPoints.size, sortedRangeBars.size, sortedSleepBars.size) {
        mutableStateOf<Int?>(null)
    }

    val zoom = remember(fullViewport, viewport) {
        ChartMath.zoomFactor(fullViewport, viewport)
    }
    val isZoomed = zoom > 1.03f
    val canZoomIn = viewport.spanMs > minSpanMs.coerceAtMost(fullViewport.spanMs) + 1_000L

    val timestampsMs = remember(plotMode, sortedPoints, sortedRangeBars, sortedSleepBars) {
        when (plotMode) {
            PlotMode.LINE -> sortedPoints.map { it.timestamp.toEpochMilli() }
            PlotMode.RANGE_BAR, PlotMode.VERTICAL_BAR -> sortedRangeBars.map { it.date.toEpochMilli() }
            PlotMode.STACKED_SLEEP -> sortedSleepBars.map { it.date.toEpochMilli() }
            null -> emptyList()
        }
    }

    val tooltip = remember(selectedIndex, plotMode, sortedPoints, sortedRangeBars, sortedSleepBars, uiState.metricType, isHourlyBar, zoneId) {
        buildTooltip(
            index = selectedIndex,
            plotMode = plotMode,
            metricType = uiState.metricType,
            points = sortedPoints,
            rangeBars = sortedRangeBars,
            sleepBars = sortedSleepBars,
            isHourlyBar = isHourlyBar,
            zoneId = zoneId
        )
    }

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header with zoom controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${uiState.metricType.title} Trend (${uiState.selectedRange.label})",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            plotMode == null -> "No readings in selected range"
                            isZoomed -> "Drag to pan • Tap to inspect • Double-tap reset"
                            else -> "Pinch or +/- to zoom • Drag or tap to inspect"
                        },
                        fontSize = 11.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (plotMode != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    ZoomControlPill(
                        zoom = zoom,
                        canZoomOut = isZoomed,
                        canZoomIn = canZoomIn,
                        onZoomOut = {
                            viewport = ChartMath.zoomViewport(fullViewport, viewport, 0.5f, 0.5f, minSpanMs)
                        },
                        onReset = {
                            viewport = fullViewport
                        },
                        onZoomIn = {
                            viewport = ChartMath.zoomViewport(fullViewport, viewport, 2.0f, 0.5f, minSpanMs)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (plotMode == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No time-series data available for this range.",
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
            } else {
                // Fixed-height tooltip row prevents layout jump while scrubbing
                TooltipBanner(tooltip = tooltip)

                Spacer(modifier = Modifier.height(6.dp))

                TimeScaledPlot(
                    metricType = uiState.metricType,
                    range = uiState.selectedRange,
                    plotMode = plotMode,
                    points = sortedPoints,
                    rangeBars = sortedRangeBars,
                    sleepBars = sortedSleepBars,
                    timestampsMs = timestampsMs,
                    fullViewport = fullViewport,
                    viewport = viewport,
                    minSpanMs = minSpanMs,
                    isZoomed = isZoomed,
                    isHourlyBar = isHourlyBar,
                    referenceLine = uiState.referenceLineValue,
                    referenceLineLabel = uiState.referenceLineLabel,
                    accentColor = uiState.metricType.accentColor,
                    selectedIndex = selectedIndex,
                    zoneId = zoneId,
                    onViewportChange = { viewport = it },
                    onSelectedIndexChange = { selectedIndex = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(248.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Visible time window caption
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ChartMath.formatRangeCaption(viewport, zoneId),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    if (isZoomed) {
                        Text(
                            text = "Reset view",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = uiState.metricType.accentColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { viewport = fullViewport }
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                if (plotMode == PlotMode.STACKED_SLEEP) {
                    Spacer(modifier = Modifier.height(10.dp))
                    SleepChartLegend(hasOther = sortedSleepBars.any { it.otherMinutes > 0.5f })
                }
            }
        }
    }
}

@Composable
private fun ZoomControlPill(
    zoom: Float,
    canZoomOut: Boolean,
    canZoomIn: Boolean,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
    onZoomIn: () -> Unit
) {
    Surface(
        color = InnerWellSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, DividerSubtle)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canZoomOut, onClick = onZoomOut),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Zoom out",
                    tint = if (canZoomOut) TextDark else TextMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(15.dp)
                )
            }

            Text(
                text = if (zoom < 1.05f) "1x" else String.format(Locale.US, "%.1fx", zoom),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (zoom >= 1.05f) TextDark else TextSecondary,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontFeatureSettings = NumericFontFeature
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = zoom >= 1.05f, onClick = onReset)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canZoomIn, onClick = onZoomIn),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Zoom in",
                    tint = if (canZoomIn) TextDark else TextMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun TooltipBanner(tooltip: SelectedTooltip?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (tooltip != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = tooltip.badgeColor,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = tooltip.primaryText,
                        color = PureWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontFeatureSettings = NumericFontFeature
                        ),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tooltip.timestampText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontFeatureSettings = NumericFontFeature
                    ),
                    maxLines = 1
                )
                if (!tooltip.secondaryText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• ${tooltip.secondaryText}",
                        fontSize = 10.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        } else {
            Text(
                text = "Tap any point or bar for details",
                fontSize = 11.sp,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun TimeScaledPlot(
    metricType: VitalMetricType,
    range: MetricTimeRange,
    plotMode: PlotMode,
    points: List<ChartPoint>,
    rangeBars: List<RangeBarItem>,
    sleepBars: List<SleepStageBarItem>,
    timestampsMs: List<Long>,
    fullViewport: ChartViewport,
    viewport: ChartViewport,
    minSpanMs: Long,
    isZoomed: Boolean,
    isHourlyBar: Boolean,
    referenceLine: Float?,
    referenceLineLabel: String?,
    accentColor: Color,
    selectedIndex: Int?,
    zoneId: ZoneId,
    onViewportChange: (ChartViewport) -> Unit,
    onSelectedIndexChange: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = remember {
        TextStyle(
            fontFamily = AppFontFamily,
            fontFeatureSettings = NumericFontFeature,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted
        )
    }
    val refLabelStyle = remember {
        TextStyle(
            fontFamily = AppFontFamily,
            fontFeatureSettings = NumericFontFeature,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary
        )
    }

    val currentViewport by rememberUpdatedState(viewport)
    val currentFullViewport by rememberUpdatedState(fullViewport)
    val currentIsZoomed by rememberUpdatedState(isZoomed)
    val currentTimestamps by rememberUpdatedState(timestampsMs)
    var leftGutterPx by remember { mutableFloatStateOf(110f) }
    var canvasWidthPx by remember { mutableFloatStateOf(1f) }

    // Visible values determine Y scale so zooming into a quiet/active period rescales clearly
    val visibleValues = remember(plotMode, points, rangeBars, sleepBars, viewport) {
        val marginMs = (viewport.spanMs * 0.05).toLong()
        val lo = viewport.startMs - marginMs
        val hi = viewport.endMs + marginMs
        val raw = when (plotMode) {
            PlotMode.LINE -> points.filter { it.timestamp.toEpochMilli() in lo..hi }.map { it.value }
            PlotMode.RANGE_BAR -> rangeBars.filter { it.date.toEpochMilli() in lo..hi }.flatMap { listOf(it.min, it.max) }
            PlotMode.VERTICAL_BAR -> rangeBars.filter { it.date.toEpochMilli() in lo..hi }.map { it.max }
            PlotMode.STACKED_SLEEP -> sleepBars.filter { it.date.toEpochMilli() in lo..hi }.map {
                maxOf(it.totalMinutes, it.deepMinutes + it.lightMinutes + it.remMinutes + it.awakeMinutes + it.otherMinutes)
            }
        }
        // If viewport happens to land in an empty gap, keep full dataset Y scale instead of collapsing
        raw.ifEmpty {
            when (plotMode) {
                PlotMode.LINE -> points.map { it.value }
                PlotMode.RANGE_BAR -> rangeBars.flatMap { listOf(it.min, it.max) }
                PlotMode.VERTICAL_BAR -> rangeBars.map { it.max }
                PlotMode.STACKED_SLEEP -> sleepBars.map { it.totalMinutes }
            }
        }
    }

    val yScale = remember(metricType, visibleValues, referenceLine) {
        ChartMath.scaleForMetric(metricType, visibleValues, referenceLine)
    }

    val yLabels = remember(yScale, metricType) {
        yScale.ticks.map { ChartMath.formatAxisValue(metricType, it) }
    }

    val maxYLabelWidthPx = remember(yLabels, axisLabelStyle) {
        yLabels.maxOfOrNull { textMeasurer.measure(it, axisLabelStyle).size.width } ?: 40
    }

    val timeTicks = remember(viewport, zoneId) {
        ChartMath.computeTimeTicks(viewport.startMs, viewport.endMs, zoneId, maxTicks = 5)
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { canvasWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(fullViewport, minSpanMs) {
                detectTapGestures(
                    onTap = { offset ->
                        val plotLeft = leftGutterPx
                        val plotW = (canvasWidthPx - plotLeft).coerceAtLeast(1f)
                        if (offset.x < plotLeft) return@detectTapGestures
                        val ts = ChartMath.timestampForX(offset.x - plotLeft, currentViewport, plotW)
                        val maxDist = (currentViewport.spanMs / 10L).coerceAtLeast(1L)
                        val nearest = ChartMath.findNearestIndex(ts, currentTimestamps, maxDist)
                        onSelectedIndexChange(nearest)
                    },
                    onDoubleTap = { offset ->
                        val plotLeft = leftGutterPx
                        val plotW = (canvasWidthPx - plotLeft).coerceAtLeast(1f)
                        val anchorFraction = ((offset.x - plotLeft) / plotW).coerceIn(0f, 1f)
                        if (currentIsZoomed) {
                            onViewportChange(currentFullViewport)
                        } else {
                            onViewportChange(
                                ChartMath.zoomViewport(
                                    full = currentFullViewport,
                                    current = currentViewport,
                                    zoomFactor = 2.5f,
                                    anchorFraction = anchorFraction,
                                    minSpanMs = minSpanMs
                                )
                            )
                        }
                    }
                )
            }
            .pointerInput(fullViewport, minSpanMs) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val touchSlop = viewConfiguration.touchSlop
                    var gestureMode = 0 // 0 = undecided, 1 = horizontal, 2 = pinch
                    var totalDx = 0f
                    var totalDy = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        val plotLeft = leftGutterPx
                        val plotW = (canvasWidthPx - plotLeft).coerceAtLeast(1f)

                        if (pressed.size >= 2) {
                            gestureMode = 2
                            val zoomChange = event.calculateZoom()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (abs(zoomChange - 1f) > 0.005f) {
                                val anchorFraction = ((centroid.x - plotLeft) / plotW).coerceIn(0f, 1f)
                                onViewportChange(
                                    ChartMath.zoomViewport(
                                        full = currentFullViewport,
                                        current = currentViewport,
                                        zoomFactor = zoomChange,
                                        anchorFraction = anchorFraction,
                                        minSpanMs = minSpanMs
                                    )
                                )
                                event.changes.forEach { it.consume() }
                            }
                        } else if (gestureMode != 2) {
                            val change = pressed.first()
                            val delta = change.positionChange()
                            if (gestureMode == 0) {
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                    if (abs(totalDx) > abs(totalDy) * 1.15f) {
                                        gestureMode = 1
                                    } else {
                                        // Vertical scroll — let LazyColumn handle it
                                        break
                                    }
                                }
                            }
                            if (gestureMode == 1 && change.position.x >= plotLeft) {
                                change.consume()
                                if (currentIsZoomed) {
                                    val deltaFraction = -delta.x / plotW
                                    onViewportChange(
                                        ChartMath.panViewport(
                                            full = currentFullViewport,
                                            current = currentViewport,
                                            deltaFraction = deltaFraction
                                        )
                                    )
                                } else {
                                    val ts = ChartMath.timestampForX(
                                        x = change.position.x - plotLeft,
                                        viewport = currentViewport,
                                        plotWidth = plotW
                                    )
                                    val maxDist = (currentViewport.spanMs / 6L).coerceAtLeast(1L)
                                    onSelectedIndexChange(
                                        ChartMath.findNearestIndex(ts, currentTimestamps, maxDist)
                                    )
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (gestureMode == 0 && down.pressed) {
                        // noop — handled by detectTapGestures
                    }
                }
            }
    ) {
        val labelGapPx = 8.dp.toPx()
        val topPadPx = 8.dp.toPx()
        val rightPadPx = 8.dp.toPx()
        val hasMultilineX = timeTicks.any { it.label.contains('\n') }
        val xAxisHeightPx = if (hasMultilineX) 34.dp.toPx() else 22.dp.toPx()

        val computedLeftGutter = (maxYLabelWidthPx + labelGapPx + 4.dp.toPx()).coerceAtLeast(36.dp.toPx())
        leftGutterPx = computedLeftGutter

        val plotLeft = computedLeftGutter
        val plotRight = (size.width - rightPadPx).coerceAtLeast(plotLeft + 1f)
        val plotTop = topPadPx
        val plotBottom = (size.height - xAxisHeightPx).coerceAtLeast(plotTop + 1f)
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        fun yForValue(v: Float): Float {
            val ratio = (v - yScale.min) / yScale.span
            return plotBottom - ratio * plotH
        }

        // 1. Horizontal gridlines & Y-axis labels
        val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        yScale.ticks.forEachIndexed { idx, tickValue ->
            val y = yForValue(tickValue)
            val isBaseline = idx == 0
            drawLine(
                color = if (isBaseline) Color(0xFFCBD5E1) else Color(0xFFE2E8F0),
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = if (isBaseline) 1.dp.toPx() else 0.8.dp.toPx(),
                pathEffect = if (isBaseline) null else gridDash
            )

            val label = yLabels[idx]
            val measured = textMeasurer.measure(label, axisLabelStyle)
            val labelY = (y - measured.size.height / 2f).coerceIn(0f, plotBottom - measured.size.height / 2f)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(plotLeft - labelGapPx - measured.size.width, labelY)
            )
        }

        // 2. X-axis ticks & labels
        var lastLabelRightPx = Float.NEGATIVE_INFINITY
        timeTicks.forEach { tick ->
            val x = plotLeft + ChartMath.xForTimestamp(tick.epochMs, viewport, plotW)
            if (x in plotLeft..plotRight) {
                drawLine(
                    color = Color(0xFFCBD5E1),
                    start = Offset(x, plotBottom),
                    end = Offset(x, plotBottom + 4.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                val measured = textMeasurer.measure(
                    text = tick.label,
                    style = axisLabelStyle.copy(textAlign = TextAlign.Center)
                )
                val labelLeft = (x - measured.size.width / 2f)
                    .coerceIn(plotLeft, (plotRight - measured.size.width).coerceAtLeast(plotLeft))
                // Skip overlapping tick labels
                if (labelLeft > lastLabelRightPx + 6.dp.toPx()) {
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(labelLeft, plotBottom + 6.dp.toPx())
                    )
                    lastLabelRightPx = labelLeft + measured.size.width
                }
            }
        }

        // 3. Plot series inside clipped rectangle
        clipRect(left = plotLeft, top = plotTop - 2.dp.toPx(), right = plotRight, bottom = plotBottom + 2.dp.toPx()) {
            when (plotMode) {
                PlotMode.LINE -> drawLineSeries(
                    points = points,
                    viewport = viewport,
                    plotLeft = plotLeft,
                    plotTop = plotTop,
                    plotBottom = plotBottom,
                    plotW = plotW,
                    yForValue = ::yForValue,
                    accentColor = accentColor,
                    range = range,
                    selectedIndex = selectedIndex
                )
                PlotMode.RANGE_BAR -> drawRangeBars(
                    bars = rangeBars,
                    viewport = viewport,
                    plotLeft = plotLeft,
                    plotW = plotW,
                    yForValue = ::yForValue,
                    accentColor = accentColor,
                    selectedIndex = selectedIndex
                )
                PlotMode.VERTICAL_BAR -> drawVerticalBars(
                    bars = rangeBars,
                    viewport = viewport,
                    plotLeft = plotLeft,
                    plotBottom = plotBottom,
                    plotW = plotW,
                    bucketMs = if (isHourlyBar) ONE_HOUR_MS else ONE_DAY_MS,
                    yForValue = ::yForValue,
                    accentColor = accentColor,
                    selectedIndex = selectedIndex
                )
                PlotMode.STACKED_SLEEP -> drawSleepBars(
                    bars = sleepBars,
                    viewport = viewport,
                    plotLeft = plotLeft,
                    plotBottom = plotBottom,
                    plotW = plotW,
                    yForValue = ::yForValue,
                    plotH = plotH,
                    ySpan = yScale.span,
                    yMin = yScale.min,
                    selectedIndex = selectedIndex
                )
            }

            // Selected vertical crosshair line
            selectedIndex?.let { idx ->
                val ts = timestampsMs.getOrNull(idx)
                if (ts != null) {
                    val x = plotLeft + ChartMath.xForTimestamp(ts, viewport, plotW)
                    if (x in plotLeft..plotRight) {
                        drawLine(
                            color = TextDark.copy(alpha = 0.45f),
                            start = Offset(x, plotTop),
                            end = Offset(x, plotBottom),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                        )
                    }
                }
            }

            // Reference / goal line drawn inside plot bounds with inline pill label
            if (referenceLine != null && referenceLine in yScale.min..yScale.max) {
                val refY = yForValue(referenceLine)
                val refColor = if (metricType == VitalMetricType.SLEEP) Color(0xFF6366F1) else Color(0xFF64748B)
                drawLine(
                    color = refColor.copy(alpha = 0.85f),
                    start = Offset(plotLeft, refY),
                    end = Offset(plotRight, refY),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
                if (!referenceLineLabel.isNullOrBlank()) {
                    val measured = textMeasurer.measure(referenceLineLabel, refLabelStyle.copy(color = refColor))
                    val padH = 4.dp.toPx()
                    val padV = 1.dp.toPx()
                    val bgW = measured.size.width + padH * 2
                    val bgH = measured.size.height + padV * 2
                    val bgLeft = (plotRight - bgW - 2.dp.toPx()).coerceAtLeast(plotLeft)
                    val bgTop = (refY - bgH - 2.dp.toPx()).coerceAtLeast(plotTop)
                    drawRoundRect(
                        color = PureWhite.copy(alpha = 0.92f),
                        topLeft = Offset(bgLeft, bgTop),
                        size = Size(bgW, bgH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(bgLeft + padH, bgTop + padV)
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLineSeries(
    points: List<ChartPoint>,
    viewport: ChartViewport,
    plotLeft: Float,
    plotTop: Float,
    plotBottom: Float,
    plotW: Float,
    yForValue: (Float) -> Float,
    accentColor: Color,
    range: MetricTimeRange,
    selectedIndex: Int?
) {
    if (points.isEmpty()) return

    // Break line across large sensor gaps on DAY heart rate so missing intervals are visible
    val gapThresholdMs = when (range) {
        MetricTimeRange.DAY -> 2L * ONE_HOUR_MS
        else -> Long.MAX_VALUE
    }

    val segments = mutableListOf<MutableList<Int>>()
    points.forEachIndexed { idx, p ->
        val ts = p.timestamp.toEpochMilli()
        val prevTs = points.getOrNull(idx - 1)?.timestamp?.toEpochMilli()
        if (prevTs == null || ts - prevTs > gapThresholdMs) {
            segments.add(mutableListOf(idx))
        } else {
            segments.last().add(idx)
        }
    }

    val visibleCount = points.count { it.timestamp.toEpochMilli() in viewport.startMs..viewport.endMs }
    val drawDots = visibleCount <= 50

    segments.forEach { segIndices ->
        if (segIndices.size >= 2) {
            val linePath = Path()
            val fillPath = Path()

            segIndices.forEachIndexed { pos, ptIdx ->
                val p = points[ptIdx]
                val x = plotLeft + ChartMath.xForTimestamp(p.timestamp.toEpochMilli(), viewport, plotW)
                val y = yForValue(p.value)
                if (pos == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, plotBottom)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (pos == segIndices.lastIndex) {
                    fillPath.lineTo(x, plotBottom)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.2f), accentColor.copy(alpha = 0.02f)),
                    startY = plotTop,
                    endY = plotBottom
                )
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(
                    width = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }

    points.forEachIndexed { idx, p ->
        val ts = p.timestamp.toEpochMilli()
        if (ts < viewport.startMs - viewport.spanMs / 2 || ts > viewport.endMs + viewport.spanMs / 2) return@forEachIndexed
        val isSingleInSegment = segments.any { it.size == 1 && it[0] == idx }
        if (drawDots || isSingleInSegment || idx == selectedIndex) {
            val x = plotLeft + ChartMath.xForTimestamp(ts, viewport, plotW)
            val y = yForValue(p.value)
            val color = p.color ?: accentColor
            if (idx == selectedIndex) {
                drawCircle(color = PureWhite, radius = 6.5.dp.toPx(), center = Offset(x, y))
                drawCircle(color = color, radius = 4.5.dp.toPx(), center = Offset(x, y))
            } else {
                drawCircle(color = PureWhite, radius = 3.5.dp.toPx(), center = Offset(x, y))
                drawCircle(color = color, radius = 2.5.dp.toPx(), center = Offset(x, y))
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRangeBars(
    bars: List<RangeBarItem>,
    viewport: ChartViewport,
    plotLeft: Float,
    plotW: Float,
    yForValue: (Float) -> Float,
    accentColor: Color,
    selectedIndex: Int?
) {
    val pxPerDay = plotW * (ONE_DAY_MS.toFloat() / viewport.spanMs.toFloat())
    val barWidth = (pxPerDay * 0.48f).coerceIn(4.dp.toPx(), 20.dp.toPx())

    bars.forEachIndexed { idx, bar ->
        val ts = bar.date.toEpochMilli()
        val x = plotLeft + ChartMath.xForTimestamp(ts, viewport, plotW)
        if (x + barWidth < plotLeft || x - barWidth > plotLeft + plotW) return@forEachIndexed

        val topY = yForValue(bar.max)
        val bottomY = yForValue(bar.min)
        val avgY = yForValue(bar.avg)
        val isSelected = idx == selectedIndex
        val color = bar.color ?: accentColor

        drawRoundRect(
            color = color.copy(alpha = if (isSelected) 0.55f else 0.28f),
            topLeft = Offset(x - barWidth / 2f, topY),
            size = Size(barWidth, (bottomY - topY).coerceAtLeast(barWidth)),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
        )
        drawCircle(
            color = PureWhite,
            radius = (barWidth * 0.42f + 1.5.dp.toPx()).coerceAtLeast(4.dp.toPx()),
            center = Offset(x, avgY)
        )
        drawCircle(
            color = color,
            radius = (barWidth * 0.42f).coerceAtLeast(2.8.dp.toPx()),
            center = Offset(x, avgY)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVerticalBars(
    bars: List<RangeBarItem>,
    viewport: ChartViewport,
    plotLeft: Float,
    plotBottom: Float,
    plotW: Float,
    bucketMs: Long,
    yForValue: (Float) -> Float,
    accentColor: Color,
    selectedIndex: Int?
) {
    val pxPerBucket = plotW * (bucketMs.toFloat() / viewport.spanMs.toFloat())
    val barWidth = (pxPerBucket * 0.68f).coerceIn(3.dp.toPx(), 28.dp.toPx())
    val corner = (barWidth * 0.3f).coerceAtMost(6.dp.toPx())

    bars.forEachIndexed { idx, bar ->
        if (bar.max <= 0f) return@forEachIndexed
        val ts = bar.date.toEpochMilli()
        val x = plotLeft + ChartMath.xForTimestamp(ts, viewport, plotW)
        if (x + barWidth < plotLeft || x - barWidth > plotLeft + plotW) return@forEachIndexed

        val topY = yForValue(bar.max)
        val height = (plotBottom - topY).coerceAtLeast(2.dp.toPx())
        val isSelected = idx == selectedIndex
        val baseColor = bar.color ?: accentColor
        val color = if (isSelected) baseColor else baseColor.copy(alpha = 0.82f)

        drawRoundRect(
            color = color,
            topLeft = Offset(x - barWidth / 2f, plotBottom - height),
            size = Size(barWidth, height),
            cornerRadius = CornerRadius(corner, corner)
        )
        if (isSelected) {
            drawRoundRect(
                color = TextDark,
                topLeft = Offset(x - barWidth / 2f, plotBottom - height),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSleepBars(
    bars: List<SleepStageBarItem>,
    viewport: ChartViewport,
    plotLeft: Float,
    plotBottom: Float,
    plotW: Float,
    yForValue: (Float) -> Float,
    plotH: Float,
    ySpan: Float,
    yMin: Float,
    selectedIndex: Int?
) {
    val pxPerDay = plotW * (ONE_DAY_MS.toFloat() / viewport.spanMs.toFloat())
    val barWidth = (pxPerDay * 0.56f).coerceIn(6.dp.toPx(), 30.dp.toPx())

    bars.forEachIndexed { idx, bar ->
        val ts = bar.date.toEpochMilli()
        val x = plotLeft + ChartMath.xForTimestamp(ts, viewport, plotW)
        if (x + barWidth < plotLeft || x - barWidth > plotLeft + plotW) return@forEachIndexed

        val isSelected = idx == selectedIndex
        val alpha = if (selectedIndex == null || isSelected) 1f else 0.55f
        val segments = listOf(
            bar.deepMinutes to SleepDeepColor,
            bar.remMinutes to SleepRemColor,
            bar.lightMinutes to SleepLightColor,
            bar.awakeMinutes to SleepAwakeColor,
            bar.otherMinutes to SleepOtherColor
        )

        var currentY = plotBottom
        segments.forEach { (minutes, color) ->
            if (minutes <= 0f) return@forEach
            val segHeight = ((minutes / ySpan) * plotH).coerceAtLeast(1f)
            val segTop = currentY - segHeight
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(x - barWidth / 2f, segTop),
                size = Size(barWidth, segHeight),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            currentY = segTop
        }

        if (isSelected) {
            val topY = yForValue(
                maxOf(bar.totalMinutes, bar.deepMinutes + bar.remMinutes + bar.lightMinutes + bar.awakeMinutes + bar.otherMinutes)
            ).coerceAtMost(currentY)
            drawRoundRect(
                color = TextDark,
                topLeft = Offset(x - barWidth / 2f, topY),
                size = Size(barWidth, (plotBottom - topY).coerceAtLeast(2f)),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
}

@Composable
private fun SleepChartLegend(hasOther: Boolean) {
    val items = buildList {
        add("Deep" to SleepDeepColor)
        add("REM" to SleepRemColor)
        add("Light" to SleepLightColor)
        add("Awake" to SleepAwakeColor)
        if (hasOther) add("Other" to SleepOtherColor)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun computeFullViewport(
    windowStartMs: Long?,
    windowEndMs: Long?,
    range: MetricTimeRange,
    points: List<ChartPoint>,
    rangeBars: List<RangeBarItem>,
    sleepBars: List<SleepStageBarItem>,
    plotMode: PlotMode?
): ChartViewport {
    if (windowStartMs != null && windowEndMs != null && windowEndMs > windowStartMs) {
        return ChartViewport(windowStartMs, windowEndMs)
    }

    val timestamps = when (plotMode) {
        PlotMode.LINE -> points.map { it.timestamp.toEpochMilli() }
        PlotMode.RANGE_BAR, PlotMode.VERTICAL_BAR -> rangeBars.map { it.date.toEpochMilli() }
        PlotMode.STACKED_SLEEP -> sleepBars.map { it.date.toEpochMilli() }
        null -> emptyList()
    }

    if (timestamps.isEmpty()) {
        val now = System.currentTimeMillis()
        return ChartViewport(now - range.days * ONE_DAY_MS, now)
    }

    val minTs = timestamps.minOrNull()!!
    val maxTs = timestamps.maxOrNull()!!
    if (maxTs <= minTs) {
        val pad = if (range == MetricTimeRange.DAY) 6L * ONE_HOUR_MS else 12L * ONE_HOUR_MS
        return ChartViewport(minTs - pad, maxTs + pad)
    }

    val pad = ((maxTs - minTs) * 0.04).toLong().coerceAtLeast(if (range == MetricTimeRange.DAY) 30L * 60_000L else 6L * ONE_HOUR_MS)
    return ChartViewport(minTs - pad, maxTs + pad)
}

private fun buildTooltip(
    index: Int?,
    plotMode: PlotMode?,
    metricType: VitalMetricType,
    points: List<ChartPoint>,
    rangeBars: List<RangeBarItem>,
    sleepBars: List<SleepStageBarItem>,
    isHourlyBar: Boolean,
    zoneId: ZoneId
): SelectedTooltip? {
    if (index == null || plotMode == null) return null
    return when (plotMode) {
        PlotMode.LINE -> {
            val p = points.getOrNull(index) ?: return null
            SelectedTooltip(
                primaryText = ChartMath.formatMetricValue(metricType, p.value, includeUnit = true),
                timestampText = ChartMath.formatTooltipTimestamp(p.timestamp.toEpochMilli(), isHourlyView = true, zoneId = zoneId),
                secondaryText = p.note,
                badgeColor = p.color ?: metricType.accentColor
            )
        }
        PlotMode.RANGE_BAR -> {
            val b = rangeBars.getOrNull(index) ?: return null
            SelectedTooltip(
                primaryText = "${b.avg.roundToInt()} bpm avg",
                timestampText = ChartMath.formatTooltipTimestamp(b.date.toEpochMilli(), isHourlyView = false, zoneId = zoneId),
                secondaryText = "Min ${b.min.roundToInt()} • Max ${b.max.roundToInt()}",
                badgeColor = b.color ?: metricType.accentColor
            )
        }
        PlotMode.VERTICAL_BAR -> {
            val b = rangeBars.getOrNull(index) ?: return null
            SelectedTooltip(
                primaryText = ChartMath.formatMetricValue(metricType, b.max, includeUnit = true),
                timestampText = ChartMath.formatTooltipTimestamp(b.date.toEpochMilli(), isHourlyView = isHourlyBar, zoneId = zoneId),
                secondaryText = null,
                badgeColor = b.color ?: metricType.accentColor
            )
        }
        PlotMode.STACKED_SLEEP -> {
            val s = sleepBars.getOrNull(index) ?: return null
            val detail = buildList {
                if (s.deepMinutes > 0) add("D ${s.deepMinutes.roundToInt()}m")
                if (s.remMinutes > 0) add("R ${s.remMinutes.roundToInt()}m")
                if (s.lightMinutes > 0) add("L ${s.lightMinutes.roundToInt()}m")
                if (s.awakeMinutes > 0) add("A ${s.awakeMinutes.roundToInt()}m")
            }.joinToString(" • ")
            SelectedTooltip(
                primaryText = ChartMath.formatMetricValue(metricType, s.totalMinutes, includeUnit = true),
                timestampText = ChartMath.formatTooltipTimestamp(s.date.toEpochMilli(), isHourlyView = false, zoneId = zoneId),
                secondaryText = detail.ifEmpty { null },
                badgeColor = metricType.accentColor
            )
        }
    }
}
