package com.autofit.presentation.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.material3.Card
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import com.autofit.domain.workout.formatPrevious
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import com.autofit.presentation.common.HoldToReorderHost
import com.autofit.presentation.common.reorderHeader
import kotlinx.coroutines.launch
import com.autofit.presentation.routine.ExercisePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.SolidColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.flagColor
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.formatClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Column weights shared by the header and every row so the table lines up.
private const val W_SET = 0.55f
private const val W_PREV = 1.5f
private const val W_FIELD = 1f
private const val W_TICK = 0.8f

private enum class DiscardKind { LEAVE, CANCEL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    viewModel: WorkoutViewModel,
    onWorkoutComplete: (workoutId: Long) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var discardKind by remember { mutableStateOf<DiscardKind?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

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

    val tickedCount = uiState.exercises.sumOf { ex -> ex.rows.count { it.isDone } }

    discardKind?.let { kind ->
        AlertDialog(
            onDismissRequest = { discardKind = null },
            title = { if (kind == DiscardKind.LEAVE) Text("Discard workout?") },
            text = {
                when {
                    kind == DiscardKind.CANCEL -> Text("Discard this workout? All ticked sets will be deleted.")
                    tickedCount > 0 -> Text("$tickedCount ticked sets will be deleted.")
                    else -> Text("This workout will be removed.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    discardKind = null
                    viewModel.discardWorkout()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { discardKind = null }) { Text("Keep training") } }
        )
    }

    if (uiState.showEmptyFinishConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissEmptyFinish,
            title = { Text("No sets logged") },
            text = { Text("You haven't ticked any sets, so there is nothing to save. Finishing will discard this workout.") },
            confirmButton = { TextButton(onClick = viewModel::onConfirmDiscardEmpty) { Text("Discard workout") } },
            dismissButton = { TextButton(onClick = viewModel::onDismissEmptyFinish) { Text("Keep training") } }
        )
    }

    uiState.untickedConfirmCount?.let { count ->
        AlertDialog(
            onDismissRequest = viewModel::onDismissFinishConfirm,
            text = { Text("$count sets aren't ticked. Unticked sets are discarded.") },
            confirmButton = { TextButton(onClick = viewModel::onConfirmFinish) { Text("Finish anyway") } },
            dismissButton = { TextButton(onClick = viewModel::onDismissFinishConfirm) { Text("Keep training") } }
        )
    }

    SwapSheet(
        state = uiState.swapSheet,
        onDismiss = viewModel::onSwapDismiss,
        onPickFromList = viewModel::onSwapPickFromList,
        onSelect = viewModel::onSwapSelect,
        onConfirm = viewModel::onSwapConfirm
    )

    if (showPicker) {
        ExercisePicker(
            allExercises = uiState.allExercises,
            availableEquipment = uiState.availableEquipment,
            alreadyInDay = uiState.exercises.map { it.exercise.name }.toSet(),
            onConfirm = {
                viewModel.addExercises(it)
                showPicker = false
            },
            onClose = { showPicker = false },
            modifier = modifier
        )
        return
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(uiState.routineDayName.ifBlank { "Workout" }, fontWeight = FontWeight.Bold)
                    if (!uiState.isLoading) {
                        if (uiState.readinessEvaluatedToday) {
                            Text(
                                "Today's readiness: ${readinessWord(uiState.readinessLevel)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = uiState.readinessLevel.flagColor(),
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                "Readiness not checked today: keeping loads steady.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.size(12.dp))
                            Icon(Icons.Filled.AccessTime, contentDescription = "Elapsed time", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(
                                formatClock((nowMillis - uiState.startedAtMillis) / 1000),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = { discardKind = DiscardKind.LEAVE }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                Button(onClick = viewModel::onFinishClicked, enabled = !uiState.isLoading) { Text("Finish") }
                Spacer(Modifier.size(8.dp))
            },
            // MainActivity's Scaffold already pads for the status bar; don't add the inset twice.
            windowInsets = WindowInsets(0, 0, 0, 0)
        )

        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        HoldToReorderHost(
            items = uiState.exercises,
            // A swap updates by exercise index, so don't shuffle underneath one.
            enabled = uiState.exercises.none { it.isSwapping },
            title = { it.exercise.name },
            detail = { "${it.rows.size} sets" },
            onMove = viewModel::onMoveExercise,
            onDropped = { to -> scope.launch { listState.animateScrollToItem(to) } },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { reorderState ->
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                itemsIndexed(uiState.exercises) { index, exerciseState ->
                    val timer = uiState.restTimer?.takeIf { it.exerciseIndex == index }
                    ExerciseCard(
                        state = exerciseState,
                        restTimer = timer,
                        nowMillis = nowMillis,
                        headerModifier = Modifier.reorderHeader(reorderState, index),
                        onFieldChanged = { set, field, text -> viewModel.onSetFieldChanged(index, set, field, text) },
                        onToggle = { set -> viewModel.onToggleSet(index, set) },
                        onAddSet = { viewModel.onAddSet(index) },
                        onDeleteSet = { set -> viewModel.onDeleteSet(index, set) },
                        onRemoveRest = { set -> viewModel.onRemoveRest(index, set) },
                        onAdjustSetRest = { set, delta -> viewModel.onAdjustSetRest(index, set, delta) },
                        onApplyRestToAll = { set -> viewModel.onApplyRestToAll(index, set) },
                        onSwap = { viewModel.onSwapRequested(index) },
                        onAdjustRest = viewModel::onAdjustRest,
                        onSkipRest = viewModel::onSkipRest
                    )
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Add Exercises")
                        }
                        OutlinedButton(
                            onClick = { discardKind = DiscardKind.CANCEL },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Cancel Workout", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        uiState.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun readinessWord(level: ReadinessLevel): String = when (level) {
    ReadinessLevel.GREEN -> "Recovered"
    ReadinessLevel.YELLOW -> "Moderate"
    ReadinessLevel.RED -> "Fatigued"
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
private fun ExerciseCard(
    state: ActiveExerciseUiState,
    restTimer: RestTimerState?,
    nowMillis: Long,
    headerModifier: Modifier,
    onFieldChanged: (Int, SetField, String) -> Unit,
    onToggle: (Int) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (Int) -> Unit,
    onRemoveRest: (Int) -> Unit,
    onAdjustSetRest: (Int, Int) -> Unit,
    onApplyRestToAll: (Int) -> Unit,
    onSwap: () -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var restDialogSet by remember { mutableStateOf<Int?>(null) }
    val anyDone = state.rows.any { it.isDone }
    val isBodyweight = state.exercise.equipmentType.equals("Bodyweight", ignoreCase = true)

    restDialogSet?.let { setNumber ->
        val row = state.rows.firstOrNull { it.setNumber == setNumber }
        if (row == null) {
            restDialogSet = null
        } else {
            RestTimeDialog(
                setNumber = setNumber,
                seconds = row.restSeconds,
                onAdjust = { delta -> onAdjustSetRest(setNumber, delta) },
                onNoRest = { onRemoveRest(setNumber) },
                onApplyToAll = { onApplyRestToAll(setNumber) },
                onDismiss = { restDialogSet = null }
            )
        }
    }

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                // The host picks the exercise up when a long-press starts inside this header.
                modifier = headerModifier.fillMaxWidth()
            ) {
                Text(
                    state.exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (state.isSwapping) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Exercise options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (anyDone) "Untick this exercise's sets to swap it" else "Swap exercise") },
                            enabled = !anyDone && !state.isSwapping,
                            onClick = {
                                menuOpen = false
                                onSwap()
                            }
                        )
                    }
                }
            }

            Text(
                "${state.targetSets} sets x ${state.repRangeLow}-${state.repRangeHigh} reps @ RIR ${"%.1f".format(state.targetRir)}",
                style = MaterialTheme.typography.bodyMedium
            )

            if (!state.isFirstTimeExercise) {
                Text(state.overloadRationale, style = MaterialTheme.typography.bodySmall)
            } else if (!isBodyweight) {
                Text(
                    "No previous data: enter your starting weight",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            TableHeader(isBodyweight)

            Column(Modifier.animateContentSize()) {
                state.rows.forEach { row ->
                    // Keyed by rowId (setNumber changes on delete). Row and divider share one key,
                    // so they leave together when the set is deleted.
                    key(row.rowId) {
                        SwipeableSetRow(
                            row = row,
                            canDelete = state.rows.size > 1,
                            onDelete = { onDeleteSet(row.setNumber) },
                            onFieldChanged = { field, text -> onFieldChanged(row.setNumber, field, text) },
                            onToggle = { onToggle(row.setNumber) }
                        )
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

            OutlinedButton(onClick = onAddSet, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (state.restSeconds == AutoFitConstants.REST_NONE_SECONDS) "+ Add Set (no rest)"
                    else "+ Add Set (${formatClock(state.restSeconds.toLong())})"
                )
            }
        }
    }
}

@Composable
private fun TableHeader(isBodyweight: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell("Set", W_SET)
        HeaderCell("Previous", W_PREV)
        HeaderCell(if (isBodyweight) "+kg" else "kg", W_FIELD)
        HeaderCell("Reps", W_FIELD)
        HeaderCell("RIR", W_FIELD)
        Spacer(Modifier.weight(W_TICK))
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Swipe left deletes the set (ticked or not). Disabled when it is the exercise's only set. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableSetRow(
    row: SetRowUiState,
    canDelete: Boolean,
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
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.error, RoundedCornerShape(8.dp)).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete set", tint = MaterialTheme.colorScheme.onError)
            }
        }
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            SetRow(row = row, onFieldChanged = onFieldChanged, onToggle = onToggle)
        }
    }
}

@Composable
private fun SetRow(
    row: SetRowUiState,
    onFieldChanged: (SetField, String) -> Unit,
    onToggle: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            row.setNumber.toString(),
            modifier = Modifier.weight(W_SET),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            formatPrevious(row.previous),
            modifier = Modifier.weight(W_PREV),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CompactField(
            value = row.kgText,
            enabled = !row.isDone,
            isError = row.errorField == SetField.WEIGHT,
            keyboardType = KeyboardType.Decimal,
            onValueChange = { onFieldChanged(SetField.WEIGHT, it) },
            modifier = Modifier.weight(W_FIELD)
        )
        CompactField(
            value = row.repsText,
            enabled = !row.isDone,
            isError = row.errorField == SetField.REPS,
            keyboardType = KeyboardType.Number,
            onValueChange = { onFieldChanged(SetField.REPS, it) },
            modifier = Modifier.weight(W_FIELD)
        )
        CompactField(
            value = row.rirText,
            enabled = !row.isDone,
            isError = row.errorField == SetField.RIR,
            keyboardType = KeyboardType.Decimal,
            onValueChange = { onFieldChanged(SetField.RIR, it) },
            modifier = Modifier.weight(W_FIELD)
        )
        Box(Modifier.weight(W_TICK), contentAlignment = Alignment.Center) {
            Checkbox(checked = row.isDone, onCheckedChange = { onToggle() })
        }
    }
}

/** BasicTextField in a rounded box: OutlinedTextField is too tall for six columns on a phone. */
@Composable
private fun CompactField(
    value: String,
    enabled: Boolean,
    isError: Boolean,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = when {
        isError -> colors.error
        !enabled -> colors.outlineVariant
        else -> colors.outline
    }
    val textColor = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.5f)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(color = textColor, fontSize = 14.sp, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier
            .height(36.dp)
            .background(
                if (enabled) colors.surface else colors.surfaceVariant.copy(alpha = 0.5f),
                RoundedCornerShape(8.dp)
            )
            .border(BorderStroke(if (isError) 2.dp else 1.dp, borderColor), RoundedCornerShape(8.dp)),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) { inner() }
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
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.outlineVariant).padding(end = 16.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Text("Remove rest", style = MaterialTheme.typography.labelSmall)
                }
            }
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(onClick = onClick)
                    .heightIn(min = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(Modifier.weight(1f))
                Text(
                    if (hasRest) formatClock(restSeconds.toLong()) else "No rest",
                    modifier = Modifier.padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(Modifier.weight(1f))
            }
        }
        return
    }

    val remainingMillis = (runningTimer.endsAtMillis - nowMillis).coerceAtLeast(0L)
    val remainingSeconds = (remainingMillis + 999) / 1000
    val progress = 1f - remainingMillis / (runningTimer.totalSeconds * 1000f)
    val step = AutoFitConstants.REST_STEP_SECONDS

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { onAdjust(-step) }) { Text("-$step") }
            Text(
                formatClock(remainingSeconds),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(onClick = { onAdjust(step) }) { Text("+$step") }
            TextButton(onClick = onSkip) { Text("Skip") }
        }
    }
}

@Composable
private fun RestTimeDialog(
    setNumber: Int,
    seconds: Int,
    onAdjust: (Int) -> Unit,
    onNoRest: () -> Unit,
    onApplyToAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val step = AutoFitConstants.REST_STEP_SECONDS
    AlertDialog(
        onDismissRequest = onDismiss,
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
                    OutlinedButton(onClick = { onAdjust(-step) }) { Text("-$step s") }
                    Text(
                        if (seconds == AutoFitConstants.REST_NONE_SECONDS) "No rest" else formatClock(seconds.toLong()),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    OutlinedButton(onClick = { onAdjust(step) }) { Text("+$step s") }
                }
                OutlinedButton(onClick = onNoRest, modifier = Modifier.fillMaxWidth()) { Text("No rest") }
                OutlinedButton(onClick = onApplyToAll, modifier = Modifier.fillMaxWidth()) { Text("Apply to all sets") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
