package com.autofit.presentation.workout

import android.content.res.Configuration
import com.autofit.presentation.common.EffortWording
import com.autofit.presentation.common.LocalSimplifiedMode
import com.autofit.presentation.common.format.plural
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import com.autofit.presentation.summary.CompletionClock
import com.autofit.presentation.summary.CompletionRing
import com.autofit.presentation.summary.PrChip
import com.autofit.presentation.summary.completionReveal
import com.autofit.presentation.summary.completionStartsAnimated
import com.autofit.presentation.summary.countUpProgress
import com.autofit.presentation.summary.countUpValue
import com.autofit.presentation.summary.rememberCompletionClock
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.cardioText
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.common.format.formatKg
import com.autofit.presentation.common.format.formatSignedDelta
import com.autofit.presentation.common.format.formatVolume
import com.autofit.presentation.common.ui.FlagPill
import com.autofit.presentation.common.ui.HeroNumber
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatBlock
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.theme.AutoFitTheme
import java.util.Locale

@Composable
fun WorkoutSummaryScreen(
    viewModel: WorkoutSummaryViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (val s = state) {
        WorkoutSummaryUiState.Loading ->
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }

        WorkoutSummaryUiState.NotFound ->
            Column(
                modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Workout not found", style = MaterialTheme.typography.titleLarge)
                PrimaryButton("Done", onClick = onDone, modifier = Modifier.padding(top = 16.dp))
            }

        is WorkoutSummaryUiState.Loaded -> {
            val context = LocalContext.current
            // Decided once: reduced motion (animator scale 0) or an already-played workout goes straight to the end.
            val animate = remember {
                val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
                completionStartsAnimated(scale, viewModel.completionPlayed)
            }
            val clock = rememberCompletionClock(animate, onStarted = viewModel::markCompletionPlayed)
            Box(modifier.fillMaxSize()) {
                SummaryContent(
                    s.summary, onDone, prCount = s.prCount, clock = clock,
                    flexCard = s.flexCard, onUpdateRoutine = viewModel::onUpdateRoutine, onKeepOriginal = viewModel::onKeepOriginal
                )
                val snackbar = remember { SnackbarHostState() }
                LaunchedEffect(s.routineUpdated) {
                    if (s.routineUpdated) {
                        snackbar.showSnackbar("Routine updated")
                        viewModel.onRoutineUpdatedShown()
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
                if (!clock.finished) {
                    CompletionRing(clock)
                    // Tap anywhere to jump to the final state.
                    Box(
                        Modifier.fillMaxSize().clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = clock::skip
                        )
                    )
                }
            }
        }
    }
}

/** Stateless: takes the domain summary plus the Done callback. */
@Composable
fun SummaryContent(
    summary: WorkoutSessionSummary,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    prCount: Int = 0,
    /** Null = final state (previews, tests). */
    clock: CompletionClock? = null,
    /** "You changed today's workout"; null = no card. */
    flexCard: FlexCardUiState? = null,
    onUpdateRoutine: () -> Unit = {},
    onKeepOriginal: () -> Unit = {}
) {
    val minutes = ((summary.durationSeconds + 30) / 60).coerceAtLeast(1)
    val simplified = LocalSimplifiedMode.current

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                ScreenHeader(
                    title = "Workout complete",
                    subtitle = "${summary.routineDayName}, ${plural(minutes.toInt(), "minute", "minutes")}",
                    modifier = Modifier.padding(top = 16.dp).completionReveal(clock, 0)
                )
            }
            // Bodyweight-only sessions have no volume; showing "0 kg" would be noise (as before).
            if (summary.totalVolumeKg > 0f) {
                item {
                    Column(Modifier.completionReveal(clock, 1)) {
                        Text("Total volume moved", style = MaterialTheme.typography.labelMedium)
                        CountUpVolume(summary.totalVolumeKg, clock)
                    }
                }
            }
            item {
                Column(Modifier.completionReveal(clock, 2), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        StatBlock(summary.totalSets.toString(), "Sets completed")
                        if (!simplified) {
                            StatBlock(
                                summary.effort?.let { String.format(Locale.US, "%.1f", it.avgAchievedRir) },
                                "Average RIR"
                            )
                        }
                        StatBlock(summary.exercises.size.toString(), "Exercises")
                    }
                    PrChip(prCount, clock)
                    if (simplified) {
                        // "You rated 4 of 6 exercises (mostly Good)"; hidden when nothing was rated.
                        EffortWording.summaryCaption(summary.ratedExercises, summary.strengthExercises, summary.mostlyEffort)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
                        }
                    } else {
                        EffortCaption(summary.effort)
                    }
                }
            }
            if (flexCard != null) {
                item { FlexCard(flexCard, onUpdate = onUpdateRoutine, onKeep = onKeepOriginal, modifier = Modifier.completionReveal(clock, 3)) }
            }
            item {
                Column(Modifier.completionReveal(clock, 3), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionDivider()
                    Text("What you did", style = MaterialTheme.typography.labelMedium)
                }
            }
            items(summary.exercises) { ExerciseRow(it, Modifier.completionReveal(clock, 3)) }
            item {
                StatusDotLine("Saved to your training history", AutoFitTheme.colors.Recovered, Modifier.padding(bottom = 8.dp).completionReveal(clock, 3))
            }
        }

        PrimaryButton("Done", onClick = onDone, modifier = Modifier.padding(20.dp).completionReveal(clock, 3))
    }
}

/** The hero number counts up from 0 to the total (ease-out, 700 ms), formatted on every frame. */
@Composable
private fun CountUpVolume(totalKg: Float, clock: CompletionClock?) {
    // Final state (no clock, finished, skipped, reduced motion, replay) always shows the exact total, never an interpolation.
    val shown = if (clock == null || clock.finished) totalKg else countUpValue(countUpProgress(clock.timeMs), totalKg)
    HeroNumber(formatVolume(shown), "kg")
}

@Composable
private fun EffortCaption(effort: SessionEffort?) {
    if (effort == null) {
        Text("No target RIR was recorded for this session.", style = MaterialTheme.typography.labelSmall)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Target RIR ${String.format(Locale.US, "%.1f", effort.avgTargetRir)}, " +
                "you averaged ${String.format(Locale.US, "%.1f", effort.avgAchievedRir)}",
            style = MaterialTheme.typography.bodyMedium,
            color = AutoFitTheme.colors.TextBody
        )
        FlagPill(effort.level, label = effortLabel(effort.level))
        Text(
            "This session's effort (RIR ${formatSignedDelta(effort.delta.toDouble())} vs target) feeds your next readiness check.",
            style = MaterialTheme.typography.labelSmall
        )
    }
}

private fun effortLabel(level: ReadinessLevel): String = when (level) {
    ReadinessLevel.GREEN -> "On target or easier"
    ReadinessLevel.YELLOW -> "Slightly harder than planned"
    ReadinessLevel.RED -> "Much harder than planned"
}

@Composable
private fun ExerciseRow(exercise: ExerciseSessionSummary, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall)
            // Cardio has no sets: its row is "<name>" and "20 min, easy" on the right.
            if (exercise.cardio == null) Text(plural(exercise.setCount, "set", "sets"), style = MaterialTheme.typography.labelMedium)
        }
        Text(
            exercise.cardio?.let { cardioText(it.minutes, it.effort) } ?: bestSetText(exercise.bestSet),
            style = MaterialTheme.typography.bodyLarge, color = AutoFitTheme.colors.TextBody
        )
    }
}

/** "84.0 kg × 8"; a bodyweight set (no added kg) reads "× 20 reps". */
internal fun bestSetText(best: BestSet): String =
    if (best.weightKg == 0f) "× ${plural(best.reps, "rep", "reps")}" else "${formatKg(best.weightKg)} kg × ${best.reps}"

// ---- Preview ----

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 800)
@Preview(showBackground = true, heightDp = 800)
@Composable
private fun SummaryPreview() {
    AutoFitTheme {
        SummaryContent(
            summary = WorkoutSessionSummary(
                workoutId = 1, routineDayName = "Push A", completedAtMillis = 0L, durationSeconds = 3_120,
                totalSets = 14, totalVolumeKg = 2_340f,
                exercises = listOf(
                    ExerciseSessionSummary("Barbell Bench Press", 4, BestSet(84f, 8), 2_000f),
                    ExerciseSessionSummary("Overhead Press", 3, BestSet(47.5f, 8), 800f),
                    ExerciseSessionSummary("Push-Up", 3, BestSet(0f, 20), 0f)
                ),
                effort = SessionEffort(2f, 2.1f, 0.1f, ReadinessLevel.GREEN)
            ),
            onDone = {}
        )
    }
}
