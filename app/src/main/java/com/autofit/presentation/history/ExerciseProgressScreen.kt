package com.autofit.presentation.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.bestSet
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatBlock
import com.autofit.presentation.common.ui.charts.ChartPoint
import com.autofit.presentation.common.ui.charts.LineChart
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

data class ExerciseProgressUiState(
    val isLoading: Boolean = true,
    val exercise: MasterExercise? = null,
    /** Oldest first. */
    val sessions: List<ExerciseSession> = emptyList(),
    val prs: Set<PrKey> = emptySet()
)

class ExerciseProgressViewModel(
    private val exerciseId: Long,
    private val historyRepository: HistoryRepository,
    private val masterExerciseRepository: MasterExerciseRepository
) : ViewModel() {
    private val _state = MutableStateFlow(ExerciseProgressUiState())
    val state: StateFlow<ExerciseProgressUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val master = masterExerciseRepository.getAll().firstOrNull { it.id == exerciseId }
            historyRepository.observeExerciseHistory(exerciseId).collect { newestFirst ->
                val oldestFirst = newestFirst.sortedBy { it.finishedAt }
                _state.value = ExerciseProgressUiState(false, master, oldestFirst, exercisePrs(oldestFirst))
            }
        }
    }

    class Factory(
        private val exerciseId: Long,
        private val historyRepository: HistoryRepository,
        private val masterExerciseRepository: MasterExerciseRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ExerciseProgressViewModel(exerciseId, historyRepository, masterExerciseRepository) as T
    }
}

@Composable
fun ExerciseProgressScreen(
    viewModel: ExerciseProgressViewModel,
    onBack: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Progress", onBack = onBack)
        ExerciseProgressContent(state, ZoneId.systemDefault(), onOpenWorkout)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseProgressContent(
    state: ExerciseProgressUiState,
    zone: ZoneId,
    onOpenWorkout: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = availableMetrics(state.sessions)
    var chosen by rememberSaveable { mutableStateOf(metrics.firstOrNull()?.name) }
    // Fall back to the first available metric if the saved choice does not apply to this exercise.
    val metric = metrics.firstOrNull { it.name == chosen } ?: metrics.firstOrNull() ?: ProgressMetric.EST_1RM
    val points = progressPoints(state.sessions, metric, state.prs)

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val ex = state.exercise
        ScreenHeader(
            title = ex?.name ?: state.sessions.firstOrNull()?.exercise?.name ?: "Exercise",
            subtitle = ex?.let { "${it.primaryMuscleGroup}, ${it.equipmentType}" }
        )

        if (metrics.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                metrics.forEach { m -> ChoiceChip(m.label, selected = m == metric, onClick = { chosen = m.name }) }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            StatBlock(bestOf(points)?.let { formatMetricValue(it, metric) }, "Best")
            StatBlock(state.sessions.size.toString(), "Sessions")
            StatBlock(changeText(points), "Change", valueColor = AutoFitColors.TextSecondary)
        }

        if (points.size < 2) {
            AppCard { Text("Log this exercise twice to see a trend.", style = MaterialTheme.typography.bodyLarge) }
        } else {
            LineChart(
                points = points.map { ChartPoint(it.value, it.isPr) },
                firstLabel = shortDate(points.first().time.atZone(zone).toLocalDate()),
                lastLabel = shortDate(points.last().time.atZone(zone).toLocalDate()),
                formatY = { v -> formatMetricValue(v, metric).substringBefore(" e1RM") },
                contentDescription = chartDescription(points, metric)
            )
        }
        Text("Estimated 1RM uses the Epley formula (sets up to 15 reps).", style = MaterialTheme.typography.labelSmall)

        if (state.sessions.isNotEmpty()) {
            SectionDivider()
            Text("Sessions", style = MaterialTheme.typography.labelMedium)
            state.sessions.asReversed().forEach { session ->
                val best = bestSet(session.exercise)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenWorkout(session.workoutId) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(shortDate(session.finishedAt.atZone(zone).toLocalDate()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (state.prs.any { it.workoutId == session.workoutId }) PrPill(Modifier.padding(end = 10.dp))
                    if (best != null) {
                        Text(formatSetText(session.exercise, best), style = MaterialTheme.typography.bodyLarge, color = AutoFitColors.TextBody)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ExerciseProgressPreview() {
    fun session(id: Long, day: Long, kg: Float) = ExerciseSession(
        id, Instant.parse("2026-10-06T10:00:00Z").plusSeconds(day * 86_400),
        CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, kg, 8, 2f)))
    )
    val sessions = listOf(session(1, 0, 90f), session(2, 7, 95f), session(3, 14, 92.5f), session(4, 28, 100f))
    AutoFitTheme {
        ExerciseProgressContent(
            ExerciseProgressUiState(false, MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet()), sessions, exercisePrs(sessions)),
            ZoneId.of("UTC"), {}
        )
    }
}
