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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    viewModel: WorkoutViewModel,
    onWorkoutComplete: (workoutId: Long) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showLeaveDialog by remember { mutableStateOf(false) }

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
    LaunchedEffect(uiState.leaveWithoutSaving) {
        if (uiState.leaveWithoutSaving) onLeave()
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

    uiState.untickedConfirmCount?.let { count ->
        AlertDialog(
            onDismissRequest = viewModel::onDismissFinishConfirm,
            text = { Text("$count sets aren't ticked. Unticked sets are discarded.") },
            confirmButton = { TextButton(onClick = viewModel::onConfirmFinish) { Text("Finish anyway") } },
            dismissButton = { TextButton(onClick = viewModel::onDismissFinishConfirm) { Text("Keep training") } }
        )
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
                IconButton(onClick = { showLeaveDialog = true }) {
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

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            itemsIndexed(uiState.exercises) { index, exerciseState ->
                val timer = uiState.restTimer?.takeIf { it.exerciseIndex == index }
                ExerciseCard(
                    state = exerciseState,
                    restTimer = timer,
                    nowMillis = nowMillis,
                    onFieldChanged = { set, field, text -> viewModel.onSetFieldChanged(index, set, field, text) },
                    onToggle = { set -> viewModel.onToggleSet(index, set) },
                    onAddSet = { viewModel.onAddSet(index) },
                    onRemoveLastSet = { viewModel.onRemoveLastSet(index) },
                    onSwap = { viewModel.swapExercise(index) },
                    onSetRestSeconds = { viewModel.onSetRestSeconds(index, it) },
                    onAdjustRest = viewModel::onAdjustRest,
                    onSkipRest = viewModel::onSkipRest
                )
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
    onFieldChanged: (Int, SetField, String) -> Unit,
    onToggle: (Int) -> Unit,
    onAddSet: () -> Unit,
    onRemoveLastSet: () -> Unit,
    onSwap: () -> Unit,
    onSetRestSeconds: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var restDialogOpen by remember { mutableStateOf(false) }
    val anyDone = state.rows.any { it.isDone }
    val isBodyweight = state.exercise.equipmentType.equals("Bodyweight", ignoreCase = true)

    if (restDialogOpen) {
        RestTimeDialog(
            seconds = state.restSeconds,
            onChange = onSetRestSeconds,
            onDismiss = { restDialogOpen = false }
        )
    }

    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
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
                            text = { Text(if (anyDone) "Untick sets to swap" else "Swap exercise") },
                            enabled = !anyDone && !state.isSwapping,
                            onClick = {
                                menuOpen = false
                                onSwap()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Remove last set") },
                            enabled = state.rows.size > 1 && !state.rows.last().isDone,
                            onClick = {
                                menuOpen = false
                                onRemoveLastSet()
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

            state.swapError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            }

            TableHeader()

            state.rows.forEach { row ->
                SetRow(
                    row = row,
                    onFieldChanged = { field, text -> onFieldChanged(row.setNumber, field, text) },
                    onToggle = { onToggle(row.setNumber) }
                )
                val running = restTimer?.takeIf { it.setNumber == row.setNumber }
                RestDivider(
                    restSeconds = state.restSeconds,
                    runningTimer = running,
                    nowMillis = nowMillis,
                    onClick = { restDialogOpen = true },
                    onAdjust = onAdjustRest,
                    onSkip = onSkipRest
                )
            }

            OutlinedButton(onClick = onAddSet, modifier = Modifier.fillMaxWidth()) {
                Text("+ Add Set (${formatClock(state.restSeconds.toLong())})")
            }
        }
    }
}

@Composable
private fun TableHeader() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell("Set", W_SET)
        HeaderCell("Previous", W_PREV)
        HeaderCell("kg", W_FIELD)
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
            row.previous?.let { "${formatNumber(it.weightKg)} kg x ${it.reps}" } ?: "-",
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

/** Thin line with the rest time centred; while this row's timer runs it shows a live countdown and controls. */
@Composable
private fun RestDivider(
    restSeconds: Int,
    runningTimer: RestTimerState?,
    nowMillis: Long,
    onClick: () -> Unit,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit
) {
    if (runningTimer == null) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(Modifier.weight(1f))
            Text(
                formatClock(restSeconds.toLong()),
                modifier = Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(Modifier.weight(1f))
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
private fun RestTimeDialog(seconds: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    val step = AutoFitConstants.REST_STEP_SECONDS
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rest time") },
        text = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { onChange(seconds - step) }) { Text("-$step s") }
                Text(formatClock(seconds.toLong()), style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(onClick = { onChange(seconds + step) }) { Text("+$step s") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
