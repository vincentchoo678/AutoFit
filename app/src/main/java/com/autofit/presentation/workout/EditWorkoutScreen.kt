package com.autofit.presentation.workout

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.routine.ExercisePicker
import com.autofit.presentation.theme.AutoFitTheme
import java.time.ZoneId

/**
 * Edit workout: the SAME [WorkoutBody] as a live session (rows, exercise blocks, cardio cards, effort row), driven by
 * [EditWorkoutViewModel]. Only the chrome differs: Save instead of Finish, no clock, progress bar, readiness line,
 * prescription, rest or warm-ups. Back is Cancel; with changes it asks "Discard changes?".
 */
@Composable
fun EditWorkoutScreen(
    viewModel: EditWorkoutViewModel,
    onSaved: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showTimes by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    // One-shot: the save finished; the detail screen shows the new values (it reads the database).
    LaunchedEffect(state.editSaved) {
        if (state.editSaved) {
            viewModel.onSavedHandled()
            onSaved()
        }
    }

    val back = { if (state.editHasChanges) confirmDiscard = true else onLeave() }
    BackHandler(onBack = back)

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = AutoFitTheme.colors.Surface,
            title = { androidx.compose.material3.Text("Discard changes?") },
            text = { androidx.compose.material3.Text("Your edits to this workout will be lost.") },
            confirmButton = {
                TextAction("Discard", color = AutoFitTheme.colors.Fatigued, onClick = {
                    confirmDiscard = false
                    onLeave()
                })
            },
            dismissButton = { TextAction("Keep editing", onClick = { confirmDiscard = false }) }
        )
    }

    if (showTimes) {
        EditWorkoutTimesSheet(
            startedAtMillis = state.editStartMillis,
            finishedAtMillis = state.editEndMillis,
            onSave = {
                showTimes = false
                viewModel.onTimesChanged(it)
            },
            onDismiss = { showTimes = false },
            zone = ZoneId.systemDefault()
        )
    }

    // The same swap sheet, opened straight on the LOCAL candidate list (no AI, no cache).
    SwapSheet(
        state = state.swapSheet,
        onDismiss = viewModel::onSwapDismiss,
        onPickFromList = viewModel::onSwapPickFromList,
        onSelect = viewModel::onSwapSelect,
        onConfirm = viewModel::onSwapConfirm
    )

    if (showPicker && !state.isLoading) {
        ExercisePicker(
            allExercises = state.allExercises,
            availableEquipment = state.availableEquipment,
            alreadyInDay = state.exercises.map { it.exercise.name }.toSet(),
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

    WorkoutBody(
        state = state,
        nowMillis = 0L,
        actions = WorkoutActions(
            onBack = back,
            onSave = viewModel::onSave,
            onEditTimes = { showTimes = true },
            onFieldChanged = viewModel::onSetFieldChanged,
            onToggle = viewModel::onToggleSet,
            onAddSet = viewModel::onAddSet,
            onDeleteSet = viewModel::onDeleteSet,
            onEffortTap = viewModel::onEffortTap,
            onSwap = viewModel::onSwapRequested,
            onMoveExercise = viewModel::onMoveExercise,
            onAddExercises = { showPicker = true },
            onCardioMinutes = viewModel::onCardioMinutesChanged,
            onCardioDistance = viewModel::onCardioDistanceChanged,
            onCardioEffort = viewModel::onCardioEffortChanged,
            onToggleCardio = viewModel::onToggleCardio,
            onRemoveExercise = viewModel::onRemoveExercise,
            onUndoRemove = viewModel::onUndoRemove
        ),
        modifier = modifier
    )
}
