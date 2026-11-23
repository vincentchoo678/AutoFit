package com.autofit.presentation.routine

import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.presentation.common.format.plural
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.cardioText
import com.autofit.domain.routine.message
import com.autofit.domain.routine.routineReminders
import com.autofit.presentation.common.HoldToReorderHost
import com.autofit.presentation.common.ReorderableChipRow
import com.autofit.presentation.common.reorderHeader
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.StepperButton
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme

/** Validation messages: Fatigued text, 13 sp, no red boxes. */
private val ValidationStyle = TextStyle(fontSize = 13.sp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    viewModel: RoutineEditorViewModel,
    onClose: () -> Unit,
    /** A NEW routine was saved: (id, name, becameActive). */
    onCreated: (id: Long, name: String, madeActive: Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDayDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.saved) {
        if (state.saved) {
            state.created?.let { onCreated(it.id, state.createdName, it.madeActive) }
            onClose()
        }
    }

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
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
        }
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
            modifier = modifier,
            createExercise = { viewModel.createCustomExercise(it) }
        )
        return
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Discard changes?") },
            confirmButton = {
                TextAction("Discard", color = AutoFitTheme.colors.Fatigued, onClick = {
                    showDiscardDialog = false
                    onClose()
                })
            },
            dismissButton = { TextAction("Keep editing", onClick = { showDiscardDialog = false }) }
        )
    }

    if (showDeleteDayDialog && day != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDayDialog = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Delete ${day.dayName.ifBlank { "this day" }}?") },
            text = { Text("Its exercises are removed from the draft.") },
            confirmButton = {
                TextAction("Delete", color = AutoFitTheme.colors.Fatigued, onClick = {
                    showDeleteDayDialog = false
                    viewModel.deleteSelectedDay()
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { showDeleteDayDialog = false }) }
        )
    }

    if (showRenameDialog && day != null) {
        var name by remember { mutableStateOf(day.dayName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Rename day") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextAction("OK", onClick = {
                    viewModel.renameSelectedDay(name)
                    showRenameDialog = false
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { showRenameDialog = false }) }
        )
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(editorTitle(state.mode)) },
            navigationIcon = {
                IconButton(onClick = requestClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            },
            // MainActivity's Scaffold already pads for the status bar.
            windowInsets = WindowInsets(0, 0, 0, 0)
        )

        HoldToReorderHost(
            items = day?.exercises ?: emptyList(),
            enabled = day != null,
            title = { it.exerciseName },
            detail = { if (it.isCardio) cardioText(it.minutes, it.effort) else plural(it.sets, "set", "sets") },
            onMove = viewModel::moveExerciseTo,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { reorderState ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = state.draft.routineName,
                        onValueChange = viewModel::onRoutineNameChanged,
                        label = { Text("Routine name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }

                if (state.issues.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Fix these before saving:", style = MaterialTheme.typography.titleSmall, color = AutoFitTheme.colors.Fatigued)
                            state.issues.take(6).forEach {
                                Text("• ${it.message()}", style = ValidationStyle, color = AutoFitTheme.colors.Fatigued)
                            }
                            if (state.issues.size > 6) {
                                Text("...and ${state.issues.size - 6} more", style = ValidationStyle, color = AutoFitTheme.colors.Fatigued)
                            }
                        }
                    }
                }
                state.errorMessage?.let {
                    item { Text(it, color = AutoFitTheme.colors.Fatigued, style = ValidationStyle) }
                }

                // Soft targets only: they never block Save.
                if (showGentleReminders(state.mode, state.draft)) {
                    item {
                        val profile = state.profile
                        val reminders = remember(state.draft, state.allExercises, profile) {
                            if (profile == null) emptyList()
                            else routineReminders(state.draft, profile, state.allExercises.associateBy { it.name.lowercase() })
                        }
                        GentleRemindersCard(reminders)
                    }
                }

                item {
                    var dayMenuOpen by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.draft.days.isNotEmpty()) {
                            // Day selector: Ink = selected. Long-press a chip and drag sideways to reorder;
                            // the row scrolls sideways when there are many days and nothing is held.
                            ReorderableChipRow(
                                count = state.draft.days.size,
                                selectedIndex = state.selectedDayIndex,
                                label = { i -> state.draft.days[i].dayName.ifBlank { "Day ${i + 1}" } },
                                onSelect = viewModel::selectDay,
                                onMove = viewModel::moveDay,
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                            ) { label, selected, onClick, chipModifier ->
                                ChoiceChip(label = label, selected = selected, onClick = onClick, modifier = chipModifier)
                            }
                        } else {
                            Text("No days yet", modifier = Modifier.weight(1f))
                        }
                        IconButton(
                            onClick = viewModel::addDay,
                            enabled = state.draft.days.size < AutoFitConstants.BUILDER_MAX_DAYS
                        ) { Icon(Icons.Filled.Add, contentDescription = "Add day") }
                        if (day != null) {
                            Box {
                                IconButton(onClick = { dayMenuOpen = true }) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = "Options for ${day.dayName.ifBlank { "Day ${state.selectedDayIndex + 1}" }}"
                                    )
                                }
                                DropdownMenu(expanded = dayMenuOpen, onDismissRequest = { dayMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        onClick = { dayMenuOpen = false; showRenameDialog = true }
                                    )
                                    // Kept for TalkBack users who cannot drag.
                                    DropdownMenuItem(
                                        text = { Text("Move left") },
                                        enabled = state.selectedDayIndex > 0,
                                        onClick = { dayMenuOpen = false; viewModel.moveSelectedDay(-1) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move right") },
                                        enabled = state.selectedDayIndex < state.draft.days.lastIndex,
                                        onClick = { dayMenuOpen = false; viewModel.moveSelectedDay(1) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = AutoFitTheme.colors.Fatigued) },
                                        onClick = { dayMenuOpen = false; showDeleteDayDialog = true }
                                    )
                                }
                            }
                        }
                    }
                }

                if (day != null) {
                    itemsIndexed(day.exercises, key = { _, e -> e.exerciseName }) { index, exercise ->
                        EditorExerciseCard(
                            exercise = exercise,
                            detail = state.allExercises.firstOrNull { it.name.equals(exercise.exerciseName, true) }
                                ?.let { exerciseDetailLine(it.primaryMuscleGroup, it.equipmentType) }.orEmpty(),
                            onSets = { viewModel.setSets(index, it) },
                            onRepLow = { viewModel.setRepLow(index, it) },
                            onRepHigh = { viewModel.setRepHigh(index, it) },
                            onRir = { viewModel.setTargetRir(index, it) },
                            onMinutes = { viewModel.setMinutes(index, it) },
                            onEffort = { viewModel.setEffort(index, it) },
                            headerModifier = Modifier.reorderHeader(reorderState, index),
                            onRemove = { viewModel.removeExercise(index) }
                        )
                    }

                    item {
                        val hasRoom = day.exercises.size < AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY
                        SecondaryButton(
                            text = if (hasRoom) "Add exercises" else "Day is full (${AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY} exercises)",
                            onClick = { showPicker = true },
                            enabled = hasRoom,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                    }
                }
            }
        }
        PrimaryButton(
            "Save",
            onClick = viewModel::save,
            enabled = !state.isSaving,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        )
        SnackbarHost(snackbarHostState)
    }
}

/** Swipe left deletes (with Undo). Long-press the header to pick the card up and reorder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorExerciseCard(
    exercise: RoutineExercise,
    detail: String,
    onSets: (Int) -> Unit,
    onRepLow: (Int) -> Unit,
    onRepHigh: (Int) -> Unit,
    onRir: (Float) -> Unit,
    headerModifier: Modifier,
    onRemove: () -> Unit,
    onMinutes: (Int) -> Unit = {},
    onEffort: (CardioEffort) -> Unit = {}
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
                Modifier.fillMaxSize().background(AutoFitTheme.colors.Fatigued, RoundedCornerShape(14.dp)).padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text("Delete", style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.OnInk)
            }
        }
    ) {
        AppCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    // Long-press here picks the card up (see HoldToReorderHost); the swipe is on the whole card.
                    modifier = headerModifier
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(exercise.exerciseName, style = MaterialTheme.typography.titleMedium)
                        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.labelMedium)
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag(TestTags.routineExerciseOptions(exercise.exerciseName))) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Remove") }, onClick = { menuOpen = false; onRemove() })
                        }
                    }
                }
                if (exercise.isCardio) {
                    // Cardio has minutes and effort instead of sets / reps / RIR.
                    Stepper(
                        "Minutes", exercise.minutes.toString(),
                        { onMinutes(exercise.minutes - AutoFitConstants.CARDIO_MINUTES_STEP) },
                        { onMinutes(exercise.minutes + AutoFitConstants.CARDIO_MINUTES_STEP) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CardioEffort.entries.forEach { e ->
                            ChoiceChip(e.label, selected = e == exercise.effort, onClick = { onEffort(e) })
                        }
                    }
                    return@Column
                }
                Stepper("Sets", exercise.sets.toString(), { onSets(exercise.sets - 1) }, { onSets(exercise.sets + 1) })
                Stepper("Reps from", exercise.repRangeLow.toString(), { onRepLow(exercise.repRangeLow - 1) }, { onRepLow(exercise.repRangeLow + 1) })
                Stepper("Reps to", exercise.repRangeHigh.toString(), { onRepHigh(exercise.repRangeHigh - 1) }, { onRepHigh(exercise.repRangeHigh + 1) })
                // Simplified mode keeps the value internally (readiness needs it) but never asks the user for it.
                if (!LocalSimplifiedMode.current) {
                    Stepper("Target RIR", "%.1f".format(exercise.targetRir), { onRir(exercise.targetRir - 0.5f) }, { onRir(exercise.targetRir + 0.5f) })
                }
            }
        }
    }
}

/** Shared stepper style: 34 dp circles, value 15.5 sp SemiBold. */
@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The card is Fill, so the buttons use Surface to stay visible on it.
            StepperButton("−", "Decrease $label", onMinus, enabled = true, container = AutoFitTheme.colors.Surface)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(52.dp)
            )
            StepperButton("+", "Increase $label", onPlus, enabled = true, container = AutoFitTheme.colors.Surface)
        }
    }
}

@Preview(showBackground = true, heightDp = 360)
@Composable
private fun EditorCardPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp)) {
            EditorExerciseCard(
                exercise = RoutineExercise("Barbell Bench Press", 4, 6, 10, 2f),
                detail = "Chest, Barbell",
                onSets = {}, onRepLow = {}, onRepHigh = {}, onRir = {},
                headerModifier = Modifier, onRemove = {}
            )
        }
    }
}
