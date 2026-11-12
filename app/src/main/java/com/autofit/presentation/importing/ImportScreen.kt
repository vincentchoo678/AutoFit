package com.autofit.presentation.importing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.exercise.MUSCLE_GROUPS
import com.autofit.domain.importing.ImportBatchInfo
import com.autofit.domain.importing.WeightUnit
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Profile -> Import workout history. Local only: the file is read here and never leaves the phone. */
@Composable
fun ImportScreen(viewModel: ImportViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Storage Access Framework: no storage permission is needed for a file the user picks.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    try { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } catch (e: Exception) { null }
                }
                if (text == null) viewModel.onFileUnreadable() else viewModel.onFileText(text, uri.lastPathSegment?.substringAfterLast('/'))
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Import workout history", onBack = onBack)
        ImportContent(
            state = state,
            zone = ZoneId.systemDefault(),
            actions = ImportActions(
                onChooseFile = { picker.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) },
                onUnit = viewModel::onUnit,
                onUseFileNames = viewModel::onUseFileNames,
                onIncludeDrops = viewModel::onIncludeDrops,
                onDecision = viewModel::onDecision,
                onClearDecision = viewModel::onClearDecision,
                onCreateAllCustom = viewModel::onCreateAllCustom,
                onSkipAll = viewModel::onSkipAll,
                onApply = viewModel::onApply,
                onStartOver = viewModel::onStartOver,
                onRemoveRequested = viewModel::onRemoveRequested,
                onRemoveConfirmed = viewModel::onRemoveConfirmed,
                onRemoveDismissed = viewModel::onRemoveDismissed
            )
        )
    }
}

class ImportActions(
    val onChooseFile: () -> Unit = {},
    val onUnit: (WeightUnit) -> Unit = {},
    val onUseFileNames: (Boolean) -> Unit = {},
    val onIncludeDrops: (Boolean) -> Unit = {},
    val onDecision: (String, ExerciseDecision) -> Unit = { _, _ -> },
    val onClearDecision: (String) -> Unit = {},
    val onCreateAllCustom: () -> Unit = {},
    val onSkipAll: () -> Unit = {},
    val onApply: () -> Unit = {},
    val onStartOver: () -> Unit = {},
    val onRemoveRequested: (ImportBatchInfo) -> Unit = {},
    val onRemoveConfirmed: () -> Unit = {},
    val onRemoveDismissed: () -> Unit = {}
)

/** Stateless: every stage can be previewed from a state value. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportContent(state: ImportUiState, zone: ZoneId, actions: ImportActions, modifier: Modifier = Modifier) {
    var pickerFor by remember { mutableStateOf<ReviewItem?>(null) }

    Column(modifier.fillMaxSize()) {
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenHeader(title = "Import workout history", subtitle = "Supports CSV exports from the Strong app.")

        state.errorMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.Fatigued) }

        when (state.stage) {
            ImportStage.PICK -> PrimaryButton("Choose file", onClick = actions.onChooseFile)
            ImportStage.PARSING -> Text("Reading ${state.fileName ?: "the file"}...", style = MaterialTheme.typography.bodyLarge)
            ImportStage.IMPORTING -> {
                Text("Importing...", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
            ImportStage.DONE -> state.result?.let { r ->
                AppCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(resultTitle(r), style = MaterialTheme.typography.titleLarge)
                        Text(resultDetail(r), style = MaterialTheme.typography.bodyMedium)
                        SecondaryButton("Import another file", onClick = actions.onStartOver, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            ImportStage.PREVIEW -> {
                state.fileName?.let { Text(it, style = MaterialTheme.typography.labelMedium) }

                Text("Options", style = MaterialTheme.typography.titleMedium)
                Text("Weight unit in the file", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("kg", selected = state.options.unit == WeightUnit.KG, onClick = { actions.onUnit(WeightUnit.KG) })
                    ChoiceChip("lb", selected = state.options.unit == WeightUnit.LB, onClick = { actions.onUnit(WeightUnit.LB) })
                }
                Text("Workout names", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Use names from the file", selected = state.options.useFileNames, onClick = { actions.onUseFileNames(true) })
                    ChoiceChip("Name them \"Imported workout\"", selected = !state.options.useFileNames, onClick = { actions.onUseFileNames(false) })
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Include drop sets", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = state.options.includeDrops, onCheckedChange = actions.onIncludeDrops)
                }

                state.preview?.let { p ->
                    AppCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(previewHeadline(p, zone), style = MaterialTheme.typography.titleMedium)
                            Text(skippedLine(p), style = MaterialTheme.typography.bodyMedium)
                            cardioLine(p)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            Text(exercisesLine(p), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                if (state.review.isNotEmpty()) {
                    SectionDivider()
                    Text("Review exercises", style = MaterialTheme.typography.titleMedium)
                    Text("These names are not in AutoFit yet. Choose what to do with each one.", style = MaterialTheme.typography.bodySmall)
                    PrimaryButton("Create all as custom", onClick = actions.onCreateAllCustom)
                    SecondaryButton("Skip all", onClick = actions.onSkipAll)
                    Text("Applies to ${state.undecidedCount} names without a decision.", style = MaterialTheme.typography.labelSmall)
                    state.review.forEach { item ->
                        ReviewRow(
                            item = item,
                            decision = state.decisions[item.key],
                            onMatch = { pickerFor = item },
                            onCreate = { actions.onDecision(item.key, ExerciseDecision.CreateCustom(item.inferred)) },
                            onSkip = { actions.onDecision(item.key, ExerciseDecision.Skip) },
                            onEdit = { draft -> actions.onDecision(item.key, ExerciseDecision.CreateCustom(draft)) }
                        )
                    }
                }
            }
        }

        state.removedMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

        if (state.batches.isNotEmpty() && state.stage != ImportStage.IMPORTING) {
            SectionDivider()
            Text("Remove imported data", style = MaterialTheme.typography.titleMedium)
            state.batches.forEach { b ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${b.workoutCount} workouts", style = MaterialTheme.typography.bodyLarge)
                        Text("${importDate(b.firstStartMillis, zone)} - ${importDate(b.lastStartMillis, zone)}", style = MaterialTheme.typography.labelMedium)
                    }
                    TextAction("Remove", color = AutoFitTheme.colors.Fatigued, onClick = { actions.onRemoveRequested(b) })
                }
            }
        }
    }

    // Pinned outside the scroll area so Apply is reachable however long the review list is.
    if (state.stage == ImportStage.PREVIEW) {
        Column(Modifier.fillMaxWidth().background(AutoFitTheme.colors.Surface).navigationBarsPadding()) {
            SectionDivider()
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PrimaryButton("Apply", onClick = actions.onApply, enabled = state.canApply)
                if (!state.canApply && state.review.isNotEmpty()) {
                    Text("Decide every exercise above to continue.", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    }

    state.confirmRemove?.let { batch ->
        AlertDialog(
            onDismissRequest = actions.onRemoveDismissed,
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Remove imported data?") },
            text = { Text(removeConfirmText(batch.workoutCount)) },
            confirmButton = { TextAction("Delete", color = AutoFitTheme.colors.Fatigued, onClick = actions.onRemoveConfirmed) },
            dismissButton = { TextAction("Cancel", onClick = actions.onRemoveDismissed) }
        )
    }

    pickerFor?.let { item ->
        MatchPickerDialog(
            item = item,
            library = state.library,
            onPick = { ex ->
                actions.onDecision(item.key, ExerciseDecision.MatchTo(ex.id, ex.name))
                pickerFor = null
            },
            onDismiss = { pickerFor = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewRow(
    item: ReviewItem,
    decision: ExerciseDecision?,
    onMatch: () -> Unit,
    onCreate: () -> Unit,
    onSkip: () -> Unit,
    onEdit: (CustomDraft) -> Unit
) {
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall)
            Text(
                "${item.setCount} sets" + if (item.assisted) ", assisted (never merged with the normal exercise)" else "",
                style = MaterialTheme.typography.labelMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Match to...", selected = decision is ExerciseDecision.MatchTo, onClick = onMatch)
                ChoiceChip("Create as custom exercise", selected = decision is ExerciseDecision.CreateCustom, onClick = onCreate)
                ChoiceChip("Skip", selected = decision is ExerciseDecision.Skip, onClick = onSkip)
            }
            when (decision) {
                is ExerciseDecision.MatchTo -> Text("Matched to ${decision.exerciseName}", style = MaterialTheme.typography.bodyMedium)
                is ExerciseDecision.CreateCustom -> DraftEditor(decision.draft, onEdit)
                else -> Unit
            }
        }
    }
}

/** Group, equipment and type of the custom exercise that would be created (editable). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DraftEditor(draft: CustomDraft, onChange: (CustomDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Type", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("Strength", selected = !draft.isCardio, onClick = { onChange(draft.copy(isCardio = false, equipment = emptySet(), muscleGroup = MUSCLE_GROUPS.first())) })
            ChoiceChip("Cardio", selected = draft.isCardio, onClick = { onChange(draft.copy(isCardio = true, equipment = emptySet(), isCompound = false, muscleGroup = "Cardio")) })
        }
        if (!draft.isCardio) {
            Text("Muscle group", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MUSCLE_GROUPS.forEach { g -> ChoiceChip(g, selected = g == draft.muscleGroup, onClick = { onChange(draft.copy(muscleGroup = g)) }) }
            }
        }
        Text("Equipment (none = bodyweight)", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Equipment.entries.filter { (it in Equipment.CARDIO_ALL) == draft.isCardio }.forEach { e ->
                ChoiceChip(
                    e.label, selected = e in draft.equipment,
                    onClick = { onChange(draft.copy(equipment = if (e in draft.equipment) draft.equipment - e else draft.equipment + e)) }
                )
            }
        }
    }
}

/** "Match to...": a library or custom exercise, pre-filtered by the inferred muscle group. */
@Composable
private fun MatchPickerDialog(item: ReviewItem, library: List<MasterExercise>, onPick: (MasterExercise) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    val group = if (item.inferred.isCardio) "Cardio" else item.inferred.muscleGroup
    val shown = library
        .filter { showAll || it.primaryMuscleGroup.equals(group, ignoreCase = true) }
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AutoFitTheme.colors.Surface,
        title = { Text("Match ${item.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row {
                    ChoiceChip(if (showAll) "All exercises" else "Only $group", selected = true, onClick = { showAll = !showAll })
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.id }) { ex ->
                        Text(
                            ex.name + if (ex.isCustom) " (custom)" else "",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(ex) }.padding(vertical = 12.dp)
                        )
                        SectionDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextAction("Cancel", onClick = onDismiss) }
    )
}
