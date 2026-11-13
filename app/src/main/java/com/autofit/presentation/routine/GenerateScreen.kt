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
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import com.autofit.domain.common.AutoFitConstants
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.animation.core.animateFloat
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

    // The bar is driven by elapsed time (an estimate, see estimatedProgress). generationSucceeded stays true until we
    // call onGenerationHandled, so it also covers the short "finishing" animation below.
    val progress = remember { Animatable(0f) }
    var startedAtMs by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) {
            if (!uiState.generationSucceeded) startedAtMs = 0L // a retry starts again from 0
            return@LaunchedEffect
        }
        if (startedAtMs == 0L) startedAtMs = SystemClock.elapsedRealtime()
        while (true) {
            withFrameMillis { }
            progress.snapTo(estimatedProgress(SystemClock.elapsedRealtime() - startedAtMs))
        }
    }

    // One-shot: success first fills the bar (within GENERATION_FINISH_MS), then pops back to Routine home,
    // which observes the saved routine itself.
    LaunchedEffect(uiState.generationSucceeded) {
        if (uiState.generationSucceeded) {
            progress.animateTo(1f, tween(AutoFitConstants.GENERATION_FINISH_MS, easing = LinearEasing))
            viewModel.onGenerationHandled()
            onGenerated()
        }
    }

    val leave = {
        // Back while loading cancels the request job; otherwise just drop any old failure.
        if (uiState.isLoading) viewModel.cancelGeneration() else viewModel.clearGenerationFailure()
        // Leaving during the finishing animation: the routine is saved already, just drop the pending hand-off.
        if (uiState.generationSucceeded) viewModel.onGenerationHandled()
        onBack()
    }
    BackHandler(onBack = leave)

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Routine", onBack = leave)
        GenerateContent(
            state = generateStateOf(uiState.isLoading || uiState.generationSucceeded, uiState.generationFailure),
            progress = progress.value,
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
    modifier: Modifier = Modifier,
    /** 0..1, only used while loading (an estimate, see [estimatedProgress]). */
    progress: Float = 0f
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
                GenerationBars(Modifier.padding(bottom = 10.dp))
                Text("Writing your routine", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(4.dp),
                    color = AutoFitTheme.colors.Ink,
                    trackColor = AutoFitTheme.colors.Divider,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                Text(
                    generationStage(progress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitTheme.colors.TextSecondary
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

/**
 * Three bars rising and falling like a small bar chart; the tallest one is drawn in Done green, the others in Ink.
 * With reduced motion (system animator scale 0) nothing loops: the bars are static.
 */
@Composable
private fun GenerationBars(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reducedMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val phase = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "generation-bars")
        transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
            label = "phase"
        ).value
    }
    val ink = AutoFitTheme.colors.Ink
    val done = AutoFitTheme.colors.Done
    Canvas(modifier.size(width = 56.dp, height = 40.dp)) {
        val barW = 12.dp.toPx()
        val gap = 10.dp.toPx()
        val heights = List(3) { i ->
            if (reducedMotion) STATIC_BAR_HEIGHTS[i]
            else 0.3f + 0.7f * (0.5f + 0.5f * sin(2f * PI.toFloat() * (phase + i / 3f)))
        }
        val tallest = heights.indices.maxBy { heights[it] }
        heights.forEachIndexed { i, h ->
            val barH = size.height * h
            drawRoundRect(
                color = if (i == tallest) done else ink,
                topLeft = Offset(i * (barW + gap), size.height - barH),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }
    }
}

private val STATIC_BAR_HEIGHTS = listOf(0.45f, 0.85f, 0.6f)

@Composable
private fun FailureCard(failure: GenerateState.Failed) {
    FlagCard(ReadinessLevel.RED) {
        StatusDotLine(
            text = "Generation failed",
            dotColor = AutoFitTheme.colors.Fatigued,
            textColor = AutoFitTheme.colors.FatiguedDark,
            bold = true
        )
        Text(
            failure.message,
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitTheme.colors.TextBody,
            modifier = Modifier.padding(top = 8.dp)
        )
        failure.rejectedName?.let { name ->
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .border(BorderStroke(1.dp, AutoFitTheme.colors.FatiguedOutline), shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text("Unrecognized: \"$name\"", style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.FatiguedDark)
            }
        }
    }
}

private fun TrainingGoal.chipLabel(): String = when (this) {
    TrainingGoal.HYPERTROPHY -> "Hypertrophy"
    TrainingGoal.STRENGTH -> "Strength"
    TrainingGoal.GENERAL_FITNESS -> "General fitness"
}

private fun ExperienceLevel.chipLabel(): String = label

// ---- Previews ----

private val PreviewProfile = UserProfile(
    experienceLevel = ExperienceLevel.CONSISTENT,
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
