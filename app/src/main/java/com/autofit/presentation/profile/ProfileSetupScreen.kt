package com.autofit.presentation.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.presentation.common.BackTopAppBar

@Composable
fun ProfileSetupScreen(
    viewModel: ProfileViewModel,
    onSaved: (wasEditing: Boolean, regenerateRoutine: Boolean) -> Unit,
    /** Shown as a back arrow in edit mode only. */
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val saveResult = uiState.saveResult

    // One-shot: navigate once, then clear the flag so it can't re-fire on recomposition.
    // A stale routine waits for the dialog below instead.
    LaunchedEffect(saveResult) {
        if (saveResult != null && !saveResult.routineIsStale) {
            viewModel.onSaveHandled()
            onSaved(saveResult.wasEditing, false)
        }
    }

    if (saveResult != null && saveResult.routineIsStale) {
        val finish = { regenerate: Boolean ->
            viewModel.onSaveHandled()
            onSaved(saveResult.wasEditing, regenerate)
        }
        AlertDialog(
            onDismissRequest = { finish(false) },
            text = {
                Text("Your saved routine was built for a different profile. Regenerate it now? This uses one AI request.")
            },
            confirmButton = { TextButton(onClick = { finish(true) }) { Text("Regenerate now") } },
            dismissButton = { TextButton(onClick = { finish(false) }) { Text("Keep current routine") } }
        )
    }

    if (!uiState.isLoaded) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    Column(modifier.fillMaxSize()) {
        // First-run setup has no back: there is nowhere to go back to without a profile.
        if (uiState.isEditing && onBack != null) {
            BackTopAppBar(title = "Profile", onBack = onBack)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Set up your profile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Shapes every routine AutoFit builds for you.", style = MaterialTheme.typography.bodyMedium)

            SectionTitle("Experience level")
            SingleChoiceGroup(
                options = ExperienceLevel.entries,
                selected = uiState.experienceLevel,
                label = { it.label() },
                onSelect = viewModel::selectExperience
            )

            SectionTitle("Primary goal")
            SingleChoiceGroup(
                options = TrainingGoal.entries,
                selected = uiState.primaryGoal,
                label = { it.label() },
                onSelect = viewModel::selectGoal
            )

            SectionTitle("Training days per week")
            DaysStepper(
                days = uiState.daysPerWeek,
                onDecrement = viewModel::decrementDays,
                onIncrement = viewModel::incrementDays
            )

            SectionTitle("Where do you train?")
            SingleChoiceGroup(
                options = TrainingLocation.entries,
                selected = uiState.trainingLocation,
                label = { it.label() },
                onSelect = viewModel::selectLocation
            )
            when (uiState.trainingLocation) {
                TrainingLocation.GYM -> Text(
                    "Full gym: every exercise is available.",
                    style = MaterialTheme.typography.bodyMedium
                )
                TrainingLocation.HOME -> {
                    Text(
                        "Bodyweight exercises are always included. What else do you have?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    HomeEquipmentChecklist(
                        selected = uiState.homeEquipment,
                        onToggle = viewModel::toggleHomeEquipment
                    )
                    Text(
                        "A pull-up bar or resistance bands unlock more back and biceps exercises.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Button(
                onClick = viewModel::save,
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save profile")
            }
            Text(
                "You can change this anytime",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun <T> SingleChoiceGroup(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        role = Role.RadioButton
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(label(option), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun HomeEquipmentChecklist(selected: Set<Equipment>, onToggle: (Equipment) -> Unit) {
    Column {
        Equipment.HOME_OPTIONS.forEach { equipment ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = equipment in selected,
                        onValueChange = { onToggle(equipment) },
                        role = Role.Checkbox
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = equipment in selected, onCheckedChange = null)
                Text(equipment.label, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun DaysStepper(days: Int, onDecrement: () -> Unit, onIncrement: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedButton(onClick = onDecrement, enabled = days > ProfileUiState.MIN_DAYS) { Text("−") }
        Text("$days days a week", style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = onIncrement, enabled = days < ProfileUiState.MAX_DAYS) { Text("+") }
    }
}

private fun ExperienceLevel.label(): String = when (this) {
    ExperienceLevel.BEGINNER -> "Beginner"
    ExperienceLevel.INTERMEDIATE -> "Intermediate"
}

private fun TrainingLocation.label(): String = when (this) {
    TrainingLocation.GYM -> "Gym"
    TrainingLocation.HOME -> "Home"
}

private fun TrainingGoal.label(): String = when (this) {
    TrainingGoal.HYPERTROPHY -> "Hypertrophy"
    TrainingGoal.STRENGTH -> "Strength"
    TrainingGoal.GENERAL_FITNESS -> "General fitness"
}
