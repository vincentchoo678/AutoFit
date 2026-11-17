package com.autofit.presentation.routine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.isAvailableWith
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.library.ExerciseDraft
import com.autofit.presentation.library.ExerciseFormSheet
import com.autofit.presentation.theme.AutoFitTheme

// Cardio sits second so it is visible without scrolling the chip row.
internal val MUSCLE_FILTERS = listOf("All", "Cardio", "Chest", "Back", "Legs", "Shoulders", "Arms", "Core")

/** The switch reads "hide what I can't use": other-equipment exercises are shown until the user turns it off. */
internal const val PICKER_DEFAULT_INCLUDE_OTHER_EQUIPMENT = true

/** Typing into an empty search widens the muscle chip to "All" (so "Walk" under "Back" still finds cardio). */
internal fun groupAfterQueryChange(oldQuery: String, newQuery: String, group: String): String =
    if (oldQuery.isEmpty() && newQuery.isNotEmpty()) "All" else group

/**
 * Full-screen multi-select picker over the master exercise library. Names already in the day are
 * shown as "Added" and cannot be selected again.
 */
@Composable
fun ExercisePicker(
    allExercises: List<MasterExercise>,
    availableEquipment: Set<Equipment>,
    alreadyInDay: Set<String>,
    onConfirm: (List<MasterExercise>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null hides the Create action. Custom exercises are local-only (never sent to the AI). */
    createExercise: (suspend (ExerciseDraft) -> CustomExerciseResult)? = null
) {
    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf("All") }
    var includeOtherEquipment by remember { mutableStateOf(PICKER_DEFAULT_INCLUDE_OTHER_EQUIPMENT) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    BackHandler(onBack = onClose)

    val added = remember(alreadyInDay) { alreadyInDay.map { it.lowercase() }.toSet() }
    val visible = remember(allExercises, availableEquipment, query, group, includeOtherEquipment) {
        allExercises
            .filter { includeOtherEquipment || it.isAvailableWith(availableEquipment) }
            .filter { group == "All" || it.primaryMuscleGroup.equals(group, ignoreCase = true) }
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }

    if (creating && createExercise != null) {
        ExerciseFormSheet(
            initialName = query.trim(),
            editing = null,
            submit = createExercise,
            // Available immediately: it is added to the caller's list and pre-selected here.
            onSaved = { created ->
                creating = false
                selectedIds = selectedIds + created.id
            },
            onDismiss = { creating = false }
        )
    }

    Surface(modifier.fillMaxSize(), color = AutoFitTheme.colors.Surface) {
        Column(Modifier.fillMaxSize()) {
            BackTopAppBar(title = "Add exercises", onBack = onClose)

            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        group = groupAfterQueryChange(query, it, group)
                        query = it
                    },
                    label = { Text("Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = AutoFitTheme.colors.Outline,
                        focusedBorderColor = AutoFitTheme.colors.Ink
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MUSCLE_FILTERS) { name ->
                        ChoiceChip(label = name, selected = group == name, onClick = { group = name })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Include exercises that need other equipment",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includeOtherEquipment,
                        onCheckedChange = { includeOtherEquipment = it },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = AutoFitTheme.colors.Ink,
                            checkedThumbColor = AutoFitTheme.colors.OnInk,
                            uncheckedTrackColor = AutoFitTheme.colors.Fill,
                            uncheckedThumbColor = AutoFitTheme.colors.TextDisabled,
                            uncheckedBorderColor = AutoFitTheme.colors.Outline
                        )
                    )
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (visible.isEmpty()) {
                    item {
                        Column(Modifier.padding(20.dp)) {
                            Text("No exercises match.")
                            if (createExercise != null && query.isNotBlank()) {
                                TextAction("Create \"${query.trim()}\"", onClick = { creating = true })
                            }
                        }
                    }
                }
                items(visible, key = { it.id }) { exercise ->
                    val isAdded = exercise.name.lowercase() in added
                    val isSelected = exercise.id in selectedIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isAdded) {
                                selectedIds = if (isSelected) selectedIds - exercise.id else selectedIds + exercise.id
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isAdded) AutoFitTheme.colors.TextDisabled else AutoFitTheme.colors.Ink
                            )
                            Text(
                                exerciseDetailLine(exercise.primaryMuscleGroup, exercise.equipmentType),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        when {
                            isAdded -> Text("Added", style = MaterialTheme.typography.labelMedium)
                            isSelected -> Icon(Icons.Filled.Check, contentDescription = "Selected", tint = AutoFitTheme.colors.Ink)
                        }
                    }
                    SectionDivider()
                }
            }

            PrimaryButton(
                "Add (${selectedIds.size})",
                onClick = { onConfirm(allExercises.filter { it.id in selectedIds }) },
                enabled = selectedIds.isNotEmpty(),
                modifier = Modifier.padding(20.dp)
            )
        }
    }
}
