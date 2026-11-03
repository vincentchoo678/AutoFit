package com.autofit.presentation.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.domain.workout.formatClock
import com.autofit.presentation.common.flagColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun WorkoutSummaryScreen(
    viewModel: WorkoutSummaryViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (val s = state) {
        WorkoutSummaryUiState.Loading ->
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

        WorkoutSummaryUiState.NotFound ->
            Column(
                modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Workout not found", style = MaterialTheme.typography.titleLarge)
                Button(onClick = onDone, modifier = Modifier.padding(top = 16.dp)) { Text("Done") }
            }

        is WorkoutSummaryUiState.Loaded -> SummaryContent(s.summary, onDone, modifier)
    }
}

@Composable
private fun SummaryContent(summary: WorkoutSessionSummary, onDone: () -> Unit, modifier: Modifier) {
    val date = Instant.ofEpochMilli(summary.completedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.padding(top = 16.dp)) {
                    Text("Workout complete", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${summary.routineDayName} · $date", style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Duration", formatClock(summary.durationSeconds), Modifier.weight(1f))
                    StatTile("Sets", summary.totalSets.toString(), Modifier.weight(1f))
                    if (summary.totalVolumeKg > 0f) {
                        StatTile("Volume", "${formatNumber(Math.round(summary.totalVolumeKg).toFloat())} kg", Modifier.weight(1f))
                    }
                }
            }
            item { EffortCard(summary.effort) }
            items(summary.exercises) { ExerciseRow(it) }
        }

        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Done") }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun EffortCard(effort: SessionEffort?) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Session effort", style = MaterialTheme.typography.titleMedium)
            if (effort == null) {
                Text("No target RIR was recorded for this session.", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Text(
                "RIR achieved ${"%.1f".format(effort.avgAchievedRir)} vs target ${"%.1f".format(effort.avgTargetRir)} " +
                    "(${"%+.1f".format(effort.delta)})",
                style = MaterialTheme.typography.bodyMedium
            )
            val color = effort.level.flagColor()
            Surface(color = color.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
                Text(
                    effortLabel(effort.level),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                "This feeds tomorrow's readiness check.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun effortLabel(level: ReadinessLevel): String = when (level) {
    ReadinessLevel.GREEN -> "On target or easier"
    ReadinessLevel.YELLOW -> "Slightly harder than planned"
    ReadinessLevel.RED -> "Much harder than planned"
}

@Composable
private fun ExerciseRow(exercise: ExerciseSessionSummary) {
    val best = exercise.bestSet
    val bestText = if (best.weightKg == 0f) "Bodyweight x ${best.reps}" else "Best ${formatNumber(best.weightKg)} kg x ${best.reps}"
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
        Column(Modifier.padding(12.dp).fillMaxWidth()) {
            Text(exercise.exerciseName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${exercise.setCount} sets · $bestText", style = MaterialTheme.typography.bodyMedium)
            if (exercise.volumeKg > 0f) {
                Text(
                    "Volume ${formatNumber(Math.round(exercise.volumeKg).toFloat())} kg",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
