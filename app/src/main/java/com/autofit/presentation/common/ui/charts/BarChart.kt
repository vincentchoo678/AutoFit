package com.autofit.presentation.common.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.presentation.theme.AutoFitTheme

/**
 * Canvas bar chart, 160 dp tall: Ink bars with 4 dp corners, the LAST bar at 35% alpha (the week still in
 * progress), a dashed goal line with the goal number at the right, x labels under each bar, y labels 0 and max.
 */
@Composable
fun BarChart(
    values: List<Int>,
    labels: List<String>,
    goal: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    /** Bar fill; Unspecified keeps the original Ink bars, so existing callers look the same. */
    barColor: Color = Color.Unspecified
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = AutoFitTheme.colors.TextSecondary)

    val colors = AutoFitTheme.colors
    Canvas(
        modifier
            .fillMaxWidth()
            .height(160.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        if (values.isEmpty()) return@Canvas
        val maxV = maxOf(values.max(), goal, 1)

        val topPad = 8.dp.toPx()
        val bottomPad = 22.dp.toPx() // x labels
        val leftPad = measurer.measure(maxV.toString(), labelStyle).size.width + 10.dp.toPx()
        val goalLabel = measurer.measure(goal.toString(), labelStyle)
        val rightPad = goalLabel.size.width + 8.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad
        val slot = plotW / values.size
        val barW = slot * 0.55f
        fun yFor(v: Int) = topPad + plotH * (1f - v.toFloat() / maxV)

        // y labels: 0 at the baseline, max at the top.
        val zero = measurer.measure("0", labelStyle)
        val top = measurer.measure(maxV.toString(), labelStyle)
        drawText(zero, topLeft = Offset(0f, yFor(0) - zero.size.height / 2f))
        drawText(top, topLeft = Offset(0f, yFor(maxV) - top.size.height / 2f))
        drawLine(colors.Divider, Offset(leftPad, yFor(0)), Offset(size.width - rightPad, yFor(0)), 1.dp.toPx())

        values.forEachIndexed { i, v ->
            val barH = plotH * v.toFloat() / maxV
            val x = leftPad + slot * i + (slot - barW) / 2f
            if (barH > 0f) {
                drawRoundRect(
                    color = (if (barColor == Color.Unspecified) colors.Ink else barColor).copy(alpha = if (i == values.lastIndex) 0.35f else 1f),
                    topLeft = Offset(x, yFor(v)),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
            }
            labels.getOrNull(i)?.let { text ->
                val m = measurer.measure(text, labelStyle)
                drawText(m, topLeft = Offset(leftPad + slot * i + (slot - m.size.width) / 2f, size.height - bottomPad + 6.dp.toPx()))
            }
        }

        // Dashed goal line with its number at the right.
        if (goal > 0) {
            val gy = yFor(goal)
            drawLine(
                colors.TextSecondary, Offset(leftPad, gy), Offset(size.width - rightPad, gy),
                strokeWidth = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
            drawText(goalLabel, topLeft = Offset(size.width - rightPad + 6.dp.toPx(), gy - goalLabel.size.height / 2f))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BarChartPreview() {
    AutoFitTheme {
        BarChart(
            values = listOf(2, 3, 4, 3, 0, 4, 3, 2),
            labels = listOf("14/9", "21/9", "28/9", "5/10", "12/10", "19/10", "26/10", "2/11"),
            goal = 4, contentDescription = "Example"
        )
    }
}
