package com.autofit.presentation.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.RirSource
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.domain.workout.validateWorkoutTimes
import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.presentation.common.format.formatVolume
import com.autofit.presentation.workout.EditWorkoutTimesSheet
import com.autofit.presentation.common.ui.FlagPill
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatBlock
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

sealed interface WorkoutDetailUiState {
    data object Loading : WorkoutDetailUiState
    data object NotFound : WorkoutDetailUiState
    data class Loaded(val workout: CompletedWorkout, val prs: Set<PrKey>) : WorkoutDetailUiState
}

class WorkoutDetailViewModel(
    private val workoutId: Long,
    private val historyRepository: HistoryRepository
) : ViewModel() {
    private val _state = MutableStateFlow<WorkoutDetailUiState>(WorkoutDetailUiState.Loading)
    val state: StateFlow<WorkoutDetailUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            // PRs depend on the earlier sessions, so the whole (local) history is read, then this workout picked.
            historyRepository.observeCompletedWorkouts().collect { newestFirst ->
                val workout = newestFirst.firstOrNull { it.id == workoutId }
                _state.value = if (workout == null) {
                    WorkoutDetailUiState.NotFound
                } else {
                    WorkoutDetailUiState.Loaded(workout, detectPersonalRecords(newestFirst.sortedBy { it.finishedAt }))
                }
            }
        }
    }

    fun delete() {
        viewModelScope.launch { historyRepository.deleteWorkout(workoutId) }
    }

    /** Only the two timestamps change; readiness rows are left alone. The VM re-validates as a safety net. */
    fun saveTimes(times: WorkoutTimes) {
        if (validateWorkoutTimes(times.startMillis, times.endMillis, System.currentTimeMillis()) != null) return
        viewModelScope.launch { historyRepository.updateWorkoutTimes(workoutId, times.startMillis, times.endMillis) }
    }

    class Factory(private val workoutId: Long, private val historyRepository: HistoryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = WorkoutDetailViewModel(workoutId, historyRepository) as T
    }
}

@Composable
fun WorkoutDetailScreen(
    viewModel: WorkoutDetailViewModel,
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the edit screen for this workout. */
    onEdit: () -> Unit = {},
    /** True once after an edit was saved: shows "Workout updated". */
    showUpdated: Boolean = false,
    onUpdatedShown: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    LaunchedEffect(showUpdated) {
        if (showUpdated) {
            onUpdatedShown()
            snackbar.showSnackbar("Workout updated")
        }
    }
    // After a delete (or if the workout vanishes) there is nothing to show: pop back once.
    LaunchedEffect(state is WorkoutDetailUiState.NotFound) {
        if (state is WorkoutDetailUiState.NotFound) onBack()
    }
    when (val s = state) {
        WorkoutDetailUiState.Loading, WorkoutDetailUiState.NotFound ->
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }

        is WorkoutDetailUiState.Loaded -> Box(modifier.fillMaxSize()) {
            WorkoutDetailContent(
                workout = s.workout, prs = s.prs, zone = ZoneId.systemDefault(),
                onBack = onBack, onOpenExercise = onOpenExercise, onDelete = viewModel::delete,
                onSaveTimes = viewModel::saveTimes, onEdit = onEdit
            )
            androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailContent(
    workout: CompletedWorkout,
    prs: Set<PrKey>,
    zone: ZoneId,
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onDelete: () -> Unit,
    onSaveTimes: (WorkoutTimes) -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var editingTimes by rememberSaveable { mutableStateOf(false) }

    if (editingTimes) {
        EditWorkoutTimesSheet(
            startedAtMillis = workout.startedAt.toEpochMilli(),
            finishedAtMillis = workout.finishedAt.toEpochMilli(),
            onSave = {
                editingTimes = false
                onSaveTimes(it)
            },
            onDismiss = { editingTimes = false },
            zone = zone
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Delete this workout?") },
            text = { Text("Its sets are removed from your history and from future progression.") },
            confirmButton = {
                TextAction("Delete", color = AutoFitTheme.colors.Fatigued, onClick = {
                    confirmDelete = false
                    onDelete()
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { confirmDelete = false }) }
        )
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = {},
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Workout options") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Edit workout") }, onClick = { menuOpen = false; onEdit() })
                        DropdownMenuItem(text = { Text("Edit date and time") }, onClick = { menuOpen = false; editingTimes = true })
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; confirmDelete = true })
                    }
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0)
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenHeader(
                    title = workout.dayName,
                    subtitle = detailSubtitle(LocalDateTime.ofInstant(workout.startedAt, zone))
                )
                workout.readiness?.let { FlagPill(it) }
            }

            val prCount = prs.count { it.workoutId == workout.id }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                StatBlock(formatDurationMinutes(workout.durationMinutes), "Duration")
                StatBlock(if (workout.volumeKg > 0) formatVolume(workout.volumeKg) else null, "Volume (kg)")
                StatBlock(workout.totalSets.toString(), "Sets")
                StatBlock(prCount.toString(), "PRs")
            }

            workout.exercises.forEach { ex ->
                SectionDivider()
                ExerciseBlock(workout, ex, prs, onOpenExercise)
            }
        }
    }
}

@Composable
private fun ExerciseBlock(workout: CompletedWorkout, ex: CompletedExercise, prs: Set<PrKey>, onOpen: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpen(ex.exerciseId) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(ex.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open progress", tint = AutoFitTheme.colors.TextSecondary)
        }
        ex.sets.forEach { set ->
            if (ex.isCardio) {
                // One row "20 min, easy"; cardio has no set number, PR or RIR.
                Text(formatSetText(ex, set), style = MaterialTheme.typography.bodyLarge)
                return@forEach
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(set.setNumber.toString(), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary, modifier = Modifier.width(28.dp))
                Text(formatSetText(ex, set), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (PrKey(workout.id, ex.exerciseId, set.setNumber) in prs) PrPill(Modifier.padding(end = 10.dp))
                // Imported sets without RPE have no RIR: show nothing rather than a made-up number.
                // Simplified mode never shows RIR, and a tapped effort is only an estimate, never a number.
                set.rir?.takeIf { !LocalSimplifiedMode.current && set.rirSource != RirSource.EFFORT_TAP }?.let { rir ->
                    Text(
                        if (rir % 1f != 0f) "RIR ${String.format(Locale.US, "%.1f", rir)}" else "RIR ${String.format(Locale.US, "%.0f", rir)}",
                        style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun WorkoutDetailPreview() {
    val start = Instant.parse("2026-11-03T10:05:00Z")
    val w = CompletedWorkout(
        2, "Push A", start, start.plusSeconds(3000), 50,
        listOf(
            CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, 105f, 10, 2f), LoggedSet(2, 105f, 8, 1.5f))),
            CompletedExercise(2, "Push-Up", true, listOf(LoggedSet(1, 0f, 20, 1f)))
        )
    )
    AutoFitTheme { WorkoutDetailContent(w, setOf(PrKey(2, 1, 1)), ZoneId.of("UTC"), {}, {}, {}, {}) }
}
