package com.autofit.presentation.common.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme

/** One chart point. [highlighted] points (e.g. personal records) are drawn larger with a white centre. */
data class ChartPoint(val value: Double, val highlighted: Boolean = false)

/**
 * Minimal Compose-Canvas line chart: 200 dp tall, Ink 2 dp line, 4 dp dots, 6 dp white-centred dots for
 * highlighted points, three light grid lines, min/max y labels and first/last x labels.
 * Needs at least two points; callers show their own empty message below that.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    firstLabel: String,
    lastLabel: String,
    formatY: (Double) -> String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = AutoFitColors.TextSecondary)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        if (points.size < 2) return@Canvas
        val minV = points.minOf { it.value }
        val maxV = points.maxOf { it.value }
        val range = (maxV - minV).takeIf { it > 1e-9 } ?: 1.0

        val topPad = 8.dp.toPx()
        val bottomPad = 24.dp.toPx() // room for the x labels
        val leftPad = measurer.measure(formatY(maxV).let { if (it.length >= formatY(minV).length) it else formatY(minV) }, labelStyle)
            .size.width + 10.dp.toPx()
        val rightPad = 8.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad

        fun x(i: Int) = leftPad + plotW * i / (points.size - 1)
        fun y(v: Double) = topPad + plotH * (1f - ((v - minV) / range).toFloat())

        // Three light grid lines: top, middle, bottom.
        listOf(0f, 0.5f, 1f).forEach { f ->
            val gy = topPad + plotH * f
            drawLine(AutoFitColors.Divider, Offset(leftPad, gy), Offset(size.width - rightPad, gy), strokeWidth = 1.dp.toPx())
        }

        // Y labels: max at the top line, min at the bottom line.
        val maxLabel = measurer.measure(formatY(maxV), labelStyle)
        val minLabel = measurer.measure(formatY(minV), labelStyle)
        drawText(maxLabel, topLeft = Offset(0f, topPad - maxLabel.size.height / 2f))
        drawText(minLabel, topLeft = Offset(0f, topPad + plotH - minLabel.size.height / 2f))

        // X labels: first and last date.
        val first = measurer.measure(firstLabel, labelStyle)
        val last = measurer.measure(lastLabel, labelStyle)
        val labelY = size.height - bottomPad + 6.dp.toPx()
        drawText(first, topLeft = Offset(leftPad, labelY))
        drawText(last, topLeft = Offset(size.width - rightPad - last.size.width, labelY))

        // Line, then dots on top.
        for (i in 0 until points.size - 1) {
            drawLine(
                AutoFitColors.Ink, Offset(x(i), y(points[i].value)), Offset(x(i + 1), y(points[i + 1].value)),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
            )
        }
        points.forEachIndexed { i, p ->
            val c = Offset(x(i), y(p.value))
            if (p.highlighted) {
                drawCircle(AutoFitColors.Ink, radius = 6.dp.toPx(), center = c)
                drawCircle(Color.White, radius = 3.dp.toPx(), center = c)
            } else {
                drawCircle(AutoFitColors.Ink, radius = 4.dp.toPx(), center = c)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LineChartPreview() {
    AutoFitTheme {
        LineChart(
            points = listOf(ChartPoint(100.0), ChartPoint(104.0), ChartPoint(103.0), ChartPoint(110.0, true), ChartPoint(112.5, true)),
            firstLabel = "6 Oct", lastLabel = "3 Nov", formatY = { "%.0f".format(it) }, contentDescription = "Example chart"
        )
    }
}
