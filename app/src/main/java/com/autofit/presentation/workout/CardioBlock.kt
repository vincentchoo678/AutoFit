package com.autofit.presentation.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.cardioText
import com.autofit.domain.workout.CardioField
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.theme.AutoFitTheme

/**
 * A cardio exercise during a workout: target line, minutes (prefilled), optional distance in km, effort chips and ONE
 * tick. No rest timer, no warm-ups, no Plates, no AI swap (the menu opens the local list of other cardio exercises).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardioBlock(
    state: ActiveExerciseUiState,
    position: Int,
    count: Int,
    headerModifier: Modifier,
    onMinutesChanged: (String) -> Unit,
    onDistanceChanged: (String) -> Unit,
    onEffortChanged: (CardioEffort) -> Unit,
    onToggle: () -> Unit,
    onSwap: () -> Unit,
    onRemove: () -> Unit = {},
    /** Edit mode: a ticked card stays editable, can be swapped, and has no live-session target or callout. */
    editMode: Boolean = false
) {
    val card = state.cardio ?: return
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, AutoFitTheme.colors.Divider), RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = headerModifier.fillMaxWidth()
        ) {
            Column(Modifier.weight(1f)) {
                Text("Exercise $position of $count", style = MaterialTheme.typography.labelSmall)
                Text(state.exercise.name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp))
            }
            if (state.isSwapping) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = AutoFitTheme.colors.Ink)
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (card.isDone && !editMode) "Untick this exercise to swap it" else "Swap exercise") },
                        enabled = (editMode || !card.isDone) && !state.isSwapping,
                        onClick = {
                            menuOpen = false
                            onSwap()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove exercise") },
                        enabled = !state.isSwapping,
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }

        when (state.origin) {
            ExerciseOrigin.SWAPPED -> InfoChip("Swapped in")
            ExerciseOrigin.ADDED -> InfoChip("Added")
            ExerciseOrigin.PLANNED -> Unit
        }

        if (!editMode) {
            card.callout?.let { AppCard { Text(it, style = MaterialTheme.typography.titleSmall) } }
            Text("Target: ${cardioText(card.targetMinutes, card.targetEffort)}", style = MaterialTheme.typography.labelMedium)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Minutes", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            CompactField(
                value = card.minutesText,
                enabled = editMode || !card.isDone,
                isError = card.errorField == CardioField.MINUTES,
                keyboardType = KeyboardType.Number,
                onValueChange = onMinutesChanged,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Distance (km, optional)", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            CompactField(
                value = card.distanceKmText,
                enabled = editMode || !card.isDone,
                isError = card.errorField == CardioField.DISTANCE,
                keyboardType = KeyboardType.Decimal,
                onValueChange = onDistanceChanged,
                modifier = Modifier.weight(1f)
            )
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardioEffort.entries.forEach { e ->
                ChoiceChip(e.label, selected = e == card.effort, onClick = { onEffortChanged(e) })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (card.isDone) "Done" else "Tick when finished",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f)
            )
            TickCircle(done = card.isDone, isNext = true, onToggle = onToggle)
        }
    }
}
