package com.autofit.presentation.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.workout.PlateResult
import com.autofit.domain.workout.platesPerSide
import com.autofit.presentation.common.format.formatKg
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.StepperButton
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import java.math.BigDecimal

// ---- pure text (JVM-tested) ----

/** 25.0 -> "25", 2.5 -> "2.5", 1.25 -> "1.25". */
fun formatPlate(kg: Double): String = BigDecimal.valueOf(kg).stripTrailingZeros().toPlainString()

/** "25 + 5 + 2.5", or "No plates" for the empty bar. */
fun plateList(perSide: List<Double>): String =
    if (perSide.isEmpty()) "No plates" else perSide.joinToString(" + ") { formatPlate(it) }

/** "Closest you can load: 82.5 kg or 85 kg" (just one load when nothing heavier exists). */
fun closestLine(result: PlateResult): String {
    val lighter = "${formatPlate(result.loaded)} kg"
    val heavier = result.nextUp?.let { " or ${formatPlate(it.loaded)} kg" }.orEmpty()
    return "Closest you can load: $lighter$heavier"
}

// ---- sheet ----

@Composable
fun PlatesSheet(
    targetKg: Double,
    barKg: Double,
    plates: List<Double>,
    onTargetChange: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    AutoFitSheet(onDismiss = onDismiss) {
        PlatesContent(targetKg, barKg, plates, onTargetChange)
    }
}

@Composable
fun PlatesContent(targetKg: Double, barKg: Double, plates: List<Double>, onTargetChange: (Double) -> Unit) {
    val result = platesPerSide(targetKg, barKg, plates)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Plates for ${formatKg(targetKg)} kg", style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StepperButton("−", "Lower the weight", {
                onTargetChange((targetKg - AutoFitConstants.PLATE_TARGET_STEP_KG).coerceAtLeast(0.0))
            }, enabled = targetKg > 0)
            Text(formatKg(targetKg) + " kg", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(96.dp), textAlign = TextAlign.Center)
            StepperButton("+", "Raise the weight", { onTargetChange(targetKg + AutoFitConstants.PLATE_TARGET_STEP_KG) }, enabled = true)
        }
        Text("Bar ${formatPlate(barKg)} kg", style = MaterialTheme.typography.labelMedium)

        when {
            result.lighterThanBar -> Text("Lighter than the bar", style = MaterialTheme.typography.bodyLarge)
            result.exact -> {
                if (result.perSide.isEmpty()) Text("Empty bar", style = MaterialTheme.typography.bodyLarge)
                else Text("Each side: ${plateList(result.perSide)}", style = MaterialTheme.typography.bodyLarge)
                PlateDiagram(result.perSide)
            }
            else -> {
                Text(closestLine(result), style = MaterialTheme.typography.bodyLarge)
                LoadOption("${formatPlate(result.loaded)} kg", result)
                result.nextUp?.let { LoadOption("${formatPlate(it.loaded)} kg", it) }
            }
        }
    }
}

@Composable
private fun LoadOption(label: String, result: PlateResult) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label, each side: ${plateList(result.perSide)}", style = MaterialTheme.typography.bodyMedium, color = AutoFitColors.TextBody)
        PlateDiagram(result.perSide)
    }
}

/** Plates as Ink rectangles (height scales with weight) mirrored on both sides of a bar line. */
@Composable
fun PlateDiagram(perSide: List<Double>, modifier: Modifier = Modifier) {
    val maxPlate = (perSide.maxOrNull() ?: 25.0).coerceAtLeast(1.0)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(84.dp)
            .semantics { contentDescription = "Plates on each side: ${plateList(perSide)}" }
    ) {
        val midY = size.height / 2
        val barStroke = 4.dp.toPx()
        // The bar runs the full width; plates sit on its two sleeves, heaviest nearest the middle.
        drawLine(AutoFitColors.TextSecondary, Offset(0f, midY), Offset(size.width, midY), strokeWidth = barStroke)
        val plateW = 10.dp.toPx()
        val gap = 3.dp.toPx()
        val startOffset = 18.dp.toPx()
        perSide.forEachIndexed { i, kg ->
            val h = (28.dp.toPx() + (size.height - 36.dp.toPx()) * (kg / maxPlate).toFloat()).coerceAtMost(size.height)
            val xRight = size.width / 2 + startOffset + i * (plateW + gap)
            val xLeft = size.width / 2 - startOffset - plateW - i * (plateW + gap)
            listOf(xLeft, xRight).forEach { x ->
                drawRoundRect(AutoFitColors.Ink, Offset(x, midY - h / 2), Size(plateW, h), CornerRadius(2.dp.toPx()))
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 520)
@Composable
private fun PlatesPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp)) {
            PlatesContent(84.0, 20.0, AutoFitConstants.DEFAULT_PLATES_KG, {})
        }
    }
}
