package com.autofit.presentation.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.text.style.TextOverflow
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.routine.formatRelativeDay
import com.autofit.domain.routine.summarizeExercises
import java.time.ZoneId
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineSelectionScreen(
    viewModel: RoutineViewModel,
    userProfile: UserProfile,
    onStartWorkout: (routineDayName: String, plannedExercises: List<PlannedExercise>) -> Unit,
    onBuildOwn: () -> Unit,
    onEditRoutine: () -> Unit,
    /** Opens the Generate screen, which owns the whole request/loading/failure UI. */
    onGenerate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showRegenerateDialog by remember { mutableStateOf(false) }
    var showBuildNewDialog by remember { mutableStateOf(false) }
    var previewIndex by remember { mutableStateOf<Int?>(null) }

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
                        onClick = onGenerate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Generate with AI")
                    }
                    OutlinedButton(onClick = onBuildOwn, modifier = Modifier.fillMaxWidth()) {
                        Text("Build my own")
                    }
                }

                else -> {
                    RoutineHeader(
                        name = routine.routineName,
                        dayCount = routine.days.size,
                        onEdit = onEditRoutine,
                        onRegenerate = { showRegenerateDialog = true },
                        onBuildNew = { showBuildNewDialog = true }
                    )
                    val now = System.currentTimeMillis()
                    val zone = ZoneId.systemDefault()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(routine.days) { index, day ->
                            DayCard(
                                day = day,
                                lastDone = lastDoneText(uiState.lastDoneByDay[day.dayName], now, zone),
                                onClick = { previewIndex = index }
                            )
                        }
                    }
                }
            }

            val previewDay = uiState.routine?.days?.getOrNull(previewIndex ?: -1)
            if (previewDay != null) {
                ModalBottomSheet(onDismissRequest = { previewIndex = null }) {
                    DayPreview(
                        day = previewDay,
                        lastDone = lastDoneText(uiState.lastDoneByDay[previewDay.dayName], System.currentTimeMillis(), ZoneId.systemDefault()),
                        onStart = {
                            // Same start path as the old tab flow: select the day, then prepareWorkout().
                            viewModel.selectDay(previewIndex ?: 0)
                            previewIndex = null
                            viewModel.prepareWorkout()
                        }
                    )
                }
            }

            if (showBuildNewDialog) {
                AlertDialog(
                    onDismissRequest = { showBuildNewDialog = false },
                    title = { Text("Build new routine?") },
                    text = { Text("This will replace your current routine when you save.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showBuildNewDialog = false
                            onBuildOwn()
                        }) { Text("Continue") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBuildNewDialog = false }) { Text("Cancel") }
                    }
                )
            }

            if (showRegenerateDialog) {
                AlertDialog(
                    onDismissRequest = { showRegenerateDialog = false },
                    title = { Text("Regenerate routine?") },
                    text = { Text("This replaces your current routine and uses one AI request.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showRegenerateDialog = false
                            onGenerate()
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

private fun lastDoneText(millis: Long?, now: Long, zone: ZoneId): String =
    if (millis == null) "Not done yet" else "Last done: ${formatRelativeDay(millis, now, zone)}"

@Composable
private fun RoutineHeader(
    name: String,
    dayCount: Int,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onBuildNew: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Folder, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
            "$name ($dayCount)",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Routine options")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text("Edit routine") }, onClick = { menuOpen = false; onEdit() })
                DropdownMenuItem(text = { Text("Regenerate with AI") }, onClick = { menuOpen = false; onRegenerate() })
                DropdownMenuItem(text = { Text("Build new routine") }, onClick = { menuOpen = false; onBuildNew() })
            }
        }
    }
}

@Composable
private fun DayCard(day: RoutineDay, lastDone: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(day.dayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                summarizeExercises(day.exercises.map { it.exerciseName }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(lastDone, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DayPreview(day: RoutineDay, lastDone: String, onStart: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(day.dayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(lastDone, style = MaterialTheme.typography.bodyMedium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f, fill = false)) {
            items(day.exercises) { RoutineExerciseRow(it) }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Start workout") }
    }
}

@Composable
private fun RoutineExerciseRow(exercise: RoutineExercise) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "${exercise.sets} x ${exercise.repRangeLow}-${exercise.repRangeHigh} @ RIR ${"%.1f".format(exercise.targetRir)}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
