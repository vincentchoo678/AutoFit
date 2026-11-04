package com.autofit.presentation.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.exercise.MUSCLE_GROUPS
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.launch

/** What the sheet sends back when the user taps Save. */
class ExerciseDraft(
    val name: String,
    val muscleGroup: String,
    val required: Set<Equipment>,
    val isCompound: Boolean
)

/**
 * Create (or, with [editing], edit) a custom exercise. Custom exercises are user-typed text: they are usable
 * everywhere locally but never sent to the AI. In edit mode the name is fixed because routines reference
 * exercises by name.
 */
@Composable
fun ExerciseFormSheet(
    initialName: String,
    editing: MasterExercise?,
    submit: suspend (ExerciseDraft) -> CustomExerciseResult,
    onSaved: (MasterExercise) -> Unit,
    onDismiss: () -> Unit
) {
    AutoFitSheet(onDismiss = onDismiss) {
        ExerciseFormContent(initialName, editing, submit, onSaved)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseFormContent(
    initialName: String,
    editing: MasterExercise?,
    submit: suspend (ExerciseDraft) -> CustomExerciseResult,
    onSaved: (MasterExercise) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(editing?.name ?: initialName) }
    var group by rememberSaveable { mutableStateOf(editing?.primaryMuscleGroup ?: MUSCLE_GROUPS.first()) }
    var requiredTokens by rememberSaveable { mutableStateOf(editing?.requiredEquipment?.map { it.name }?.toSet() ?: emptySet()) }
    var compound by rememberSaveable { mutableStateOf(editing?.isCompound ?: true) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(if (editing == null) "Create exercise" else "Edit exercise", style = MaterialTheme.typography.titleLarge)

        if (editing == null) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Name") },
                singleLine = true,
                isError = error != null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AutoFitColors.Ink,
                    unfocusedBorderColor = AutoFitColors.Outline,
                    errorBorderColor = AutoFitColors.Fatigued
                ),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(editing.name, style = MaterialTheme.typography.titleMedium)
            Text("The name can't be changed because your routines use it.", style = MaterialTheme.typography.labelSmall)
        }

        Text("Muscle group", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MUSCLE_GROUPS.forEach { g -> ChoiceChip(g, selected = g == group, onClick = { group = g }) }
        }

        Text("Equipment needed (none = bodyweight)", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Equipment.entries.forEach { e ->
                ChoiceChip(
                    e.label,
                    selected = e.name in requiredTokens,
                    onClick = { requiredTokens = if (e.name in requiredTokens) requiredTokens - e.name else requiredTokens + e.name }
                )
            }
        }

        Text("Type", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("Compound", selected = compound, onClick = { compound = true })
            ChoiceChip("Isolation", selected = !compound, onClick = { compound = false })
        }

        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = AutoFitColors.Fatigued) }

        PrimaryButton(
            "Save",
            enabled = !saving,
            modifier = Modifier.padding(top = 4.dp),
            onClick = {
                saving = true
                val draft = ExerciseDraft(name, group, requiredTokens.mapNotNull { t -> Equipment.entries.firstOrNull { it.name == t } }.toSet(), compound)
                scope.launch {
                    when (val result = submit(draft)) {
                        is CustomExerciseResult.Saved -> onSaved(result.exercise)
                        is CustomExerciseResult.Invalid -> error = result.message
                        is CustomExerciseResult.Blocked -> error = result.reason
                        CustomExerciseResult.Deleted -> Unit
                    }
                    saving = false
                }
            }
        )
    }
}

@Preview(showBackground = true, heightDp = 640)
@Composable
private fun ExerciseFormPreview() {
    AutoFitTheme {
        Column(Modifier.padding(20.dp)) {
            ExerciseFormContent("Ring row", null, { CustomExerciseResult.Invalid("An exercise with this name already exists.") }, {})
        }
    }
}
