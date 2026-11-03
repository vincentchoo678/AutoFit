package com.autofit.presentation.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.workout.PlannedExercise

@Composable
fun RoutineSelectionScreen(
    viewModel: RoutineViewModel,
    userProfile: UserProfile,
    onStartWorkout: (routineDayName: String, plannedExercises: List<PlannedExercise>) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showRegenerateDialog by remember { mutableStateOf(false) }

    // One-shot navigation: fires once when prepareWorkout() populates the
    // payload, then immediately clears it via onNavigatedToWorkout() so it
    // can't re-fire on recomposition/state restore.
    LaunchedEffect(uiState.plannedExercisesForWorkout) {
        val planned = uiState.plannedExercisesForWorkout
        if (planned != null) {
            onStartWorkout(uiState.selectedDayName, planned)
            viewModel.onNavigatedToWorkout()
        }
    }

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Routine", onBack = onBack)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Your Routine", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            val routine = uiState.routine

            when {
                uiState.isLoading || !uiState.hasLoadedSavedRoutine -> {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                routine == null -> {
                    Text(
                        "Generate a personalized routine based on your profile and recent training.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = { viewModel.generateRoutine(userProfile) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Generate Routine")
                    }
                }

                else -> {
                    Text(routine.routineName, style = MaterialTheme.typography.titleLarge)

                    ScrollableTabRow(selectedTabIndex = uiState.selectedDayIndex) {
                        routine.days.forEachIndexed { index, day ->
                            Tab(
                                selected = index == uiState.selectedDayIndex,
                                onClick = { viewModel.selectDay(index) },
                                text = { Text(day.dayName) }
                            )
                        }
                    }

                    val selectedDay = routine.days.getOrNull(uiState.selectedDayIndex)
                    if (selectedDay != null) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(selectedDay.exercises) { exercise ->
                                RoutineExerciseRow(exercise)
                            }
                        }
                    }

                    Button(onClick = { viewModel.prepareWorkout() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Start Workout")
                    }
                    TextButton(onClick = { showRegenerateDialog = true }) {
                        Text("Regenerate")
                    }
                }
            }

            if (showRegenerateDialog) {
                AlertDialog(
                    onDismissRequest = { showRegenerateDialog = false },
                    title = { Text("Regenerate routine?") },
                    text = { Text("This replaces your current routine and uses one AI request.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showRegenerateDialog = false
                            viewModel.generateRoutine(userProfile)
                        }) { Text("Regenerate") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRegenerateDialog = false }) { Text("Cancel") }
                    }
                )
            }

            uiState.errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RoutineExerciseRow(exercise: RoutineExercise) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "${exercise.sets} sets × ${exercise.repRangeLow}-${exercise.repRangeHigh} reps @ RIR ${"%.1f".format(exercise.targetRir)}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
