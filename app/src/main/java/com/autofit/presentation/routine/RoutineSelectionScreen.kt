package com.autofit.presentation.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.routine.formatRelativeDay
import com.autofit.domain.routine.summarizeExercises
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.PlannedExercise
import java.time.ZoneId
import java.util.Locale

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
    var showRegenerateDialog by rememberSaveable { mutableStateOf(false) }
    var showBuildNewDialog by rememberSaveable { mutableStateOf(false) }
    var previewIndex by rememberSaveable { mutableStateOf<Int?>(null) }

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
        RoutineHomeContent(
            state = uiState,
            profile = userProfile,
            onOpenDay = { previewIndex = it },
            onGenerate = onGenerate,
            onBuildOwn = onBuildOwn,
            onEditRoutine = onEditRoutine,
            onRegenerate = { showRegenerateDialog = true },
            onBuildNew = { showBuildNewDialog = true },
            modifier = Modifier.weight(1f)
        )
    }

    val previewDay = uiState.routine?.days?.getOrNull(previewIndex ?: -1)
    if (previewDay != null) {
        AutoFitSheet(onDismiss = { previewIndex = null }) {
            DayPreviewContent(
                day = previewDay,
                lastDone = lastDoneText(uiState.lastDoneByDay[previewDay.dayName], System.currentTimeMillis(), ZoneId.systemDefault()),
                exerciseInfo = uiState.exerciseInfo,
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
            containerColor = AutoFitColors.Surface,
            title = { Text("Build new routine?") },
            text = { Text("This will replace your current routine when you save.") },
            confirmButton = {
                TextAction("Continue", onClick = {
                    showBuildNewDialog = false
                    onBuildOwn()
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { showBuildNewDialog = false }) }
        )
    }

    if (showRegenerateDialog) {
        AlertDialog(
            onDismissRequest = { showRegenerateDialog = false },
            containerColor = AutoFitColors.Surface,
            title = { Text("Regenerate routine?") },
            text = { Text("This replaces your current routine and uses one AI request.") },
            confirmButton = {
                TextAction("Regenerate", onClick = {
                    showRegenerateDialog = false
                    onGenerate()
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { showRegenerateDialog = false }) }
        )
    }
}

private fun lastDoneText(millis: Long?, now: Long, zone: ZoneId): String =
    if (millis == null) "Not done yet" else "Last done: ${formatRelativeDay(millis, now, zone)}"

/** Stateless: header, empty state or day-card grid. */
@Composable
fun RoutineHomeContent(
    state: RoutineUiState,
    profile: UserProfile,
    onOpenDay: (Int) -> Unit,
    onGenerate: () -> Unit,
    onBuildOwn: () -> Unit,
    onEditRoutine: () -> Unit,
    onRegenerate: () -> Unit,
    onBuildNew: () -> Unit,
    modifier: Modifier = Modifier
) {
    val routine = state.routine
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        when {
            state.isLoading || !state.hasLoadedSavedRoutine -> {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AutoFitColors.Ink, trackColor = AutoFitColors.Divider)
                }
            }

            routine == null -> {
                ScreenHeader(
                    title = "No routine yet",
                    subtitle = "Let AutoFit build one from your profile, or pick exercises yourself.",
                    modifier = Modifier.padding(top = 8.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Generate with AI", onClick = onGenerate)
                    SecondaryButton("Build my own", onClick = onBuildOwn)
                }
            }

            else -> {
                RoutineHeader(
                    name = routine.routineName,
                    subtitle = profileSubtitle(profile),
                    onEdit = onEditRoutine,
                    onRegenerate = onRegenerate,
                    onBuildNew = onBuildNew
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
                            lastDone = lastDoneText(state.lastDoneByDay[day.dayName], now, zone),
                            onClick = { onOpenDay(index) }
                        )
                    }
                }
            }
        }

        state.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RoutineHeader(
    name: String,
    subtitle: String,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onBuildNew: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        // The saved routine has no AI/custom marker, so the overline is the neutral "Your routine".
        ScreenHeader(title = name, overline = "Your routine", subtitle = subtitle, modifier = Modifier.weight(1f))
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
    AppCard(onClick = onClick) {
        Text(day.dayName, style = MaterialTheme.typography.titleMedium)
        Text(
            summarizeExercises(day.exercises.map { it.exerciseName }),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = AutoFitColors.TextBody,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)
        )
        Text(lastDone, style = MaterialTheme.typography.labelSmall)
    }
}

/** Stateless sheet body: list-style rows, "all verified" footer, Start workout. */
@Composable
fun DayPreviewContent(
    day: RoutineDay,
    lastDone: String,
    exerciseInfo: Map<String, MasterExercise>,
    onStart: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(day.dayName, style = MaterialTheme.typography.titleLarge)
            Text(lastDone, style = MaterialTheme.typography.labelMedium)
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(day.exercises) { exercise ->
                RoutineExerciseRow(exercise, exerciseInfo[exercise.exerciseName.lowercase()])
                SectionDivider()
            }
        }
        StatusDotLine(previewFooter(day), AutoFitColors.Recovered)
        PrimaryButton("Start workout", onClick = onStart)
    }
}

@Composable
private fun RoutineExerciseRow(exercise: RoutineExercise, info: MasterExercise?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleMedium)
            val detail = exerciseDetailLine(info?.primaryMuscleGroup, info?.equipmentType)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.labelMedium)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(setsRepsText(exercise.sets, exercise.repRangeLow, exercise.repRangeHigh), style = MaterialTheme.typography.titleSmall)
            Text("RIR ${String.format(Locale.US, "%.1f", exercise.targetRir)}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

// ---- Previews ----

private val PreviewProfile = UserProfile(
    ExperienceLevel.INTERMEDIATE, TrainingGoal.HYPERTROPHY, 4, TrainingLocation.GYM, emptySet()
)

private val PreviewRoutine = GeneratedRoutine(
    "Upper / Lower Split",
    listOf(
        RoutineDay("Push A", listOf(
            RoutineExercise("Barbell Bench Press", 4, 6, 10, 2f),
            RoutineExercise("Overhead Press", 3, 8, 12, 2f),
            RoutineExercise("Triceps Pushdown", 3, 10, 15, 1f),
            RoutineExercise("Lateral Raise", 3, 12, 15, 1f)
        )),
        RoutineDay("Pull A", listOf(RoutineExercise("Barbell Row", 4, 6, 10, 2f), RoutineExercise("Lat Pulldown", 3, 8, 12, 2f))),
        RoutineDay("Legs", listOf(RoutineExercise("Back Squat", 4, 5, 8, 2f)))
    )
)

@Composable
private fun HomePreviewHost(state: RoutineUiState) {
    AutoFitTheme { RoutineHomeContent(state, PreviewProfile, {}, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun RoutineHomeAiPreview() = HomePreviewHost(
    RoutineUiState(hasLoadedSavedRoutine = true, routine = PreviewRoutine, lastDoneByDay = mapOf("Push A" to System.currentTimeMillis()))
)

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun RoutineHomeCustomPreview() = HomePreviewHost(
    RoutineUiState(hasLoadedSavedRoutine = true, routine = PreviewRoutine.copy(routineName = "My Routine"))
)

@Preview(showBackground = true, heightDp = 500)
@Composable
private fun RoutineHomeEmptyPreview() = HomePreviewHost(RoutineUiState(hasLoadedSavedRoutine = true))

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun DayPreviewSheetPreview() {
    AutoFitTheme {
        Column(Modifier.padding(horizontal = 20.dp)) {
            DayPreviewContent(PreviewRoutine.days.first(), "Last done: Yesterday", emptyMap(), {})
        }
    }
}
