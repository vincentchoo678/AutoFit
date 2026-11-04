package com.autofit.presentation.routine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import com.autofit.presentation.common.HoldReorderState
import com.autofit.presentation.common.HoldToReorderHost
import com.autofit.presentation.common.reorderHeader
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.routine.message

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    viewModel: RoutineEditorViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDayDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) { if (state.saved) onClose() }

    // Back (arrow and system gesture) confirms only when there is something to lose.
    val requestClose = { if (state.isDirty) showDiscardDialog = true else onClose() }
    BackHandler(enabled = !showPicker) { requestClose() }

    LaunchedEffect(state.lastRemoved?.token) {
        val removed = state.lastRemoved ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "Removed ${removed.exercise.exerciseName}",
            actionLabel = "Undo",
            withDismissAction = true
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove()
    }

    if (state.isLoading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val day = state.draft.days.getOrNull(state.selectedDayIndex)

    if (showPicker && day != null) {
        ExercisePicker(
            allExercises = state.allExercises,
            availableEquipment = state.availableEquipment,
            alreadyInDay = day.exercises.map { it.exerciseName }.toSet(),
            onConfirm = {
                viewModel.addExercises(it)
                showPicker = false
            },
            onClose = { showPicker = false },
            modifier = modifier
        )
        return
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    onClose()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { showDiscardDialog = false }) { Text("Keep editing") } }
        )
    }

    if (showDeleteDayDialog && day != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDayDialog = false },
            title = { Text("Delete ${day.dayName.ifBlank { "this day" }}?") },
            text = { Text("Its exercises are removed from the draft.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDayDialog = false
                    viewModel.deleteSelectedDay()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteDayDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRenameDialog && day != null) {
        var name by remember { mutableStateOf(day.dayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename day") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameSelectedDay(name)
                    showRenameDialog = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } }
        )
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Edit routine") },
            navigationIcon = {
                IconButton(onClick = requestClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            },
            actions = {
                Button(onClick = viewModel::save, enabled = !state.isSaving) { Text("Save") }
                Box(Modifier.padding(end = 8.dp))
            },
            // MainActivity's Scaffold already pads for the status bar.
            windowInsets = WindowInsets(0, 0, 0, 0)
        )

        HoldToReorderHost(
            items = day?.exercises ?: emptyList(),
            enabled = day != null,
            title = { it.exerciseName },
            detail = { "${it.sets} sets" },
            onMove = viewModel::moveExerciseTo,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { reorderState ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = state.draft.routineName,
                    onValueChange = viewModel::onRoutineNameChanged,
                    label = { Text("Routine name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
            }

            if (state.issues.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Fix these before saving:", fontWeight = FontWeight.SemiBold)
                            state.issues.take(6).forEach { Text("• ${it.message()}", style = MaterialTheme.typography.bodySmall) }
                            if (state.issues.size > 6) Text("…and ${state.issues.size - 6} more", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            state.errorMessage?.let {
                item { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.draft.days.isNotEmpty()) {
                        ScrollableTabRow(
                            selectedTabIndex = state.selectedDayIndex.coerceIn(0, state.draft.days.lastIndex),
                            modifier = Modifier.weight(1f),
                            edgePadding = 0.dp
                        ) {
                            state.draft.days.forEachIndexed { index, d ->
                                Tab(
                                    selected = index == state.selectedDayIndex,
                                    onClick = { viewModel.selectDay(index) },
                                    text = { Text(d.dayName.ifBlank { "Day ${index + 1}" }) }
                                )
                            }
                        }
                    } else {
                        Text("No days yet", modifier = Modifier.weight(1f))
                    }
                    IconButton(
                        onClick = viewModel::addDay,
                        enabled = state.draft.days.size < AutoFitConstants.BUILDER_MAX_DAYS
                    ) { Icon(Icons.Filled.Add, contentDescription = "Add day") }
                }
            }

            if (day != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showRenameDialog = true }) { Text("Rename day") }
                        OutlinedButton(onClick = { showDeleteDayDialog = true }) { Text("Delete day") }
                    }
                }

                run {
                    itemsIndexed(day.exercises, key = { _, e -> e.exerciseName }) { index, exercise ->
                        EditorExerciseCard(
                            exercise = exercise,
                            muscleGroup = state.allExercises.firstOrNull { it.name.equals(exercise.exerciseName, true) }
                                ?.primaryMuscleGroup,
                            onSets = { viewModel.setSets(index, it) },
                            onRepLow = { viewModel.setRepLow(index, it) },
                            onRepHigh = { viewModel.setRepHigh(index, it) },
                            onRir = { viewModel.setTargetRir(index, it) },
                            headerModifier = Modifier.reorderHeader(reorderState, index),
                            onRemove = { viewModel.removeExercise(index) }
                        )
                    }
                }

                item {
                    Button(
                        onClick = { showPicker = true },
                        enabled = day.exercises.size < AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                    ) {
                        Text(
                            if (day.exercises.size < AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY) "Add exercises"
                            else "Day is full (${AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY} exercises)"
                        )
                    }
                }
            }
        }
        }
        SnackbarHost(snackbarHostState)
    }
}

/** Swipe left deletes (with Undo). Long-press the header to pick the card up and reorder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorExerciseCard(
    exercise: RoutineExercise,
    muscleGroup: String?,
    onSets: (Int) -> Unit,
    onRepLow: (Int) -> Unit,
    onRepHigh: (Int) -> Unit,
    onRir: (Float) -> Unit,
    headerModifier: Modifier,
    onRemove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val currentOnRemove by rememberUpdatedState(onRemove)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.EndToStart) {
                currentOnRemove()
                true
            } else {
                false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error, RoundedCornerShape(12.dp)).padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onError)
            }
        }
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    // Long-press here picks the card up (see HoldToReorderHost); the swipe is on the whole card.
                    modifier = headerModifier
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (muscleGroup != null) Text(muscleGroup, style = MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Remove") }, onClick = { menuOpen = false; onRemove() })
                        }
                    }
                }
                Stepper("Sets", exercise.sets.toString(), { onSets(exercise.sets - 1) }, { onSets(exercise.sets + 1) })
                Stepper("Reps from", exercise.repRangeLow.toString(), { onRepLow(exercise.repRangeLow - 1) }, { onRepLow(exercise.repRangeLow + 1) })
                Stepper("Reps to", exercise.repRangeHigh.toString(), { onRepHigh(exercise.repRangeHigh - 1) }, { onRepHigh(exercise.repRangeHigh + 1) })
                Stepper("Target RIR", "%.1f".format(exercise.targetRir), { onRir(exercise.targetRir - 0.5f) }, { onRir(exercise.targetRir + 0.5f) })
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onMinus) { Text("−") }
            Text(value, modifier = Modifier.padding(horizontal = 8.dp), fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onPlus) { Text("+") }
        }
    }
}
