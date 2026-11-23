package com.autofit.presentation.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.AGE_RANGE_MESSAGE
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.FEWER_DAYS_HINT
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.suggestsFewerDays
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.AgeField
import com.autofit.presentation.common.ui.ChoiceCard
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StepperButton
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme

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
            containerColor = AutoFitTheme.colors.Surface,
            text = {
                Text("Your saved routine was built for a different profile. Regenerate it now? This uses one AI request.")
            },
            confirmButton = { TextAction("Regenerate now", onClick = { finish(true) }) },
            dismissButton = { TextAction("Keep current routine", onClick = { finish(false) }) }
        )
    }

    Column(modifier.fillMaxSize()) {
        // First-run setup has no back: there is nowhere to go back to without a profile.
        val hasTopBar = uiState.isLoaded && uiState.isEditing && onBack != null
        if (hasTopBar) {
            BackTopAppBar(title = PROFILE_EDIT_TOP_BAR, onBack = onBack)
        }
        if (!uiState.isLoaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }
        } else {
            ProfileContent(
                state = uiState,
                onSelectExperience = viewModel::selectExperience,
                onAgeChange = viewModel::onAgeChange,
                onSelectGender = viewModel::selectGender,
                onSelectDailyActivity = viewModel::selectDailyActivity,
                onSelectGoal = viewModel::selectGoal,
                onDecrementDays = viewModel::decrementDays,
                onIncrementDays = viewModel::incrementDays,
                onSelectLocation = viewModel::selectLocation,
                onToggleEquipment = viewModel::toggleHomeEquipment,
                onTogglePool = viewModel::toggleHasPool,
                onSave = viewModel::save,
                modifier = Modifier.weight(1f),
                headerTitle = profileHeaderTitle(uiState.isEditing, hasTopBar)
            )
        }
    }
}

/** Stateless form; previews drive it with fake [ProfileUiState] values. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileContent(
    state: ProfileUiState,
    onSelectExperience: (ExperienceLevel) -> Unit,
    onAgeChange: (String) -> Unit,
    onSelectGender: (Gender) -> Unit,
    onSelectDailyActivity: (DailyActivity) -> Unit,
    onSelectGoal: (TrainingGoal) -> Unit,
    onDecrementDays: () -> Unit,
    onIncrementDays: () -> Unit,
    onSelectLocation: (TrainingLocation) -> Unit,
    onToggleEquipment: (Equipment) -> Unit,
    onTogglePool: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null when the top bar already names the page (rule 14); the subtitle still shows. */
    headerTitle: String? = profileHeaderTitle(state.isEditing, hasTopBar = false)
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (headerTitle != null) {
            ScreenHeader(title = headerTitle, subtitle = PROFILE_SUBTITLE)
        } else {
            Text(PROFILE_SUBTITLE, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
        }

        SectionDivider()
        Section("Experience level") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExperienceLevel.entries.forEach { level ->
                    ChoiceCard(
                        label = level.label,
                        description = level.description,
                        selected = level == state.experienceLevel,
                        onClick = { onSelectExperience(level) },
                        modifier = Modifier.testTag(TestTags.profileLevel(level.name.lowercase()))
                    )
                }
            }
        }

        SectionDivider()
        Section("About you") {
            AgeField(state.ageText, onAgeChange, state.ageError)
            Text("Gender", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Gender.entries.forEach { gender ->
                    ChoiceChip(gender.label, selected = gender == state.gender, onClick = { onSelectGender(gender) })
                }
            }
        }

        SectionDivider()
        Section("How active is your day?") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DailyActivity.entries.forEach { activity ->
                    ChoiceCard(activity.label, selected = activity == state.dailyActivity, onClick = { onSelectDailyActivity(activity) })
                }
            }
            if (state.activityError) {
                Text("Choose the one that fits best.", style = MaterialTheme.typography.labelSmall, color = AutoFitTheme.colors.Fatigued)
            }
        }

        SectionDivider()
        Section("Primary goal") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrainingGoal.entries.forEach { goal ->
                    ChoiceChip(
                        label = goal.label(),
                        selected = goal == state.primaryGoal,
                        onClick = { onSelectGoal(goal) }
                    )
                }
            }
        }

        SectionDivider()
        Section("Training days per week") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${state.daysPerWeek}", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "days a week",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitTheme.colors.TextSecondary,
                    modifier = Modifier.padding(start = 8.dp).weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepperButton("−", "Fewer training days", onDecrementDays, state.daysPerWeek > ProfileUiState.MIN_DAYS)
                    StepperButton("+", "More training days", onIncrementDays, state.daysPerWeek < ProfileUiState.MAX_DAYS)
                }
            }
            // A gentle suggestion, never a block.
            if (state.experienceLevel.suggestsFewerDays(state.daysPerWeek)) {
                Text(FEWER_DAYS_HINT, style = MaterialTheme.typography.labelSmall)
            }
        }

        SectionDivider()
        Section("Equipment access") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TrainingLocation.entries.forEach { location ->
                    ChoiceChip(
                        label = location.label(),
                        selected = location == state.trainingLocation,
                        onClick = { onSelectLocation(location) }
                    )
                }
            }
            if (state.trainingLocation == TrainingLocation.HOME) {
                Text("What do you have?", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Equipment.HOME_OPTIONS.forEach { equipment ->
                        ChoiceChip(
                            label = equipment.label,
                            selected = equipment in state.homeEquipment,
                            onClick = { onToggleEquipment(equipment) }
                        )
                    }
                }
                Text("Cardio equipment", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Equipment.CARDIO_OPTIONS.forEach { equipment ->
                        ChoiceChip(
                            label = equipment.label,
                            selected = equipment in state.homeEquipment,
                            onClick = { onToggleEquipment(equipment) }
                        )
                    }
                }
                // Bodyweight exercises never need equipment, so they are always offered.
                Text("Bodyweight exercises and outdoor cardio are always included.", style = MaterialTheme.typography.labelSmall)
            } else {
                Text("Full gym: every exercise and cardio machine is available.", style = MaterialTheme.typography.labelSmall)
            }
            // The pool is its own tick for both places: a gym is not assumed to have one.
            ChoiceChip(
                label = Equipment.POOL.label,
                selected = state.hasPool,
                onClick = onTogglePool
            )
        }

        PrimaryButton("Save profile", onClick = onSave, enabled = !state.isSaving, modifier = Modifier.testTag(TestTags.PROFILE_SAVE))
        Text(
            "You can change this anytime",
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        content()
    }
}

private fun TrainingLocation.label(): String = when (this) {
    TrainingLocation.GYM -> "Full gym"
    TrainingLocation.HOME -> "Home"
}

private fun TrainingGoal.label(): String = when (this) {
    TrainingGoal.HYPERTROPHY -> "Hypertrophy"
    TrainingGoal.STRENGTH -> "Strength"
    TrainingGoal.GENERAL_FITNESS -> "General fitness"
}

// ---- Previews ----

@Composable
private fun ProfilePreviewHost(state: ProfileUiState) {
    AutoFitTheme {
        ProfileContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ProfileFirstLaunchPreview() = ProfilePreviewHost(ProfileUiState(isLoaded = true))

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProfileHomeEquipmentPreview() = ProfilePreviewHost(
    ProfileUiState(
        isLoaded = true, isEditing = true, experienceLevel = ExperienceLevel.CONSISTENT, ageText = "15", ageError = AGE_RANGE_MESSAGE, dailyActivity = DailyActivity.ON_FEET,
        primaryGoal = TrainingGoal.STRENGTH, daysPerWeek = 3, trainingLocation = TrainingLocation.HOME,
        homeEquipment = setOf(Equipment.DUMBBELLS, Equipment.BENCH)
    )
)

private const val PROFILE_SUBTITLE = "Shapes every routine AutoFit builds for you."

/** Top bar title when editing an existing profile (rule 14). */
const val PROFILE_EDIT_TOP_BAR = "Edit profile"

/** The page title under the top bar: none when the top bar already names the page (rule 14: one title). */
fun profileHeaderTitle(isEditing: Boolean, hasTopBar: Boolean): String? = when {
    isEditing && hasTopBar -> null
    isEditing -> "Your profile"
    else -> "Set up your profile"
}
