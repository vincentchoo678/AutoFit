package com.autofit.presentation.routine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import com.autofit.domain.routine.routineReminders
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.routine.RoutineNameResult
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import com.autofit.domain.routine.formatRelativeDay
import com.autofit.domain.routine.FolderNameCheck
import com.autofit.domain.routine.message
import com.autofit.domain.routine.summarizeExercises
import com.autofit.domain.routine.validateFolderName
import com.autofit.domain.routine.validateRoutineName
import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.PlannedExercise
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything the Routine tab can ask the rest of the app to do. */
class RoutineTabActions(
    val onGenerate: (activate: Boolean) -> Unit = {},
    val onBuildOwn: () -> Unit = {},
    val onEditRoutine: (id: Long) -> Unit = {},
    val onStartEmptyWorkout: () -> Unit = {},
    val onOpenRoutine: (id: Long?) -> Unit = {},
    val onSetActive: (id: Long) -> Unit = {},
    val onRename: (id: Long) -> Unit = {},
    val onDuplicate: (id: Long) -> Unit = {},
    val onRegenerate: () -> Unit = {},
    val onDelete: (id: Long) -> Unit = {},
    val onNewRoutine: () -> Unit = {},
    val onOpenDay: (Int) -> Unit = {},
    /** "From my history": opens the pick screen (local, no AI). */
    val onFromHistory: () -> Unit = {},
    // Folders (routine-folders)
    val onNewFolder: () -> Unit = {},
    val onToggleFolder: (folderId: Long) -> Unit = {},
    val onAddRoutineToFolder: (folderId: Long) -> Unit = {},
    val onRenameFolder: (folderId: Long) -> Unit = {},
    val onDeleteFolder: (folderId: Long) -> Unit = {},
    val onMoveRoutine: (routineId: Long) -> Unit = {},
    val onToggleMyRoutines: () -> Unit = {},
    /** A card was dropped on a folder (id) or on "My routines" (null). True = the routine really moved. */
    val onDropRoutine: (routineId: Long, targetFolderId: Long?) -> Boolean = { _, _ -> false }
)

private enum class PendingAction {
    NEW_SHEET, REGENERATE, RENAME, DELETE,
    NEW_FOLDER, RENAME_FOLDER, DELETE_FOLDER, ADD_TO_FOLDER, MOVE_ROUTINE
}

@Composable
fun RoutineSelectionScreen(
    viewModel: RoutineViewModel,
    userProfile: UserProfile,
    onStartWorkout: (routineId: Long?, routineDayName: String, plannedExercises: List<PlannedExercise>) -> Unit,
    onBuildOwn: () -> Unit,
    onEditRoutine: (routineId: Long) -> Unit,
    /** Opens the Generate screen; [activate] = the new routine becomes active at once. */
    onGenerate: (activate: Boolean) -> Unit,
    onStartEmptyWorkout: () -> Unit,
    onBack: () -> Unit,
    /** Opens "Build from your history" (local, no AI). */
    onFromHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pending by rememberSaveable { mutableStateOf<PendingAction?>(null) }
    var targetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var renameError by rememberSaveable { mutableStateOf<String?>(null) }
    var previewIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    // Folder dialogs: which folder, and the name being typed.
    var folderTargetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var folderNameText by rememberSaveable { mutableStateOf("") }
    var folderNameError by rememberSaveable { mutableStateOf<String?>(null) }

    // One-shot navigation: fires once when prepareWorkout() populates the payload, then clears it.
    LaunchedEffect(uiState.plannedExercisesForWorkout) {
        val planned = uiState.plannedExercisesForWorkout
        if (planned != null) {
            onStartWorkout(uiState.startRoutineId, uiState.selectedDayName, planned)
            viewModel.onNavigatedToWorkout()
        }
    }

    // Back inside another routine's day grid returns to the overview first.
    BackHandler(enabled = uiState.viewingRoutineId != null) { viewModel.viewRoutine(null) }

    val target = uiState.routines.firstOrNull { it.id == targetId }
    val actions = RoutineTabActions(
        onGenerate = onGenerate,
        onBuildOwn = onBuildOwn,
        onEditRoutine = onEditRoutine,
        onStartEmptyWorkout = onStartEmptyWorkout,
        onOpenRoutine = viewModel::viewRoutine,
        onSetActive = viewModel::setActive,
        onRename = { id ->
            targetId = id
            renameText = uiState.routines.firstOrNull { it.id == id }?.name.orEmpty()
            renameError = null
            pending = PendingAction.RENAME
        },
        onDuplicate = viewModel::duplicate,
        onRegenerate = { pending = PendingAction.REGENERATE },
        onDelete = { id ->
            targetId = id
            pending = PendingAction.DELETE
        },
        onNewRoutine = { pending = PendingAction.NEW_SHEET },
        onOpenDay = { previewIndex = it },
        onFromHistory = onFromHistory,
        onNewFolder = {
            folderTargetId = null
            folderNameText = ""
            folderNameError = null
            pending = PendingAction.NEW_FOLDER
        },
        onToggleFolder = viewModel::toggleFolder,
        onAddRoutineToFolder = { id -> folderTargetId = id; pending = PendingAction.ADD_TO_FOLDER },
        onRenameFolder = { id ->
            folderTargetId = id
            folderNameText = uiState.folders.firstOrNull { it.id == id }?.name.orEmpty()
            folderNameError = null
            pending = PendingAction.RENAME_FOLDER
        },
        onDeleteFolder = { id -> folderTargetId = id; pending = PendingAction.DELETE_FOLDER },
        onMoveRoutine = { id -> targetId = id; pending = PendingAction.MOVE_ROUTINE },
        onToggleMyRoutines = viewModel::toggleMyRoutines,
        onDropRoutine = viewModel::dropRoutine
    )

    // "Moved <name> to <folder>" with Undo after a drag. The ViewModel clears it after REMOVE_UNDO_MS, which also
    // cancels this snackbar (same pattern as "Removed <exercise>" on the workout screen).
    val snackbarHost = remember { SnackbarHostState() }
    val lastMove = uiState.lastMove
    LaunchedEffect(lastMove?.token) {
        if (lastMove != null) {
            val result = snackbarHost.showSnackbar(
                message = "Moved ${lastMove.name} to ${lastMove.targetName}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Indefinite
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoMove()
        }
    }

    // A tab root has no back arrow (like Today, History, Profile); system Back is handled by the BackHandler above and
    // the nav host. Inside another routine's day grid, "Back to routines" in the content returns to the overview.
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            RoutineHomeContent(
                state = uiState,
                profile = userProfile,
                actions = actions,
                modifier = Modifier.weight(1f)
            )
        }
        SnackbarHost(snackbarHost, Modifier.align(Alignment.BottomCenter))
    }

    val shown = uiState.shown
    val previewDay = shown?.routine?.days?.getOrNull(previewIndex ?: -1)
    if (previewDay != null) {
        DayPreviewSheet(
            day = previewDay,
            lastDone = lastDoneText(uiState.lastDoneByDay[previewDay.dayName], System.currentTimeMillis(), ZoneId.systemDefault()),
            exerciseInfo = uiState.exerciseInfo,
            onDismiss = { previewIndex = null },
            onStart = {
                // Same start path as before: select the day, then prepareWorkout().
                viewModel.selectDay(previewIndex ?: 0)
                previewIndex = null
                viewModel.prepareWorkout()
            }
        )
    }

    when (pending) {
        PendingAction.NEW_SHEET -> AutoFitSheet(onDismiss = { pending = null }) {
            NewRoutineOptions(
                activeName = uiState.active?.name,
                onGenerate = { pending = null; onGenerate(false) },
                onBuild = { pending = null; onBuildOwn() },
                onFromHistory = if (uiState.hasRecentHistory) ({ pending = null; onFromHistory() }) else null,
                onDuplicate = {
                    pending = null
                    uiState.active?.let { viewModel.duplicate(it.id) }
                }
            )
        }

        PendingAction.REGENERATE -> AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Regenerate routine?") },
            text = { Text("AutoFit will build a new routine from your profile. Your current routine is kept in Other routines.") },
            confirmButton = { TextAction("Regenerate", onClick = { pending = null; onGenerate(true) }) },
            dismissButton = { TextAction("Cancel", onClick = { pending = null }) }
        )

        PendingAction.RENAME -> AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Rename routine") },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it; renameError = null },
                        singleLine = true,
                        isError = renameError != null
                    )
                    renameError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = AutoFitTheme.colors.Fatigued) }
                }
            },
            confirmButton = {
                TextAction("Save", onClick = {
                    when (val result = validateRoutineName(renameText)) {
                        is RoutineNameResult.Valid -> {
                            targetId?.let { viewModel.rename(it, result.name) }
                            pending = null
                        }
                        is RoutineNameResult.Invalid -> renameError = result.message
                    }
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { pending = null }) }
        )

        PendingAction.DELETE -> AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Delete ${target?.name ?: "this routine"}? Your workout history is kept.") },
            confirmButton = {
                TextAction("Delete", color = AutoFitTheme.colors.Fatigued, onClick = {
                    pending = null
                    targetId?.let { viewModel.deleteRoutine(it) }
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { pending = null }) }
        )

        PendingAction.NEW_FOLDER, PendingAction.RENAME_FOLDER -> {
            val renaming = pending == PendingAction.RENAME_FOLDER
            // When renaming, the folder's own current name does not count as a duplicate.
            val others = uiState.folders.filter { it.id != folderTargetId }.map { it.name }
            AlertDialog(
                onDismissRequest = { pending = null },
                containerColor = AutoFitTheme.colors.Surface,
                title = { Text(if (renaming) "Rename folder" else "New folder") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = folderNameText,
                            onValueChange = { folderNameText = it; folderNameError = null },
                            singleLine = true,
                            isError = folderNameError != null
                        )
                        folderNameError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = AutoFitTheme.colors.Fatigued) }
                    }
                },
                confirmButton = {
                    TextAction(if (renaming) "Save" else "Create", onClick = {
                        val check = validateFolderName(folderNameText, others)
                        if (check is FolderNameCheck.Valid) {
                            if (renaming) folderTargetId?.let { viewModel.renameFolder(it, check.name) } else viewModel.createFolder(check.name)
                            pending = null
                        } else {
                            folderNameError = check.message()
                        }
                    })
                },
                dismissButton = { TextAction("Cancel", onClick = { pending = null }) }
            )
        }

        PendingAction.DELETE_FOLDER -> {
            val folder = uiState.folders.firstOrNull { it.id == folderTargetId }
            val count = folder?.let { uiState.routinesIn(it.id).size } ?: 0
            AlertDialog(
                onDismissRequest = { pending = null },
                containerColor = AutoFitTheme.colors.Surface,
                title = {
                    val verb = if (count == 1) "moves" else "move"
                    Text("Delete ${folder?.name ?: "this folder"}? Its ${plural(count, "routine", "routines")} $verb to My routines.")
                },
                confirmButton = {
                    TextAction("Delete", color = AutoFitTheme.colors.Fatigued, onClick = {
                        pending = null
                        folderTargetId?.let { viewModel.deleteFolder(it) }
                    })
                },
                dismissButton = { TextAction("Cancel", onClick = { pending = null }) }
            )
        }

        PendingAction.ADD_TO_FOLDER -> AutoFitSheet(onDismiss = { pending = null }) {
            val folder = uiState.folders.firstOrNull { it.id == folderTargetId }
            // Routines that are not already in this folder; picking one moves it here.
            val candidates = uiState.routines.filter { it.folderId != folderTargetId }
            Text("Add routine${folder?.let { " to ${it.name}" }.orEmpty()}", style = MaterialTheme.typography.titleLarge)
            if (candidates.isEmpty()) {
                Text("Every routine is already in this folder.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            } else {
                LazyColumn(Modifier.padding(top = 8.dp)) {
                    items(candidates, key = { it.id }) { r ->
                        Text(
                            r.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.fillMaxWidth().clickableRow {
                                folderTargetId?.let { viewModel.moveRoutine(r.id, it) }
                                pending = null
                            }.padding(vertical = 12.dp)
                        )
                        SectionDivider()
                    }
                }
            }
        }

        PendingAction.MOVE_ROUTINE -> AutoFitSheet(onDismiss = { pending = null }) {
            Text("Move ${target?.name ?: "routine"} to", style = MaterialTheme.typography.titleLarge)
            Column(Modifier.padding(top = 8.dp)) {
                uiState.folders.forEach { folder ->
                    Text(
                        folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().clickableRow {
                            targetId?.let { viewModel.moveRoutine(it, folder.id) }
                            pending = null
                        }.padding(vertical = 12.dp)
                    )
                    SectionDivider()
                }
                Text(
                    "No folder",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().clickableRow {
                        targetId?.let { viewModel.moveRoutine(it, null) }
                        pending = null
                    }.padding(vertical = 12.dp)
                )
            }
        }

        null -> Unit
    }

    uiState.activationPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = viewModel::dismissActivation,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Make ${prompt.name} your active routine?") },
            confirmButton = { TextAction("Make active", onClick = viewModel::confirmActivation) },
            dismissButton = { TextAction("Keep current", onClick = viewModel::dismissActivation) }
        )
    }

    if (uiState.choosingActive) {
        AlertDialog(
            onDismissRequest = viewModel::dismissChoosingActive,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Choose your active routine") },
            text = {
                LazyColumn {
                    items(uiState.routines, key = { it.id }) { r ->
                        Text(
                            r.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.fillMaxWidth().clickableRow { viewModel.setActive(r.id) }.padding(vertical = 12.dp)
                        )
                        SectionDivider()
                    }
                }
            },
            confirmButton = { TextAction("None for now", onClick = viewModel::dismissChoosingActive) }
        )
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))

private fun lastDoneText(millis: Long?, now: Long, zone: ZoneId): String =
    if (millis == null) "Not done yet" else "Last done: ${formatRelativeDay(millis, now, zone)}"

/** Stateless: the active routine, its day grid, the "Your routines" folders and the New routine entry points. */
@Composable
fun RoutineHomeContent(
    state: RoutineUiState,
    profile: UserProfile,
    actions: RoutineTabActions,
    modifier: Modifier = Modifier
) {
    val shown = state.shown
    val zone = remember { ZoneId.systemDefault() }

    Column(
        // Top padding: this screen has no app bar any more, so the header would sit right under the status bar.
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        when {
            state.isLoading || !state.hasLoadedSavedRoutine -> {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
                }
            }

            shown == null -> {
                ScreenHeader(
                    title = "No routine yet",
                    subtitle = "Let AutoFit build one from your profile, or pick exercises yourself.",
                    modifier = Modifier.padding(top = 8.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Generate with AI", onClick = { actions.onGenerate(true) })
                    SecondaryButton("Build my own", onClick = actions.onBuildOwn)
                    TextAction("Start an empty workout", onClick = actions.onStartEmptyWorkout)
                }
                // A user who deleted the active routine but still has others lands here: let them pick one.
                if (state.routines.isNotEmpty()) YourRoutinesSection(state, zone, actions)
            }

            else -> {
                RoutineHeader(shown, profileSubtitle(profile), actions)
                if (state.viewingRoutineId != null) {
                    TextAction("Back to routines", onClick = { actions.onOpenRoutine(null) })
                }
                DayGrid(shown.routine.days, state, zone, actions.onOpenDay)
                // The gentle reminders card is not shown on this screen any more; it stays in the routine editor.

                if (state.viewingRoutineId == null) {
                    // One block, so the two rows sit together instead of 20 dp apart like the page sections.
                    Column {
                        TextAction("Start an empty workout", onClick = actions.onStartEmptyWorkout)
                        TextAction("+ New routine", onClick = actions.onNewRoutine)
                    }
                    if (state.routines.isNotEmpty()) YourRoutinesSection(state, zone, actions)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        state.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DayGrid(days: List<RoutineDay>, state: RoutineUiState, zone: ZoneId, onOpenDay: (Int) -> Unit) {
    val now = System.currentTimeMillis()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        days.withIndex().chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { (index, day) ->
                    Box(Modifier.weight(1f)) {
                        DayCard(day, lastDoneText(state.lastDoneByDay[day.dayName], now, zone)) { onOpenDay(index) }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RoutineHeader(routine: SavedRoutine, subtitle: String, actions: RoutineTabActions) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.weight(1f)) {
            ScreenHeader(
                title = routine.name,
                // AI-built routines say so; custom and old routines of unknown origin stay neutral.
                overline = if (routine.source == RoutineSource.AI) "Built for you" else "Your routine",
                subtitle = subtitle
            )
            if (routine.isActive) InfoChip("Active", Modifier.padding(top = 8.dp))
        }
        RoutineMenu(routine, routine.isActive, actions)
    }
}

@Composable
internal fun RoutineMenu(routine: SavedRoutine, isActive: Boolean, actions: RoutineTabActions, showMove: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Routine options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!isActive) DropdownMenuItem(text = { Text("Set as active") }, onClick = { open = false; actions.onSetActive(routine.id) })
            DropdownMenuItem(text = { Text("Edit") }, onClick = { open = false; actions.onEditRoutine(routine.id) })
            DropdownMenuItem(text = { Text("Rename") }, onClick = { open = false; actions.onRename(routine.id) })
            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { open = false; actions.onDuplicate(routine.id) })
            // Cards only: files the routine in a folder (or in none).
            if (showMove) DropdownMenuItem(text = { Text("Move to folder...") }, onClick = { open = false; actions.onMoveRoutine(routine.id) })
            if (isActive) DropdownMenuItem(text = { Text("Regenerate with AI") }, onClick = { open = false; actions.onRegenerate() })
            DropdownMenuItem(text = { Text("Delete") }, onClick = { open = false; actions.onDelete(routine.id) })
        }
    }
}

@Composable
fun NewRoutineOptions(
    activeName: String?,
    onGenerate: () -> Unit,
    onBuild: () -> Unit,
    onDuplicate: () -> Unit,
    /** Null hides "From my history" (no workout finished in the window). */
    onFromHistory: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("New routine", style = MaterialTheme.typography.titleLarge)
        PrimaryButton("Generate with AI", onClick = onGenerate)
        SecondaryButton("Build my own", onClick = onBuild)
        if (onFromHistory != null) SecondaryButton("From my history", onClick = onFromHistory)
        if (activeName != null) SecondaryButton("Duplicate $activeName", onClick = onDuplicate)
    }
}

@Composable
private fun DayCard(day: RoutineDay, lastDone: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Text(day.dayName, style = MaterialTheme.typography.titleMedium)
        Text(
            summarizeExercises(day.exercises.map { it.exerciseName }),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = AutoFitTheme.colors.TextBody,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)
        )
        Text(lastDone, style = MaterialTheme.typography.labelSmall)
    }
}

/** The sheet that opens when a day card is tapped (extracted so the instrumented test uses the production sheet). */
@Composable
fun DayPreviewSheet(
    day: RoutineDay,
    lastDone: String,
    exerciseInfo: Map<String, MasterExercise>,
    onDismiss: () -> Unit,
    onStart: () -> Unit
) {
    // Fully expanded from the start: with the default (partially expanded) state a tall day was laid out at full height
    // but shifted down, so "Start workout" sat below the screen until the sheet was dragged up.
    AutoFitSheet(onDismiss = onDismiss, skipPartiallyExpanded = true) {
        DayPreviewContent(day, lastDone, exerciseInfo, onStart)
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
        // The list scrolls; the footer below is pinned (a weighted child is measured last, after the footer).
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(day.exercises) { exercise ->
                RoutineExerciseRow(exercise, exerciseInfo[exercise.exerciseName.lowercase()])
                SectionDivider()
            }
        }
        Column(Modifier.navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusDotLine(previewFooter(day), AutoFitTheme.colors.Recovered)
            PrimaryButton("Start workout", onClick = onStart)
        }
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
            if (exercise.isCardio) {
                Text("${exercise.minutes} min", style = MaterialTheme.typography.titleSmall)
                Text(exercise.effort.label, style = MaterialTheme.typography.labelSmall)
            } else {
                Text(setsRepsText(exercise.sets, exercise.repRangeLow, exercise.repRangeHigh), style = MaterialTheme.typography.titleSmall)
                if (!LocalSimplifiedMode.current) {
                    Text("RIR ${String.format(Locale.US, "%.1f", exercise.targetRir)}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

// ---- Previews ----

private val PreviewProfile = UserProfile(
    ExperienceLevel.CONSISTENT, TrainingGoal.HYPERTROPHY, 4, TrainingLocation.GYM, emptySet()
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

private fun saved(id: Long, name: String, source: RoutineSource, active: Boolean) =
    SavedRoutine(id, PreviewRoutine.copy(routineName = name), source, 1_730_000_000_000L, active)

@Composable
private fun HomePreviewHost(state: RoutineUiState) {
    AutoFitTheme { RoutineHomeContent(state, PreviewProfile, RoutineTabActions()) }
}

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun RoutineHomeActivePlusOthersPreview() = HomePreviewHost(
    RoutineUiState(
        hasLoadedSavedRoutine = true,
        routines = listOf(
            saved(1, "Upper / Lower Split", RoutineSource.AI, true),
            saved(2, "Home Dumbbells", RoutineSource.CUSTOM, false),
            saved(3, "Old routine", RoutineSource.UNKNOWN, false)
        ),
        lastDoneByDay = mapOf("Push A" to System.currentTimeMillis())
    )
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
