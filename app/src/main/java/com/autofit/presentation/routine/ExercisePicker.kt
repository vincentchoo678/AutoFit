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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.isAvailableWith
import com.autofit.presentation.common.BackTopAppBar

private val MUSCLE_FILTERS = listOf("All", "Chest", "Back", "Legs", "Shoulders", "Arms", "Core")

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
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    var includeOtherEquipment by remember { mutableStateOf(false) }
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

    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BackTopAppBar(title = "Add exercises", onBack = onClose)

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MUSCLE_FILTERS) { name ->
                        FilterChip(selected = group == name, onClick = { group = name }, label = { Text(name) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Include exercises that need other equipment",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = includeOtherEquipment, onCheckedChange = { includeOtherEquipment = it })
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (visible.isEmpty()) {
                    item { Text("No exercises match.", modifier = Modifier.padding(16.dp)) }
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
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                exercise.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isAdded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${exercise.primaryMuscleGroup} · ${exercise.equipmentType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when {
                            isAdded -> Text("Added", style = MaterialTheme.typography.labelMedium)
                            isSelected -> Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    HorizontalDivider()
                }
            }

            Button(
                onClick = { onConfirm(allExercises.filter { it.id in selectedIds }) },
                enabled = selectedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Text("Add (${selectedIds.size})")
            }
        }
    }
}
