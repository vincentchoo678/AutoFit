package com.autofit.presentation.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.EffortTap
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.theme.AutoFitTheme

/** The beginner's optional one-tap check, in plain words (no RIR anywhere). */
const val EFFORT_QUESTION = "How did that feel?"

/**
 * "How did that feel?" Easy / Good / Hard under an exercise whose working sets are all ticked (simplified mode).
 * Optional. After a tap it folds into one chip ("Felt Good, change") that reopens the three choices, so the answer
 * can be changed until the workout is finished.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffortRow(selected: EffortTap?, onTap: (EffortTap) -> Unit, position: Int, modifier: Modifier = Modifier) {
    var changing by remember(selected) { mutableStateOf(selected == null) }
    Column(modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (selected != null && !changing) {
            ChoiceChip("Felt ${selected.label}, change", selected = true, onClick = { changing = true })
        } else {
            Text(EFFORT_QUESTION, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EffortTap.entries.forEach { tap ->
                    ChoiceChip(
                        tap.label, selected = tap == selected, onClick = { onTap(tap) },
                        modifier = Modifier.testTag(TestTags.effort(position, tap.name.lowercase()))
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EffortRowPreview() {
    AutoFitTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EffortRow(selected = null, onTap = {}, position = 1)
            EffortRow(selected = EffortTap.GOOD, onTap = {}, position = 1)
        }
    }
}
