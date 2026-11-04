package com.autofit.presentation.workout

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.ReadinessLevel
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
import com.autofit.presentation.theme.AutoFitColors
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
                CircularProgressIndicator(color = AutoFitColors.Ink, trackColor = AutoFitColors.Divider)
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

        is WorkoutSummaryUiState.Loaded -> SummaryContent(s.summary, onDone, modifier)
    }
}

/** Stateless: takes the domain summary plus the Done callback. */
@Composable
fun SummaryContent(summary: WorkoutSessionSummary, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val minutes = ((summary.durationSeconds + 30) / 60).coerceAtLeast(1)

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                ScreenHeader(
                    title = "Workout complete",
                    subtitle = "${summary.routineDayName}, ${plural(minutes.toInt(), "minute", "minutes")}",
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
            // Bodyweight-only sessions have no volume; showing "0 kg" would be noise (as before).
            if (summary.totalVolumeKg > 0f) {
                item {
                    Column {
                        Text("Total volume moved", style = MaterialTheme.typography.labelMedium)
                        HeroNumber(formatVolume(summary.totalVolumeKg), "kg")
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        StatBlock(summary.totalSets.toString(), "Sets completed")
                        StatBlock(
                            summary.effort?.let { String.format(Locale.US, "%.1f", it.avgAchievedRir) },
                            "Average RIR"
                        )
                        StatBlock(summary.exercises.size.toString(), "Exercises")
                    }
                    EffortCaption(summary.effort)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionDivider()
                    Text("What you did", style = MaterialTheme.typography.labelMedium)
                }
            }
            items(summary.exercises) { ExerciseRow(it) }
            item {
                StatusDotLine("Saved to your training history", AutoFitColors.Recovered, Modifier.padding(bottom = 8.dp))
            }
        }

        PrimaryButton("Done", onClick = onDone, modifier = Modifier.padding(20.dp))
    }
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
            color = AutoFitColors.TextBody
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
private fun ExerciseRow(exercise: ExerciseSessionSummary) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall)
            Text(plural(exercise.setCount, "set", "sets"), style = MaterialTheme.typography.labelMedium)
        }
        Text(bestSetText(exercise.bestSet), style = MaterialTheme.typography.bodyLarge, color = AutoFitColors.TextBody)
    }
}

/** "84.0 kg × 8"; a bodyweight set (no added kg) reads "× 20 reps". */
internal fun bestSetText(best: BestSet): String =
    if (best.weightKg == 0f) "× ${plural(best.reps, "rep", "reps")}" else "${formatKg(best.weightKg)} kg × ${best.reps}"

// ---- Preview ----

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
