package com.autofit.presentation.routine

import com.autofit.presentation.common.format.plural
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.FlagCard
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.common.ui.dimmed
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme

/** What the Generate screen is showing. Derived from [RoutineUiState] so rotation keeps it. */
sealed interface GenerateState {
    data object Idle : GenerateState
    data object Loading : GenerateState
    data class Failed(val message: String, val rejectedName: String?) : GenerateState
}

internal fun generateStateOf(isLoading: Boolean, failure: GenerationFailure?): GenerateState = when {
    isLoading -> GenerateState.Loading
    failure != null -> GenerateState.Failed(failure.message, failure.rejectedName)
    else -> GenerateState.Idle
}

@Composable
fun GenerateScreen(
    viewModel: RoutineViewModel,
    profile: UserProfile,
    /** true = the new routine becomes active at once (Regenerate); false = kept, and the user is asked. */
    activate: Boolean,
    onGenerated: () -> Unit,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenRoutine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // One-shot: success pops back to Routine home, which observes the saved routine itself.
    LaunchedEffect(uiState.generationSucceeded) {
        if (uiState.generationSucceeded) {
            viewModel.onGenerationHandled()
            onGenerated()
        }
    }

    val leave = {
        // Back while loading cancels the request job; otherwise just drop any old failure.
        if (uiState.isLoading) viewModel.cancelGeneration() else viewModel.clearGenerationFailure()
        onBack()
    }
    BackHandler(onBack = leave)

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Routine", onBack = leave)
        GenerateContent(
            state = generateStateOf(uiState.isLoading, uiState.generationFailure),
            profile = profile,
            lastGeneratedName = uiState.routine?.routineName,
            onGenerate = { viewModel.generateRoutine(profile, activate) },
            onEditProfile = onEditProfile,
            onOpenRoutine = onOpenRoutine,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Stateless: the three mockup states (idle, loading, failed) all render from [state]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenerateContent(
    state: GenerateState,
    profile: UserProfile,
    lastGeneratedName: String?,
    onGenerate: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenRoutine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val loading = state is GenerateState.Loading
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ScreenHeader(
            title = "Build your routine",
            subtitle = "Uses your profile and your last two workouts."
        )

        if (state is GenerateState.Failed) FailureCard(state)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Building from", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                modifier = if (loading) Modifier.dimmed() else Modifier,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoChip(profile.primaryGoal.chipLabel())
                InfoChip("${plural(profile.daysPerWeek, "day", "days")} a week")
                InfoChip(if (profile.trainingLocation == TrainingLocation.GYM) "Full gym" else "Home")
                InfoChip(profile.experienceLevel.chipLabel())
            }
            if (!loading) {
                TextAction("Edit these in your profile settings.", onClick = onEditProfile)
            }
        }

        if (loading) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CircularProgressIndicator(
                    color = AutoFitColors.Ink,
                    trackColor = AutoFitColors.Divider,
                    modifier = Modifier.padding(bottom = 10.dp).size(40.dp)
                )
                Text("Writing your routine", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Checking every exercise against the library",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitColors.TextSecondary
                )
            }
        }

        SectionDivider()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                text = if (state is GenerateState.Failed) "Try again" else "Generate my routine",
                onClick = onGenerate,
                enabled = !loading
            )
            // True by the token-pruning rule: only profile metadata + the last two completed workouts are sent.
            Text(
                "Only your last two sessions are sent, nothing else",
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // No timestamp is stored with the saved routine, so no relative time is shown.
        if (lastGeneratedName != null) {
            SectionDivider()
            Column {
                Text("Last generated", style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(lastGeneratedName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextAction("Open", onClick = onOpenRoutine, enabled = !loading)
                }
            }
        }
    }
}

@Composable
private fun FailureCard(failure: GenerateState.Failed) {
    FlagCard(ReadinessLevel.RED) {
        StatusDotLine(
            text = "Generation failed",
            dotColor = AutoFitColors.Fatigued,
            textColor = AutoFitColors.FatiguedDark,
            bold = true
        )
        Text(
            failure.message,
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitColors.TextBody,
            modifier = Modifier.padding(top = 8.dp)
        )
        failure.rejectedName?.let { name ->
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .border(BorderStroke(1.dp, AutoFitColors.FatiguedOutline), shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("Unrecognized: \"$name\"", style = MaterialTheme.typography.bodyMedium, color = AutoFitColors.FatiguedDark)
            }
        }
    }
}

private fun TrainingGoal.chipLabel(): String = when (this) {
    TrainingGoal.HYPERTROPHY -> "Hypertrophy"
    TrainingGoal.STRENGTH -> "Strength"
    TrainingGoal.GENERAL_FITNESS -> "General fitness"
}

private fun ExperienceLevel.chipLabel(): String = when (this) {
    ExperienceLevel.BEGINNER -> "Beginner"
    ExperienceLevel.INTERMEDIATE -> "Intermediate"
}

// ---- Previews ----

private val PreviewProfile = UserProfile(
    experienceLevel = ExperienceLevel.INTERMEDIATE,
    primaryGoal = TrainingGoal.HYPERTROPHY,
    daysPerWeek = 4,
    trainingLocation = TrainingLocation.GYM,
    homeEquipment = emptySet()
)

@Composable
private fun GeneratePreviewHost(state: GenerateState, lastName: String? = "Upper / Lower Split") {
    AutoFitTheme { GenerateContent(state, PreviewProfile, lastName, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun GenerateIdlePreview() = GeneratePreviewHost(GenerateState.Idle)

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun GenerateLoadingPreview() = GeneratePreviewHost(GenerateState.Loading)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun GenerateFailedHallucinationPreview() = GeneratePreviewHost(
    GenerateState.Failed(
        "One exercise wasn't found in your local exercise library, so the whole routine was discarded rather than sent through partly.",
        rejectedName = "Atlas Stone Flye"
    )
)

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun GenerateFailedOfflinePreview() = GeneratePreviewHost(
    GenerateState.Failed("You're offline or the AI can't be reached. Check your connection and try again.", null)
)
