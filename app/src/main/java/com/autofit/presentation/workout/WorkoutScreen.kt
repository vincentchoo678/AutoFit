package com.autofit.presentation.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.presentation.common.BackTopAppBar

@Composable
fun WorkoutScreen(
    viewModel: WorkoutViewModel,
    onWorkoutComplete: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showLeaveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) onWorkoutComplete()
    }

    // The system back gesture gets the same confirmation as the top-bar arrow: leaving
    // abandons the session, so it must never happen by accident.
    BackHandler(enabled = !uiState.isCompleted) { showLeaveDialog = true }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            text = {
                Text("Leave workout? Sets you've logged are kept, but you won't be able to resume this session.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveDialog = false
                    onLeave()
                }) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { showLeaveDialog = false }) { Text("Stay") } }
        )
    }

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Workout", onBack = { showLeaveDialog = true })

        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
            Text(uiState.routineDayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(uiState.exercises) { index, exerciseState ->
                    ExerciseCard(
                        state = exerciseState,
                        onLogSet = { weight, reps, rir -> viewModel.logSet(index, weight, reps, rir) },
                        onSwap = { viewModel.swapExercise(index) }
                    )
                }
            }

            Button(
                onClick = { viewModel.completeWorkout() },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            ) {
                Text("Finish Workout")
            }

            uiState.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ExerciseCard(
    state: ActiveExerciseUiState,
    onLogSet: (Float, Int, Float) -> Unit,
    onSwap: () -> Unit
) {
    // Keyed on exercise id so swapping resets these fields to the new exercise's own defaults.
    var weightInput by remember(state.exercise.id) {
        mutableStateOf(state.recommendedWeightKg?.toString() ?: "")
    }
    var repsInput by remember(state.exercise.id) { mutableStateOf(state.repRangeLow.toString()) }
    var rirInput by remember(state.exercise.id) { mutableStateOf(state.targetRir.toString()) }

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(state.exercise.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onSwap, enabled = !state.isSwapping) {
                    if (state.isSwapping) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Swap")
                    }
                }
            }

            Text(
                "${state.targetSets} sets × ${state.repRangeLow}-${state.repRangeHigh} reps @ RIR ${"%.1f".format(state.targetRir)}",
                style = MaterialTheme.typography.bodyMedium
            )

            if (state.isFirstTimeExercise) {
                Text(
                    state.overloadRationale,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else {
                Text(
                    "Target: ${"%.2f".format(state.recommendedWeightKg)} kg",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(state.overloadRationale, style = MaterialTheme.typography.bodySmall)
            }

            state.swapError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            }

            if (state.loggedSets.isNotEmpty()) {
                Column {
                    state.loggedSets.forEach { loggedSet ->
                        Text(
                            "Set ${loggedSet.setNumber}: ${loggedSet.weightKg}kg × ${loggedSet.reps} @ RIR ${loggedSet.rirAchieved}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it },
                    label = { Text("kg") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = repsInput,
                    onValueChange = { repsInput = it },
                    label = { Text("reps") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = rirInput,
                    onValueChange = { rirInput = it },
                    label = { Text("RIR") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }

            Button(
                onClick = {
                    val weight = weightInput.toFloatOrNull()
                    val reps = repsInput.toIntOrNull()
                    val rir = rirInput.toFloatOrNull()
                    if (weight != null && reps != null && rir != null) {
                        onLogSet(weight, reps, rir)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Log Set ${state.loggedSets.size + 1}")
            }
        }
    }
}
