package com.autofit.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.unit.dp
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.PreviewCell
import com.autofit.domain.readiness.ScenarioPreviewResult
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.workout.formatPlate

/** What the debug-only "Demo mode" section needs. Null in release builds, so the section is not drawn at all. */
data class DemoModeUi(
    val selected: DemoScenario,
    val preview: ScenarioPreviewResult?,
    val onSelect: (DemoScenario) -> Unit
)

private val PreviewColumns = listOf(DemoScenario.GREEN, DemoScenario.YELLOW, DemoScenario.RED, DemoScenario.DELOAD)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DemoModeSection(demo: DemoModeUi) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Demo mode", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DemoScenario.entries.forEach { s ->
                ChoiceChip(
                    s.label, selected = demo.selected == s, onClick = { demo.onSelect(s) },
                    modifier = Modifier.testTag(TestTags.demo(s.name.lowercase()))
                )
            }
        }
        Text(
            "Replaces heart-rate and effort signals with sample values. The real AutoFit maths runs on them. " +
                "Nothing is saved to readiness history.",
            style = MaterialTheme.typography.labelMedium
        )
        ScenarioPreviewCard(demo.preview)
    }
}

/** The centrepiece: the same exercises prescribed under each scenario, side by side. */
@Composable
private fun ScenarioPreviewCard(preview: ScenarioPreviewResult?) {
    Text("Scenario preview", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
    when (preview) {
        null -> Text("Loading...", style = MaterialTheme.typography.labelMedium)
        is ScenarioPreviewResult.Hint -> Text(preview.text, style = MaterialTheme.typography.labelMedium)
        is ScenarioPreviewResult.Rows -> {
            Text("Up next: ${preview.dayName}", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth()) {
                Text("", Modifier.weight(NAME_WEIGHT))
                PreviewColumns.forEach { s ->
                    Text(s.label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                }
            }
            preview.rows.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(row.exerciseName, Modifier.weight(NAME_WEIGHT).padding(end = 4.dp), style = MaterialTheme.typography.bodySmall)
                    PreviewColumns.forEach { s ->
                        Text(cellText(row.cells[s]), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text(
                "Weight x reps per set. Deload cuts load and reps; the number of sets stays as planned.",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

private const val NAME_WEIGHT = 1.4f

private fun cellText(cell: PreviewCell?): String = when {
    cell == null -> "-"
    cell.weightKg == null -> "${cell.reps} reps" // rep-based bodyweight exercise
    else -> "${formatPlate(cell.weightKg.toDouble())} x ${cell.reps}"
}
