package com.autofit.presentation.workout

import android.content.res.Configuration
import com.autofit.presentation.common.format.plural
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.semantics.Role
import com.autofit.domain.overload.SetAdjustment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.settings.AppSettings
import com.autofit.presentation.common.format.formatKg
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.EDIT_NEEDS_A_SET
import com.autofit.domain.workout.RestDialogSlot
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.addSetLabel
import com.autofit.domain.workout.defaultRestSeconds
import com.autofit.domain.workout.restDialogSlot
import com.autofit.domain.workout.warmupCaption
import com.autofit.domain.workout.warmupHeaderVisible
import com.autofit.presentation.common.HoldButton
import com.autofit.presentation.common.repeatOnHold
import com.autofit.domain.workout.formatClock
import com.autofit.domain.workout.formatPrevious
import com.autofit.presentation.common.HoldToReorderHost
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.common.flagDarkColor
import com.autofit.presentation.common.reorderHeader
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.FlagCard
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.routine.ExercisePicker
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

// Column weights shared by the header and every row so the table lines up.
private const val W_SET = 0.55f
private const val W_PREV = 1.5f
private const val W_FIELD = 1f
private const val W_TICK = 0.8f

private val FieldShape = RoundedCornerShape(10.dp)

/** Warm-up section open/close animation (UI timing). */
private const val WARMUP_ANIM_MS = 150

private enum class DiscardKind { LEAVE, CANCEL }

/** Everything the stateless body can ask for; previews pass [None]. */
class WorkoutActions(
    val onBack: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onFieldChanged: (exercise: Int, set: Int, field: SetField, text: String) -> Unit = { _, _, _, _ -> },
    val onToggle: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onAddSet: (exercise: Int) -> Unit = {},
    val onDeleteSet: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onToggleWarmup: (exercise: Int, warmupId: Long) -> Unit = { _, _ -> },
    val onToggleWarmupsOpen: (exercise: Int) -> Unit = {},
    val onSetRest: (exercise: Int, set: Int, seconds: Int) -> Unit = { _, _, _ -> },
    val onRemoveWarmup: (exercise: Int, warmupId: Long) -> Unit = { _, _ -> },
    val onRemoveRest: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onAdjustSetRest: (exercise: Int, set: Int, delta: Int) -> Unit = { _, _, _ -> },
    val onApplyRestToAll: (exercise: Int, set: Int) -> Unit = { _, _ -> },
    val onSwap: (exercise: Int) -> Unit = {},
    val onAdjustRest: (Int) -> Unit = {},
    val onSkipRest: () -> Unit = {},
    val onMoveExercise: (from: Int, to: Int) -> Unit = { _, _ -> },
    val onAddExercises: () -> Unit = {},
    val onCancelWorkout: () -> Unit = {},
    val onCardioMinutes: (exercise: Int, text: String) -> Unit = { _, _ -> },
    val onCardioDistance: (exercise: Int, text: String) -> Unit = { _, _ -> },
    val onCardioEffort: (exercise: Int, effort: com.autofit.domain.model.CardioEffort) -> Unit = { _, _ -> },
    val onToggleCardio: (exercise: Int) -> Unit = {},
    val onRemoveExercise: (exercise: Int) -> Unit = {},
    val onUndoRemove: () -> Unit = {},
    /** Simplified mode: the Easy / Good / Hard tap for one exercise. */
    val onEffortTap: (exercise: Int, tap: com.autofit.domain.model.EffortTap) -> Unit = { _, _ -> },
    /** Edit mode: Save, and the "Date and time" row (opens the existing edit-times sheet). */
    val onSave: () -> Unit = {},
    val onEditTimes: () -> Unit = {},
    /** Live session only: accept or dismiss the "lower / raise the remaining sets" suggestion of one exercise. */
    val onApplySetAdjust: (exercise: Int) -> Unit = {},
    val onDismissSetAdjust: (exercise: Int) -> Unit = {},
    /** "Not now" on the plateau note. */
    val onSnoozePlateau: (exercise: Int) -> Unit = {},
    /** "Use" on the first-time starting-weight suggestion. */
    val onUseStartingWeight: (exercise: Int) -> Unit = {}
)

@Composable
fun WorkoutScreen(
    viewModel: WorkoutViewModel,
    onWorkoutComplete: (workoutId: Long) -> Unit,
    onLeave: () -> Unit,
    /** Quick workout: open the Add exercises picker as soon as the session is ready. */
    openPickerOnStart: Boolean = false,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var discardKind by remember { mutableStateOf<DiscardKind?>(null) }
    var showPicker by rememberSaveable { mutableStateOf(openPickerOnStart) }

    // Ticks once a second; collectAsStateWithLifecycle stops it while the screen is not visible.
    // Everything shown is derived from timestamps, so it is correct again on return.
    val nowMillis by remember {
        flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(1000)
            }
        }
    }.collectAsStateWithLifecycle(initialValue = System.currentTimeMillis())

    KeepScreenOn()

    // First rest of the install: ask for the notification permission (lazily, never at app start).
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onNotificationPermissionResult()
    }
    LaunchedEffect(uiState.askNotificationPermission) {
        if (uiState.askNotificationPermission) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.onNotificationPermissionResult()
            }
        }
    }

    LaunchedEffect(uiState.isCompleted) {
        val id = uiState.workoutId
        if (uiState.isCompleted && id != null) onWorkoutComplete(id)
    }
    // One-shot: the session row is already deleted when this fires; the NavHost pops exactly once.
    LaunchedEffect(uiState.isDiscarded) {
        if (uiState.isDiscarded) onLeave()
    }

    // Leaving always means discarding: the session cannot be resumed, so nothing half-saved is kept.
    BackHandler(enabled = !uiState.isCompleted && !uiState.isDiscarded) { discardKind = DiscardKind.LEAVE }

    val tickedCount = countWorkingSets(uiState.exercises).first

    discardKind?.let { kind ->
        AlertDialog(
            onDismissRequest = { discardKind = null },
            containerColor = AutoFitTheme.colors.Surface,
            title = { if (kind == DiscardKind.LEAVE) Text("Discard workout?") },
            text = {
                when {
                    kind == DiscardKind.CANCEL -> Text("Discard this workout? All ticked sets will be deleted.")
                    tickedCount > 0 -> Text("$tickedCount ticked sets will be deleted.")
                    else -> Text("This workout will be removed.")
                }
            },
            confirmButton = {
                TextAction("Discard", color = AutoFitTheme.colors.Fatigued, onClick = {
                    discardKind = null
                    viewModel.discardWorkout()
                })
            },
            dismissButton = { TextAction("Keep training", onClick = { discardKind = null }) }
        )
    }

    uiState.removeConfirm?.let { confirm ->
        RemoveExerciseDialog(
            name = confirm.name,
            loggedCount = confirm.loggedCount,
            isCardio = confirm.isCardio,
            onConfirm = viewModel::onConfirmRemove,
            onDismiss = viewModel::onDismissRemove
        )
    }

    if (uiState.showEmptyFinishConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissEmptyFinish,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("No sets logged") },
            text = { Text("You haven't ticked any sets, so there is nothing to save. Finishing will discard this workout.") },
            confirmButton = { TextAction("Discard workout", color = AutoFitTheme.colors.Fatigued, onClick = viewModel::onConfirmDiscardEmpty) },
            dismissButton = { TextAction("Keep training", onClick = viewModel::onDismissEmptyFinish) }
        )
    }

    if (uiState.showCheckInSheet) {
        com.autofit.presentation.common.ui.CheckInSheet(onAnswer = viewModel::onCheckIn)
    }

    uiState.finishSheetUnticked?.let { unticked ->
        FinishWorkoutSheet(
            unticked = unticked,
            totalSets = uiState.exercises.sumOf { it.rows.size },
            startedAtMillis = uiState.startedAtMillis,
            nowMillis = nowMillis,
            onFinish = viewModel::onConfirmFinish,
            onDismiss = viewModel::onDismissFinishSheet
        )
    }

    SwapSheet(
        state = uiState.swapSheet,
        onDismiss = viewModel::onSwapDismiss,
        onPickFromList = viewModel::onSwapPickFromList,
        onSelect = viewModel::onSwapSelect,
        onConfirm = viewModel::onSwapConfirm
    )

    // The picker needs the exercise library, which loads with the session, so it waits for that.
    if (showPicker && !uiState.isLoading) {
        ExercisePicker(
            allExercises = uiState.allExercises,
            availableEquipment = uiState.availableEquipment,
            alreadyInDay = uiState.exercises.map { it.exercise.name }.toSet(),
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
        state = uiState,
        nowMillis = nowMillis,
        actions = WorkoutActions(
            onBack = { discardKind = DiscardKind.LEAVE },
            onFinish = viewModel::onFinishClicked,
            onFieldChanged = viewModel::onSetFieldChanged,
            onToggle = viewModel::onToggleSet,
            onAddSet = viewModel::onAddSet,
            onEffortTap = viewModel::onEffortTap,
            onDeleteSet = viewModel::onDeleteSet,
            onToggleWarmup = viewModel::onToggleWarmup,
            onToggleWarmupsOpen = viewModel::onToggleWarmupsOpen,
            onSetRest = viewModel::onSetRest,
            onRemoveWarmup = viewModel::onRemoveWarmup,
            onRemoveRest = viewModel::onRemoveRest,
            onAdjustSetRest = viewModel::onAdjustSetRest,
            onApplyRestToAll = viewModel::onApplyRestToAll,
            onSwap = viewModel::onSwapRequested,
            onAdjustRest = viewModel::onAdjustRest,
            onSkipRest = viewModel::onSkipRest,
            onMoveExercise = viewModel::onMoveExercise,
            onAddExercises = { showPicker = true },
            onCancelWorkout = { discardKind = DiscardKind.CANCEL },
            onCardioMinutes = viewModel::onCardioMinutesChanged,
            onCardioDistance = viewModel::onCardioDistanceChanged,
            onCardioEffort = viewModel::onCardioEffortChanged,
            onToggleCardio = viewModel::onToggleCardio,
            onRemoveExercise = viewModel::onRemoveExercise,
            onUndoRemove = viewModel::onUndoRemove,
            onApplySetAdjust = viewModel::onApplySetAdjust,
            onDismissSetAdjust = viewModel::onDismissSetAdjust,
            onSnoozePlateau = viewModel::onSnoozePlateau,
            onUseStartingWeight = viewModel::onUseStartingWeight
        ),
        modifier = modifier
    )
}

/** Stateless workout screen: progress bar, header, readiness line and the exercise list. */
@Composable
fun WorkoutBody(
    state: WorkoutUiState,
    nowMillis: Long,
    actions: WorkoutActions,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val (ticked, total) = countWorkingSets(state.exercises) // working sets only: warm-ups are never counted

    Column(modifier.fillMaxSize()) {
        // 4 dp progress bar at the very top: ticked sets / all sets (a finished workout being edited has none).
        if (!state.editMode) {
            LinearProgressIndicator(
                progress = { workoutProgress(ticked, total) },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = AutoFitTheme.colors.Ink,
                trackColor = AutoFitTheme.colors.Divider,
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }

        com.autofit.presentation.common.DemoBanner(Modifier.padding(horizontal = 20.dp))
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = actions.onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            if (state.editMode) {
                Column(Modifier.weight(1f)) {
                    Text("Edit workout", style = MaterialTheme.typography.titleMedium)
                    state.editSubtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                }
                TextAction("Save", onClick = actions.onSave, enabled = state.saveEnabled && !state.isLoading)
            } else {
            Text(
                state.routineDayName.ifBlank { "Workout" },
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f)
            )
            if (!state.isLoading) {
                Icon(
                    Icons.Filled.AccessTime,
                    contentDescription = "Elapsed time",
                    tint = AutoFitTheme.colors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    formatClock((nowMillis - state.startedAtMillis) / 1000),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, end = 8.dp)
                )
            }
            TextAction("Finish", onClick = actions.onFinish, enabled = state.canFinish, modifier = Modifier.testTag(TestTags.WORKOUT_FINISH))
            }
        }

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }
            return@Column
        }

        if (state.editMode) {
            EditTimesRow(state.editTimesText, actions.onEditTimes)
        } else {
            StatusDotLine(
                text = readinessLine(state.readinessLevel, state.readinessHasData, state.readinessIsDeload, state.readinessBeginnerHold),
                dotColor = state.readinessLevel.flagColor(),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).testTag(TestTags.WORKOUT_READINESS_LINE)
            )
        }

        HoldToReorderHost(
            items = state.exercises,
            // A swap updates by exercise index, so don't shuffle underneath one.
            enabled = state.exercises.none { it.isSwapping },
            title = { it.exercise.name },
            detail = { if (it.cardio != null) "Cardio" else plural(it.rows.size, "set", "sets") },
            onMove = actions.onMoveExercise,
            onDropped = { to -> scope.launch { listState.animateScrollToItem(to) } },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { reorderState ->
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                itemsIndexed(state.exercises) { index, exerciseState ->
                    val timer = state.restTimer?.takeIf { it.exerciseIndex == index }
                    if (exerciseState.cardio != null) {
                        CardioBlock(
                            state = exerciseState,
                            position = index + 1,
                            count = state.exercises.size,
                            headerModifier = Modifier.reorderHeader(reorderState, index),
                            onMinutesChanged = { actions.onCardioMinutes(index, it) },
                            onDistanceChanged = { actions.onCardioDistance(index, it) },
                            onEffortChanged = { actions.onCardioEffort(index, it) },
                            onToggle = { actions.onToggleCardio(index) },
                            onSwap = { actions.onSwap(index) },
                            onRemove = { actions.onRemoveExercise(index) },
                            editMode = state.editMode
                        )
                        return@itemsIndexed
                    }
                    ExerciseBlock(
                        state = exerciseState,
                        position = index + 1,
                        count = state.exercises.size,
                        readiness = state.readinessLevel,
                        restTimer = timer,
                        nowMillis = nowMillis,
                        headerModifier = Modifier.reorderHeader(reorderState, index),
                        settings = state.settings,
                        simplified = state.simplified,
                        cause = state.readinessCause,
                        demo = state.readinessIsDemo,
                        editMode = state.editMode,
                        // The one-tap row shows once every working set is ticked, and an unrated one goes away when a later exercise starts.
                        effortRowVisible = state.simplified && exerciseState.rows.isNotEmpty() &&
                            (exerciseState.effortTap != null ||
                                if (state.editMode) exerciseState.rows.any { it.isDone }
                                else exerciseState.rows.all { it.isDone } && state.exercises.drop(index + 1).none { it.anyDone }),
                        onEffortTap = { tap -> actions.onEffortTap(index, tap) },
                        onToggleWarmup = { id -> actions.onToggleWarmup(index, id) },
                        onToggleWarmupsOpen = { actions.onToggleWarmupsOpen(index) },
                        onSetRest = { set, seconds -> actions.onSetRest(index, set, seconds) },
                        onRemoveWarmup = { id -> actions.onRemoveWarmup(index, id) },
                        onFieldChanged = { set, field, text -> actions.onFieldChanged(index, set, field, text) },
                        onToggle = { set -> actions.onToggle(index, set) },
                        onAddSet = { actions.onAddSet(index) },
                        onDeleteSet = { set -> actions.onDeleteSet(index, set) },
                        onRemoveRest = { set -> actions.onRemoveRest(index, set) },
                        onAdjustSetRest = { set, delta -> actions.onAdjustSetRest(index, set, delta) },
                        onApplyRestToAll = { set -> actions.onApplyRestToAll(index, set) },
                        onSwap = { actions.onSwap(index) },
                        onRemove = { actions.onRemoveExercise(index) },
                        onAdjustRest = actions.onAdjustRest,
                        onSkipRest = actions.onSkipRest,
                        onApplySetAdjust = { actions.onApplySetAdjust(index) },
                        onDismissSetAdjust = { actions.onDismissSetAdjust(index) },
                        onSnoozePlateau = { actions.onSnoozePlateau(index) },
                        onUseStartingWeight = { actions.onUseStartingWeight(index) }
                    )
                }
                if (state.exercises.isEmpty()) {
                    item {
                        Text(
                            "No exercises. Add exercises to continue.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = AutoFitTheme.colors.TextSecondary,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SecondaryButton("Add exercises", onClick = actions.onAddExercises, modifier = Modifier.testTag(TestTags.WORKOUT_ADD))
                        if (state.editMode) {
                            if (!state.saveEnabled) {
                                Text(EDIT_NEEDS_A_SET, style = MaterialTheme.typography.labelSmall, color = AutoFitTheme.colors.TextSecondary)
                            }
                        } else {
                            PrimaryButton("Finish workout", onClick = actions.onFinish, enabled = state.canFinish)
                            TextAction(
                                "Cancel workout",
                                color = AutoFitTheme.colors.Fatigued,
                                onClick = actions.onCancelWorkout,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }
        }

        state.errorMessage?.let {
            Text(it, color = AutoFitTheme.colors.Fatigued, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp))
        }

        // "Removed <name>" with Undo. The ViewModel clears it after REMOVE_UNDO_MS, which also cancels this snackbar.
        val snackbarHost = remember { SnackbarHostState() }
        val removed = state.lastRemoved
        LaunchedEffect(removed?.token) {
            if (removed != null) {
                val result = snackbarHost.showSnackbar(
                    message = "Removed ${removed.exercise.exercise.name}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Indefinite
                )
                if (result == SnackbarResult.ActionPerformed) actions.onUndoRemove()
            }
        }
        SnackbarHost(snackbarHost)
    }
}

/** "Remove <name>? Its n logged sets will be discarded." Remove in Fatigued; there is no undo after confirming. */
@Composable
fun RemoveExerciseDialog(name: String, loggedCount: Int, isCardio: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AutoFitTheme.colors.Surface,
        title = { Text("Remove $name?") },
        text = {
            Text(if (isCardio) "Its logged cardio will be discarded." else "Its ${plural(loggedCount, "logged set", "logged sets")} will be discarded.")
        },
        confirmButton = { TextAction("Remove", color = AutoFitTheme.colors.Fatigued, onClick = onConfirm) },
        dismissButton = { TextAction("Cancel", onClick = onDismiss) }
    )
}

/** Keeps the display on while the workout screen is visible and restores the previous value afterwards. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
}

@Composable
private fun ExerciseBlock(
    state: ActiveExerciseUiState,
    position: Int,
    count: Int,
    readiness: ReadinessLevel,
    restTimer: RestTimerState?,
    nowMillis: Long,
    headerModifier: Modifier,
    settings: AppSettings,
    simplified: Boolean,
    cause: ReadinessCause,
    demo: Boolean,
    editMode: Boolean,
    effortRowVisible: Boolean,
    onEffortTap: (com.autofit.domain.model.EffortTap) -> Unit,
    onToggleWarmup: (Long) -> Unit,
    onToggleWarmupsOpen: () -> Unit,
    onSetRest: (Int, Int) -> Unit,
    onRemoveWarmup: (Long) -> Unit,
    onFieldChanged: (Int, SetField, String) -> Unit,
    onToggle: (Int) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (Int) -> Unit,
    onRemoveRest: (Int) -> Unit,
    onAdjustSetRest: (Int, Int) -> Unit,
    onApplyRestToAll: (Int) -> Unit,
    onSwap: () -> Unit,
    onRemove: () -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit,
    onApplySetAdjust: () -> Unit,
    onDismissSetAdjust: () -> Unit,
    onSnoozePlateau: () -> Unit,
    onUseStartingWeight: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var restDialogSet by remember { mutableStateOf<Int?>(null) }
    var platesOpen by rememberSaveable { mutableStateOf(false) }
    var plateTarget by rememberSaveable { mutableStateOf(settings.barWeightKg) }
    val isBarbellLift = Equipment.BARBELL in state.exercise.requiredEquipment
    val anyDone = state.rows.any { it.isDone }
    val isBodyweight = state.exercise.equipmentType.equals("Bodyweight", ignoreCase = true)
    // The "next" set is the first one not yet ticked; later ones get the faint outline.
    val nextSetNumber = state.rows.firstOrNull { !it.isDone }?.setNumber

    if (platesOpen) {
        PlatesSheet(
            targetKg = plateTarget,
            barKg = settings.barWeightKg,
            plates = settings.availablePlatesKg,
            onTargetChange = { plateTarget = it },
            onDismiss = { platesOpen = false }
        )
    }

    restDialogSet?.let { setNumber ->
        val row = state.rows.firstOrNull { it.setNumber == setNumber }
        if (row == null) {
            restDialogSet = null
        } else {
            RestTimeDialog(
                setNumber = setNumber,
                seconds = row.restSeconds,
                defaultSeconds = defaultRestSeconds(state.exercise.isCompound, settings),
                onSet = { seconds -> onSetRest(setNumber, seconds) },
                onAdjust = { delta -> onAdjustSetRest(setNumber, delta) },
                onNoRest = { onRemoveRest(setNumber) },
                onApplyToAll = { onApplyRestToAll(setNumber) },
                onDismiss = { restDialogSet = null }
            )
        }
    }

    Column(
        Modifier
            .testTag(TestTags.workoutEx(position))
            .fillMaxWidth()
            .border(BorderStroke(1.dp, AutoFitTheme.colors.Divider), RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            // The host picks the exercise up when a long-press starts inside this header.
            modifier = headerModifier.fillMaxWidth()
        ) {
            Column(Modifier.weight(1f)) {
                Text("Exercise $position of $count", style = MaterialTheme.typography.labelSmall)
                Text(state.exercise.name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp))
            }
            if (state.isSwapping) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = AutoFitTheme.colors.Ink)
            }
            if (isBarbellLift && !editMode) {
                TextAction("Plates", onClick = {
                    // Start from the first set's weight when it is a number, else from the empty bar.
                    plateTarget = state.rows.firstOrNull()?.kgText?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }
                        ?: settings.barWeightKg
                    platesOpen = true
                })
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (anyDone && !editMode) "Untick this exercise's sets to swap it" else "Swap exercise") },
                        enabled = (editMode || !anyDone) && !state.isSwapping,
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

        // Prescription and target belong to a live session; a finished workout being edited has neither.
        if (!editMode) {
            PrescriptionBox(state, position, isBodyweight, readiness, simplified, cause, demo, onUseStartingWeight)

            // Set-adjust: nothing changes without a tap on Apply.
            state.setAdjust?.let { SetAdjustPrompt(it.adjustment, onApplySetAdjust, onDismissSetAdjust) }

            // Plateau note: before the first tick only, never together with a set-adjust prompt.
            if (state.showPlateauNote) PlateauNote(onSwap, onSnoozePlateau)

            Text(
                // Simplified mode: "3 sets of 10-12 reps", no RIR.
                targetSummary(
                    state.targetSets, state.repRangeLow, state.repRangeHigh, if (simplified) null else state.targetRir,
                    deloadReps = state.recommendedReps.takeIf { state.prescription?.actionType == OverloadActionType.DELOAD }
                ),
                style = MaterialTheme.typography.labelMedium
            )
        }

        TableHeader(isBodyweight, showRir = !simplified)

        WarmupRows(state.warmups, state.warmupsOpen, onToggleWarmupsOpen, onToggleWarmup, onRemoveWarmup, showRir = !simplified)

        Column(Modifier.animateContentSize()) {
            state.rows.forEach { row ->
                // Keyed by rowId (setNumber changes on delete). Row and divider share one key,
                // so they leave together when the set is deleted.
                key(row.rowId) {
                    SwipeableSetRow(
                        row = row,
                        isNext = row.setNumber == nextSetNumber,
                        canDelete = state.rows.size > 1,
                        showRir = !simplified,
                        exercisePosition = position,
                        editable = editMode,
                        // Live session, weighted exercises only: edit mode and bodyweight keep their blank weights.
                        ghostSource = if (editMode || isBodyweight) null else ghostSourceFor(state.rows, row.setNumber),
                        onDelete = { onDeleteSet(row.setNumber) },
                        onFieldChanged = { field, text -> onFieldChanged(row.setNumber, field, text) },
                        onToggle = { onToggle(row.setNumber) }
                    )
                    if (!editMode) {
                        val running = restTimer?.takeIf { it.setNumber == row.setNumber }
                        RestDivider(
                            restSeconds = row.restSeconds,
                            runningTimer = running,
                            nowMillis = nowMillis,
                            onClick = { restDialogSet = row.setNumber },
                            onRemoveRest = { onRemoveRest(row.setNumber) },
                            onAdjust = onAdjustRest,
                            onSkip = onSkipRest
                        )
                    }
                }
            }
        }

        if (effortRowVisible) EffortRow(selected = state.effortTap, onTap = onEffortTap, position = position)

        TextAction(if (editMode) "+ Add set" else addSetLabel(state.restSeconds), onClick = onAddSet)
    }
}

/** One line under the prescription card with Apply and Dismiss; the whole block is one TalkBack description. */
@Composable
private fun SetAdjustPrompt(adjustment: SetAdjustment, onApply: () -> Unit, onDismiss: () -> Unit) {
    val prompt = setAdjustPrompt(adjustment)
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$prompt Actions: Apply, Dismiss." },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(prompt, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 48 dp minimum touch targets.
            TextAction("Apply", onClick = onApply, modifier = Modifier.heightIn(min = 48.dp))
            TextAction("Dismiss", onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}

private const val PLATEAU_NOTE = "No progress on this exercise in 4 sessions."

/** Neutral note under the prescription card; the prescription itself is unchanged. One TalkBack description. */
@Composable
private fun PlateauNote(onSwap: () -> Unit, onNotNow: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$PLATEAU_NOTE Actions: Swap exercise, Not now." },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(PLATEAU_NOTE, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextAction("Swap exercise", onClick = onSwap, modifier = Modifier.heightIn(min = 48.dp))
            TextAction("Not now", onClick = onNotNow, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}

/** The tinted prescription callout (or a neutral card for first-time and bodyweight exercises). */
@Composable
private fun PrescriptionBox(
    state: ActiveExerciseUiState,
    position: Int,
    isBodyweight: Boolean,
    readiness: ReadinessLevel,
    simplified: Boolean,
    cause: ReadinessCause,
    demo: Boolean,
    onUseStartingWeight: () -> Unit
) {
    // The plain-words reason replaces the engineer-speak rationale (cardio and first-time have no reason and keep theirs).
    val reasonDetail = state.reason?.let {
        reasonText(
            it, cause, simplified, roundedToKg = state.prescription?.recommendedWeightKg,
            percentInTitle = percentInSnappedTitle(state.prescription)
        )
    }
    val callout = buildPrescriptionCallout(
        state.prescription, state.overloadRationale, state.isFirstTimeExercise, isBodyweight,
        suggestion = state.startingSuggestion, repMax = state.repRangeHigh, reasonDetail = reasonDetail,
        reasonPercent = state.reason?.percent
    )
    // Collapsed by default; rememberSaveable so it survives rotation. Keyed by exercise so each card has its own.
    var expanded by rememberSaveable(state.exercise.id) { mutableStateOf(false) }
    when (callout) {
        is PrescriptionCallout.Neutral -> AppCard(Modifier.testTag(TestTags.workoutExCallout(position))) {
            Text(callout.text, style = MaterialTheme.typography.titleSmall)
            // Nothing is prefilled without this tap.
            if (callout.hasSuggestion) {
                TextAction("Use", onClick = onUseStartingWeight, modifier = Modifier.heightIn(min = 48.dp))
            }
        }

        is PrescriptionCallout.Flagged -> {
            // A deload is always Red; otherwise the callout takes today's readiness colour.
            val level = if (state.prescription?.actionType == OverloadActionType.DELOAD) ReadinessLevel.RED else readiness
            val canExpand = reasonDetail != null
            FlagCard(
                level,
                // One id per node: this replaces the old "why_this_weight" tag (androidTest updated to match).
                modifier = Modifier.testTag(TestTags.workoutExCallout(position)).then(
                    if (canExpand) Modifier.clickable(onClickLabel = "Show what this is based on") { expanded = !expanded }
                    else Modifier
                )
            ) {
                StatusDotLine(
                    text = callout.title,
                    dotColor = level.flagColor(),
                    textColor = level.flagDarkColor(),
                    bold = true
                )
                Text(
                    callout.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitTheme.colors.TextBody,
                    modifier = Modifier.padding(top = 4.dp).testTag(TestTags.workoutExReason(position))
                )
                callout.note?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
                if (canExpand && expanded) {
                    Text(
                        basedOnText(state.lastSession, cause, level, simplified, demo),
                        style = MaterialTheme.typography.labelMedium,
                        color = AutoFitTheme.colors.TextSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * Warm-up rows above the working sets: "W1, W2...", muted, Previous blank, RIR "-". Tickable and removable for this
 * session only; they are not saved and not counted (see WarmupRowUiState).
 */
@Composable
private fun WarmupRows(
    warmups: List<WarmupRowUiState>,
    open: Boolean,
    onToggleOpen: () -> Unit,
    onToggle: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    showRir: Boolean
) {
    if (!warmupHeaderVisible(warmups.size)) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // Folder-tab header: chevron (down = open, right = closed) + "Warm-up" + progress caption.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggleOpen).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (open) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (open) "Collapse warm-up" else "Expand warm-up",
                tint = AutoFitTheme.colors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text("Warm-up", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
            Text(warmupCaption(warmups.count { it.isDone }, warmups.size), style = MaterialTheme.typography.labelSmall)
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(tween(WARMUP_ANIM_MS)) + fadeIn(tween(WARMUP_ANIM_MS)),
            exit = shrinkVertically(tween(WARMUP_ANIM_MS)) + fadeOut(tween(WARMUP_ANIM_MS))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                warmups.forEach { w -> key(w.id) { SwipeableWarmupRow(w, onToggle, onRemove, showRir) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableWarmupRow(row: WarmupRowUiState, onToggle: (Long) -> Unit, onRemove: (Long) -> Unit, showRir: Boolean) {
    val currentOnRemove by rememberUpdatedState(onRemove)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.EndToStart) {
                currentOnRemove(row.id)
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
                Modifier.fillMaxSize().background(AutoFitTheme.colors.Fatigued, RoundedCornerShape(8.dp)).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) { Text("Remove", style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.OnInk) }
        }
    ) {
        Row(
            Modifier.fillMaxWidth().background(AutoFitTheme.colors.Surface).padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                row.label, Modifier.weight(W_SET), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary
            )
            Spacer(Modifier.weight(W_PREV)) // Previous column stays blank for warm-ups
            WarmupValue(formatKg(row.step.weightKg), Modifier.weight(W_FIELD))
            WarmupValue(row.step.reps.toString(), Modifier.weight(W_FIELD))
            if (showRir) {
                Text(
                    "-", Modifier.weight(W_FIELD), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextDisabled
                )
            }
            Box(Modifier.weight(W_TICK), contentAlignment = Alignment.Center) {
                TickCircle(done = row.isDone, isNext = false, onToggle = { onToggle(row.id) })
            }
        }
    }
}

/** A lighter, read-only value box (warm-up weights and reps are fixed by the plan). */
@Composable
private fun WarmupValue(text: String, modifier: Modifier) {
    Box(
        modifier.height(38.dp).background(AutoFitTheme.colors.Fill.copy(alpha = 0.5f), FieldShape),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AutoFitTheme.colors.TextSecondary, textAlign = TextAlign.Center))
    }
}

/** Edit mode: the "Date and time" row; tapping it opens the same edit-times sheet as the workout detail. */
@Composable
private fun EditTimesRow(text: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Date and time", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        Text(text ?: "", style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
    }
}

@Composable
private fun TableHeader(isBodyweight: Boolean, showRir: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell("Set", W_SET)
        HeaderCell("Previous", W_PREV)
        HeaderCell(if (isBodyweight) "+kg" else "kg", W_FIELD)
        HeaderCell("Reps", W_FIELD)
        if (showRir) HeaderCell("RIR", W_FIELD)
        Spacer(Modifier.weight(W_TICK))
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall
    )
}

/** Swipe left deletes the set (ticked or not). Disabled when it is the exercise's only set. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableSetRow(
    row: SetRowUiState,
    isNext: Boolean,
    canDelete: Boolean,
    showRir: Boolean,
    exercisePosition: Int,
    editable: Boolean,
    ghostSource: SetRowUiState?,
    onDelete: () -> Unit,
    onFieldChanged: (SetField, String) -> Unit,
    onToggle: () -> Unit
) {
    // The lambda must see the CURRENT setNumber: it changes when an earlier set is deleted.
    val currentOnDelete by rememberUpdatedState(onDelete)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            if (target == SwipeToDismissBoxValue.EndToStart) {
                currentOnDelete()
                true
            } else {
                false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = canDelete,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(AutoFitTheme.colors.Fatigued, RoundedCornerShape(8.dp)).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text("Delete", style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.OnInk)
            }
        }
    ) {
        Box(Modifier.background(AutoFitTheme.colors.Surface)) {
            SetRow(
                row = row, isNext = isNext, showRir = showRir, exercisePosition = exercisePosition,
                editable = editable, ghostSource = ghostSource,
                onFieldChanged = onFieldChanged, onToggle = onToggle
            )
        }
    }
}

@Composable
private fun SetRow(
    row: SetRowUiState,
    isNext: Boolean,
    showRir: Boolean,
    exercisePosition: Int,
    editable: Boolean,
    ghostSource: SetRowUiState?,
    onFieldChanged: (SetField, String) -> Unit,
    onToggle: () -> Unit
) {
    // A live session locks a ticked row until it is unticked; edit mode keeps every ticked row editable.
    val fieldsEnabled = editable || !row.isDone
    val ex = exercisePosition
    val n = row.setNumber
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.testTag(TestTags.setRow(ex, n)).fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                row.setNumber.toString(),
                modifier = Modifier.weight(W_SET),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (row.isDone) FontWeight.Bold else FontWeight.Normal,
                color = if (row.isDone) AutoFitTheme.colors.Ink else AutoFitTheme.colors.TextSecondary
            )
            Text(
                formatPrevious(row.previous),
                modifier = Modifier.weight(W_PREV),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = AutoFitTheme.colors.TextSecondary
            )
            CompactField(
                value = row.kgText,
                enabled = fieldsEnabled,
                isError = row.errorField == SetField.WEIGHT,
                keyboardType = KeyboardType.Decimal,
                onValueChange = { onFieldChanged(SetField.WEIGHT, it) },
                modifier = Modifier.weight(W_FIELD).testTag(TestTags.setWeight(ex, n)),
                ghost = ghostSource?.kgText,
                ghostDescription = ghostSource?.let { "Weight, ${it.kgText} kilograms, from set ${it.setNumber}" }
            )
            CompactField(
                value = row.repsText,
                enabled = fieldsEnabled,
                isError = row.errorField == SetField.REPS,
                keyboardType = KeyboardType.Number,
                onValueChange = { onFieldChanged(SetField.REPS, it) },
                modifier = Modifier.weight(W_FIELD).testTag(TestTags.setReps(ex, n))
            )
            if (showRir) {
                CompactField(
                    value = row.rirText,
                    enabled = fieldsEnabled,
                    isError = row.errorField == SetField.RIR,
                    keyboardType = KeyboardType.Decimal,
                    onValueChange = { onFieldChanged(SetField.RIR, it) },
                    modifier = Modifier.weight(W_FIELD).testTag(TestTags.setRir(ex, n))
                )
            }
            Box(Modifier.weight(W_TICK), contentAlignment = Alignment.Center) {
                TickCircle(done = row.isDone, isNext = isNext, onToggle = onToggle, modifier = Modifier.testTag(TestTags.setDone(ex, n)))
            }
        }
        // done-as-planned: the RIR on this row is the target, assumed (not typed). Live session only; untick to correct it.
        // ui-polish-v2 rule 13: one step larger and centred under the RIR value it explains (same column weights as the row).
        if (row.isDone && row.savedAsPlanned && showRir && !editable) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Spacer(Modifier.weight(W_SET + W_PREV + 2 * W_FIELD))
                Text(
                    "as planned",
                    modifier = Modifier.weight(W_FIELD).testTag(TestTags.setPlanned(ex, n)),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = AutoFitTheme.colors.TextSecondary
                )
                Spacer(Modifier.weight(W_TICK))
            }
        }
    }
}

/** 24 dp tick: filled Ink with a white check when done; Ink outline for the next set; faint outline for later ones. */
@Composable
internal fun TickCircle(done: Boolean, isNext: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    // 40 dp touch target around the 24 dp visual.
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClickLabel = if (done) "Untick set" else "Tick set", onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        val base = Modifier.size(24.dp).clip(CircleShape)
        when {
            done -> Box(base.background(AutoFitTheme.colors.Ink), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = AutoFitTheme.colors.OnInk, modifier = Modifier.size(15.dp))
            }
            else -> Box(base.border(BorderStroke(1.6.dp, if (isNext) AutoFitTheme.colors.Ink else AutoFitTheme.colors.LaterTickOutline), CircleShape))
        }
    }
}

/** BasicTextField in a Fill box: OutlinedTextField is too tall for six columns on a phone. */
@Composable
internal fun CompactField(
    value: String,
    enabled: Boolean,
    isError: Boolean,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Grey hint shown only while [value] is blank; ticking the row logs it (see ghostWeightFor). */
    ghost: String? = null,
    ghostDescription: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val textColor = if (enabled) AutoFitTheme.colors.Ink else AutoFitTheme.colors.TextSecondary
    val border = when {
        isError -> BorderStroke(1.4.dp, AutoFitTheme.colors.Fatigued)
        focused -> BorderStroke(1.4.dp, AutoFitTheme.colors.Ink)
        else -> null
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(AutoFitTheme.colors.Ink),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier
            .height(38.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(AutoFitTheme.colors.Fill, FieldShape)
            .then(if (border != null) Modifier.border(border, FieldShape) else Modifier)
            .then(
                if (value.isBlank() && ghostDescription != null) Modifier.semantics { contentDescription = ghostDescription }
                else Modifier
            ),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                if (value.isBlank() && ghost != null) {
                    Text(
                        ghost,
                        style = TextStyle(
                            color = AutoFitTheme.colors.TextDisabled, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                        )
                    )
                }
                inner()
            }
        }
    )
}

/**
 * Thin line with the rest time centred. Swipe left = remove rest after this set (the set stays and the
 * divider snaps back showing "No rest"); tap opens the rest dialog. While this row's timer runs it shows
 * a live countdown and controls instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestDivider(
    restSeconds: Int,
    runningTimer: RestTimerState?,
    nowMillis: Long,
    onClick: () -> Unit,
    onRemoveRest: () -> Unit,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit
) {
    if (runningTimer == null) {
        val hasRest = restSeconds > AutoFitConstants.REST_NONE_SECONDS
        val currentOnRemove by rememberUpdatedState(onRemoveRest)
        val dismissState = rememberSwipeToDismissBoxState(
            confirmValueChange = { target ->
                if (target == SwipeToDismissBoxValue.EndToStart) currentOnRemove()
                false // never dismisses: it always snaps back
            }
        )
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = false,
            enableDismissFromEndToStart = hasRest,
            backgroundContent = {
                Box(
                    Modifier.fillMaxSize().background(AutoFitTheme.colors.Fatigued).padding(end = 16.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text("Remove rest", style = MaterialTheme.typography.labelSmall, color = AutoFitTheme.colors.OnInk)
                }
            }
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(AutoFitTheme.colors.Surface)
                    .clickable(onClick = onClick)
                    .heightIn(min = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(Modifier.weight(1f), color = AutoFitTheme.colors.Divider)
                Text(
                    if (hasRest) formatClock(restSeconds.toLong()) else "No rest",
                    modifier = Modifier.background(AutoFitTheme.colors.Surface).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                )
                HorizontalDivider(Modifier.weight(1f), color = AutoFitTheme.colors.Divider)
            }
        }
        return
    }

    val remainingMillis = (runningTimer.endsAtMillis - nowMillis).coerceAtLeast(0L)
    val remainingSeconds = (remainingMillis + 999) / 1000
    val progress = 1f - remainingMillis / (runningTimer.totalSeconds * 1000f)
    val step = AutoFitConstants.REST_ADJUST_STEP_SEC

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = AutoFitTheme.colors.Ink,
            trackColor = AutoFitTheme.colors.Divider
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HoldText(restAdjustLabel(-step), restAdjustDescription(-step), onStep = { onAdjust(-step) })
            Text(
                formatClock(remainingSeconds),
                style = MaterialTheme.typography.titleMedium,
                color = AutoFitTheme.colors.Ink
            )
            HoldText(restAdjustLabel(step), restAdjustDescription(step), onStep = { onAdjust(step) })
            TextAction("Skip", onClick = onSkip)
        }
    }
}

/** Text button for the running timer that repeats while held. */
@Composable
private fun HoldText(label: String, description: String, onStep: () -> Unit) {
    Box(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp))
            .semantics(mergeDescendants = true) { contentDescription = description }
            .repeatOnHold(onStep).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = AutoFitTheme.colors.Ink) }
}

@Composable
private fun RestTimeDialog(
    setNumber: Int,
    seconds: Int,
    defaultSeconds: Int,
    onSet: (Int) -> Unit,
    onAdjust: (Int) -> Unit,
    onNoRest: () -> Unit,
    onApplyToAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val step = AutoFitConstants.REST_ADJUST_STEP_SEC
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AutoFitTheme.colors.Surface,
        title = {
            Text(
                if (seconds == AutoFitConstants.REST_NONE_SECONDS) "Rest after set $setNumber: none"
                else "Rest after set $setNumber: ${formatClock(seconds.toLong())}"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HoldButton(
                        restAdjustLabel(-step), onStep = { onAdjust(-step) },
                        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = restAdjustDescription(-step) }
                    )
                    Text(
                        if (seconds == AutoFitConstants.REST_NONE_SECONDS) "No rest" else formatClock(seconds.toLong()),
                        style = MaterialTheme.typography.titleLarge
                    )
                    HoldButton(
                        restAdjustLabel(step), onStep = { onAdjust(step) },
                        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = restAdjustDescription(step) }
                    )
                }
                // "No rest" -> restore the exercise default; a changed rest -> back to the default; at default -> nothing.
                when (val slot = restDialogSlot(seconds, defaultSeconds)) {
                    is RestDialogSlot.AddRest ->
                        PrimaryButton("Add ${formatClock(slot.seconds.toLong())} rest", onClick = { onSet(slot.seconds) })
                    is RestDialogSlot.Reset ->
                        SecondaryButton("Reset to ${formatClock(slot.seconds.toLong())}", onClick = { onSet(slot.seconds) })
                    RestDialogSlot.Hidden -> Unit
                }
                OutlinedButton(onClick = onNoRest, modifier = Modifier.fillMaxWidth()) { Text("No rest") }
                OutlinedButton(onClick = onApplyToAll, modifier = Modifier.fillMaxWidth()) { Text("Apply to all sets") }
            }
        },
        confirmButton = { TextAction("Done", onClick = onDismiss) }
    )
}

// ---- Previews ----

private val PreviewBench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet())
private val PreviewPushUp = MasterExercise(2, "Push-Up", "Chest", "Bodyweight", false, emptySet())

private fun previewRows(done: Int, total: Int, weight: String = "80.0"): List<SetRowUiState> =
    (1..total).map { n ->
        SetRowUiState(
            rowId = n.toLong(), setNumber = n, kgText = weight, repsText = "8", rirText = "2.0",
            isDone = n <= done, previous = PreviousSet(n, 77.5f, 8, 2f), restSeconds = 180
        )
    }

private fun previewExercise(
    exercise: MasterExercise = PreviewBench,
    rows: List<SetRowUiState> = previewRows(2, 4),
    firstTime: Boolean = false,
    info: PrescriptionInfo? = PrescriptionInfo(OverloadActionType.INCREASE_LOAD, 5f, 80f, 84f),
    origin: ExerciseOrigin = ExerciseOrigin.PLANNED
) = ActiveExerciseUiState(
    exercise = exercise, targetSets = rows.size, repRangeLow = 6, repRangeHigh = 10, targetRir = 2f,
    recommendedWeightKg = 84f, recommendedReps = 8, isFirstTimeExercise = firstTime,
    overloadRationale = "Fully recovered. Load increased 5.0% (beginner baseline + RIR surplus bonus).",
    rows = rows, restSeconds = 180, prescription = info, origin = origin
)

@Composable
private fun WorkoutPreviewHost(state: WorkoutUiState, now: Long = 1_000_000L) {
    AutoFitTheme { WorkoutBody(state, now, WorkoutActions()) }
}

private fun previewState(vararg exercises: ActiveExerciseUiState, timer: RestTimerState? = null) = WorkoutUiState(
    isLoading = false, routineDayName = "Push A", startedAtMillis = 0L, readinessLevel = ReadinessLevel.GREEN,
    readinessHasData = true, exercises = exercises.toList(), restTimer = timer
)

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 900)
@Preview(showBackground = true, heightDp = 900)
@Composable
private fun WorkoutMidSessionPreview() = WorkoutPreviewHost(
    previewState(
        previewExercise(origin = ExerciseOrigin.SWAPPED),
        previewExercise(PreviewBench.copy(id = 3, name = "Overhead Press"), previewRows(0, 3, "45.0")),
        // Rest timer running for set 2 of the first exercise.
        timer = RestTimerState(0, 2, endsAtMillis = 1_000_000L + 134_000L, totalSeconds = 180)
    )
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun WorkoutFirstTimePreview() = WorkoutPreviewHost(
    previewState(previewExercise(rows = previewRows(0, 3, ""), firstTime = true, info = null, origin = ExerciseOrigin.ADDED))
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun WorkoutBodyweightPreview() = WorkoutPreviewHost(
    previewState(previewExercise(PreviewPushUp, previewRows(0, 3, ""), firstTime = true, info = null))
)

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun WorkoutRedDeloadPreview() = WorkoutPreviewHost(
    previewState(
        previewExercise(info = PrescriptionInfo(OverloadActionType.DELOAD, -20f, 80f, 64f)),
    ).copy(readinessLevel = ReadinessLevel.RED)
)
