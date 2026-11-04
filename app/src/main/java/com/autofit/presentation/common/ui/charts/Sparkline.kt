package com.autofit.presentation.common.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme

/** Tiny trend line: 48 dp tall, Ink 1.5 dp. Needs two points; a single point draws one dot. Decorative. */
@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier) {
    Canvas(modifier.height(48.dp)) {
        if (values.isEmpty()) return@Canvas
        val pad = 4.dp.toPx()
        val minV = values.min()
        val range = (values.max() - minV).takeIf { it > 1e-9 } ?: 1.0
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        fun x(i: Int) = if (values.size == 1) size.width / 2f else pad + w * i / (values.size - 1)
        fun y(v: Double) = pad + h * (1f - ((v - minV) / range).toFloat())

        if (values.size == 1) {
            drawCircle(AutoFitColors.Ink, radius = 2.5.dp.toPx(), center = Offset(x(0), y(values[0])))
            return@Canvas
        }
        val path = Path().apply {
            moveTo(x(0), y(values[0]))
            for (i in 1 until values.size) lineTo(x(i), y(values[i]))
        }
        drawPath(path, AutoFitColors.Ink, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Preview(showBackground = true)
@Composable
private fun SparklinePreview() {
    AutoFitTheme { Sparkline(listOf(79.2, 78.9, 78.6, 78.8, 78.0), Modifier.height(48.dp)) }
}
