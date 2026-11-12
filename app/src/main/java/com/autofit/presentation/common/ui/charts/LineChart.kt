package com.autofit.presentation.common.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.domain.history.DateBounds
import com.autofit.domain.history.LabelBox
import com.autofit.domain.history.fractionOf
import com.autofit.domain.history.nearestIndex
import com.autofit.domain.history.readoutText
import com.autofit.domain.history.selectLabels
import com.autofit.domain.history.showPlainDots
import com.autofit.domain.history.xTicks
import com.autofit.domain.history.yAxis
import com.autofit.domain.history.yearRow
import com.autofit.presentation.theme.AutoFitTheme
import java.time.LocalDate

/**
 * One chart point. [readout] is the tooltip text without the date ("120.0 kg × 10"); [highlighted] points
 * (personal records) are always drawn as a larger ring.
 */
data class ChartPoint(val date: LocalDate, val value: Double, val readout: String, val highlighted: Boolean = false)

/**
 * Compose-Canvas line chart in the style of the Apple Health weight chart. Points sit at their date inside [bounds].
 * X labels never carry the year (it appears once per calendar-year segment in a small row at the bottom, with a thin
 * divider at each boundary). Y axis: 4 or 5 round ticks with faint grid lines. Tap or drag to scrub: a vertical line
 * snaps to the nearest point and a tooltip shows its readout with the full date. A tapped selection stays until the
 * user taps away or [selectionKey] changes (range or metric).
 * Shared by exercise progress and body measurements; callers show their own message when there is no data.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    bounds: DateBounds,
    formatY: (Double) -> String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    selectionKey: Any? = null
) {
    val colors = AutoFitTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = colors.TextSecondary)
    val yearStyle = TextStyle(fontSize = 10.sp, color = colors.TextSecondary)
    val tipStyle = TextStyle(fontSize = 12.sp, color = colors.OnInk)

    val axis = remember(points) { yAxis(points.minOfOrNull { it.value } ?: 0.0, points.maxOfOrNull { it.value } ?: 0.0) }
    val fractions = remember(points, bounds) { points.map { fractionOf(it.date, bounds) } }
    val xTicks = remember(bounds) { xTicks(bounds) }
    val years = remember(bounds) { yearRow(bounds) }
    val leftPadPx = remember(axis, formatY) {
        axis.ticks.maxOf { measurer.measure(formatY(it), labelStyle).size.width } + with(density) { 12.dp.toPx() }
    }
    val sidePadPx = with(density) { 8.dp.toPx() }
    val topPx = with(density) { TOOLTIP_AREA_DP.dp.toPx() }
    val bottomPx = with(density) { BOTTOM_AREA_DP.dp.toPx() }
    val tapRadiusPx = with(density) { 24.dp.toPx() }

    var selected by remember(selectionKey, points) { mutableStateOf<Int?>(null) }
    val selectedPoint = selected?.let { points.getOrNull(it) }
    val description = selectedPoint?.let { readoutText(it.readout, it.date, it.highlighted) } ?: contentDescription

    fun select(index: Int?) {
        if (index != null && index != selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selected = index
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(CHART_HEIGHT_DP.dp)
            .semantics { this.contentDescription = description }
            .pointerInput(points, bounds, leftPadPx) {
                val plotLeft = leftPadPx
                val plotW = size.width - leftPadPx - sidePadPx
                fun nearest(x: Float): Int? =
                    nearestIndex(fractions, ((x - plotLeft) / plotW).toDouble().coerceIn(0.0, 1.0))
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (drag != null) {
                        // Dragging scrubs.
                        select(nearest(drag.position.x))
                        horizontalDrag(drag.id) { change ->
                            change.consume()
                            select(nearest(change.position.x))
                        }
                    } else {
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed) {
                            // A tap selects the nearest session; a tap far from every session clears the selection.
                            val index = nearest(down.position.x)
                            val close = index != null && kotlin.math.abs(plotLeft + plotW * fractions[index].toFloat() - down.position.x) <= tapRadiusPx
                            select(if (close) index else null)
                        }
                    }
                }
            }
    ) {
        if (points.isEmpty()) return@Canvas
        val plotLeft = leftPadPx
        val plotRight = size.width - sidePadPx
        val plotW = plotRight - plotLeft
        val plotTop = topPx
        val plotBottom = size.height - bottomPx
        val plotH = plotBottom - plotTop
        val span = (axis.max - axis.min).takeIf { it > 1e-9 } ?: 1.0

        fun x(f: Double) = plotLeft + plotW * f.toFloat()
        fun y(v: Double) = plotTop + plotH * (1f - ((v - axis.min) / span).toFloat())

        // Faint grid line and unit label per Y tick.
        axis.ticks.forEach { t ->
            val gy = y(t)
            drawLine(colors.Divider, Offset(plotLeft, gy), Offset(plotRight, gy), strokeWidth = 1.dp.toPx())
            val label = measurer.measure(formatY(t), labelStyle)
            drawText(label, topLeft = Offset(leftPadPx - label.size.width - 6.dp.toPx(), gy - label.size.height / 2f))
        }

        // Year boundaries: a thin divider through the plot and the year row.
        years.dividers.forEach { f -> drawLine(colors.Divider, Offset(x(f), plotTop), Offset(x(f), size.height), strokeWidth = 1.dp.toPx()) }

        // X labels (day-month or month, never a year), then the small year row.
        // A label is never clipped by an edge and never closer than LABEL_GAP_DP to the previous drawn one, judged
        // on the real text width (selectLabels); the range-start month and the narrower year segment yield.
        val gap = LABEL_GAP_DP.dp.toPx()
        val labelY = plotBottom + 6.dp.toPx()
        val tickLabels = xTicks.map { measurer.measure(it.label, labelStyle) }
        val tickBoxes = xTicks.mapIndexed { i, tick ->
            val w = tickLabels[i].size.width.toFloat()
            LabelBox(x(tick.fraction) - w / 2f, w, priority = if (tick.isRangeStart) 0f else 1f)
        }
        selectLabels(tickBoxes, 0f, size.width, gap).forEach { i -> drawText(tickLabels[i], topLeft = Offset(tickBoxes[i].left, labelY)) }

        val yearY = labelY + 16.dp.toPx()
        val yearLabels = years.marks.map { measurer.measure(it.year.toString(), yearStyle) }
        val yearBoxes = years.marks.mapIndexed { i, mark ->
            val segment = (years.marks.getOrNull(i + 1)?.fraction ?: 1.0) - mark.fraction
            val left = x(mark.fraction) + if (mark.fraction == 0.0) 0f else 4.dp.toPx()
            LabelBox(left, yearLabels[i].size.width.toFloat(), priority = segment.toFloat())
        }
        selectLabels(yearBoxes, 0f, size.width, gap).forEach { i -> drawText(yearLabels[i], topLeft = Offset(yearBoxes[i].left, yearY)) }

        // Thin line, then dots on top.
        for (i in 0 until points.size - 1) {
            drawLine(
                colors.Ink, Offset(x(fractions[i]), y(points[i].value)), Offset(x(fractions[i + 1]), y(points[i + 1].value)),
                strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round
            )
        }
        // Plain dots vanish above the cap so a long history never turns into black blobs; PR rings always stay.
        val plainDots = showPlainDots(points.size)
        points.forEachIndexed { i, p ->
            val c = Offset(x(fractions[i]), y(p.value))
            when {
                i == selected -> {
                    drawCircle(colors.Ink, radius = 6.dp.toPx(), center = c)
                    drawCircle(colors.Surface, radius = 2.5.dp.toPx(), center = c)
                }
                p.highlighted -> {
                    drawCircle(colors.Surface, radius = 5.dp.toPx(), center = c)
                    drawCircle(colors.Ink, radius = 5.dp.toPx(), center = c, style = Stroke(width = 2.dp.toPx()))
                }
                plainDots -> drawCircle(colors.Ink, radius = 3.dp.toPx(), center = c)
            }
        }

        // Scrubber: vertical line and a rounded tooltip kept inside the chart.
        val sel = selected
        if (sel != null && selectedPoint != null) {
            val sx = x(fractions[sel])
            drawLine(colors.TextSecondary, Offset(sx, plotTop), Offset(sx, plotBottom), strokeWidth = 1.dp.toPx())
            val tip = measurer.measure(
                description, tipStyle, maxLines = 2,
                constraints = Constraints(maxWidth = (size.width - 8.dp.toPx()).toInt().coerceAtLeast(1))
            )
            val padX = 10.dp.toPx()
            val padY = 4.dp.toPx()
            val boxW = tip.size.width + padX * 2
            val boxH = tip.size.height + padY * 2
            val bx = (sx - boxW / 2f).coerceIn(0f, (size.width - boxW).coerceAtLeast(0f))
            drawRoundRect(colors.Ink, Offset(bx, 0f), Size(boxW, boxH), CornerRadius(10.dp.toPx()))
            drawText(tip, topLeft = Offset(bx + padX, padY))
        }
    }
}

private const val CHART_HEIGHT_DP = 250
private const val TOOLTIP_AREA_DP = 28
private const val LABEL_GAP_DP = 8
private const val BOTTOM_AREA_DP = 44

@Preview(showBackground = true)
@Composable
private fun LineChartPreview() {
    AutoFitTheme {
        val start = LocalDate.of(2026, 8, 11)
        val values = listOf(100.0, 104.0, 103.0, 110.0, 112.5)
        LineChart(
            points = values.mapIndexed { i, v -> ChartPoint(start.plusDays(i * 20L), v, "%.1f kg × 8".format(v), highlighted = i >= 3) },
            bounds = DateBounds(start, LocalDate.of(2026, 11, 10)),
            formatY = { "%.0f kg".format(it) }, contentDescription = "Example chart"
        )
    }
}
