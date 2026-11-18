package com.autofit.presentation.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.history.Change
import com.autofit.domain.history.ChangeTone
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CustomRangeCheck
import com.autofit.domain.history.DateBounds
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.NOT_ENOUGH_SESSIONS_CAPTION
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.ProgressRange
import com.autofit.domain.history.accuracySummaryForSessions
import com.autofit.domain.history.bestSet
import com.autofit.domain.history.changeTone
import com.autofit.domain.history.checkCustomRange
import com.autofit.domain.history.spanCaption
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.format.formatSignedPercent
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.common.ui.charts.ChartPoint
import com.autofit.presentation.common.ui.charts.LineChart
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * [range] / [custom] live here (not saved): every time the screen opens it starts on 3M. There is no metric choice
 * (Est. 1RM for strength, reps for unloaded bodyweight, minutes for cardio).
 * [view] is recomputed from the loaded [sessions] on every choice, so stats and chart always change together.
 */
data class ExerciseProgressUiState(
    val isLoading: Boolean = true,
    val exercise: MasterExercise? = null,
    /** Oldest first. The full history: the "All sessions" list never follows the range. */
    val sessions: List<ExerciseSession> = emptyList(),
    val prs: Set<PrKey> = emptySet(),
    val range: ProgressRange = ProgressRange.DEFAULT,
    val custom: DateBounds? = null,
    val view: ProgressView? = null
)

/** Builds a complete state (used by the ViewModel and by previews / tests with hand-made sessions). */
fun progressUiState(
    exercise: MasterExercise?,
    sessionsOldestFirst: List<ExerciseSession>,
    prs: Set<PrKey>,
    range: ProgressRange,
    custom: DateBounds?,
    today: LocalDate,
    zone: ZoneId
) = ExerciseProgressUiState(
    isLoading = false, exercise = exercise, sessions = sessionsOldestFirst, prs = prs,
    range = range, custom = custom,
    view = buildProgressView(sessionsOldestFirst, prs, range, custom, today, zone)
)

class ExerciseProgressViewModel(
    private val exerciseId: Long,
    private val historyRepository: HistoryRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val today: () -> LocalDate = { LocalDate.now(zone) }
) : ViewModel() {
    private val _state = MutableStateFlow(ExerciseProgressUiState())
    val state: StateFlow<ExerciseProgressUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val master = masterExerciseRepository.getAll().firstOrNull { it.id == exerciseId }
            historyRepository.observeExerciseHistory(exerciseId).collect { newestFirst ->
                val oldestFirst = newestFirst.sortedBy { it.finishedAt }
                _state.update { st ->
                    progressUiState(master, oldestFirst, exercisePrs(oldestFirst), st.range, st.custom, today(), zone)
                }
            }
        }
    }

    /** A preset range or "All". CUSTOM with no dates chosen yet is ignored (the screen opens the picker first). */
    fun onRange(range: ProgressRange) = reselect {
        if (range == ProgressRange.CUSTOM && it.custom == null) it else it.copy(range = range)
    }

    /** From the date-range picker. Future dates and from > to are rejected (the state stays as it was). */
    fun onCustomRange(from: LocalDate, to: LocalDate): CustomRangeCheck {
        val check = checkCustomRange(from, to, today())
        if (check is CustomRangeCheck.Ok) reselect { it.copy(range = ProgressRange.CUSTOM, custom = check.bounds) }
        return check
    }

    // No new query: only the already loaded sessions are re-filtered.
    private fun reselect(change: (ExerciseProgressUiState) -> ExerciseProgressUiState) = _state.update { st ->
        val next = change(st)
        if (st.isLoading) next else progressUiState(next.exercise, next.sessions, next.prs, next.range, next.custom, today(), zone)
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
        ExerciseProgressContent(
            state, ZoneId.systemDefault(), onOpenWorkout,
            onRange = viewModel::onRange, onCustomRange = { from, to -> viewModel.onCustomRange(from, to) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseProgressContent(
    state: ExerciseProgressUiState,
    zone: ZoneId,
    onOpenWorkout: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onRange: (ProgressRange) -> Unit = {},
    onCustomRange: (LocalDate, LocalDate) -> Unit = { _, _ -> }
) {
    var showPicker by remember { mutableStateOf(false) }
    val view = state.view

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val ex = state.exercise
        ScreenHeader(
            title = ex?.name ?: state.sessions.firstOrNull()?.exercise?.name ?: "Exercise",
            subtitle = ex?.let { "${it.primaryMuscleGroup}, ${it.equipmentType}" }
        )
        if (view == null) return@Column

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProgressRange.entries.forEach { r ->
                ChoiceChip(
                    r.label, selected = r == view.range,
                    onClick = { if (r == ProgressRange.CUSTOM) showPicker = true else onRange(r) }
                )
            }
        }

        val change = view.change
        val colors = AutoFitTheme.colors
        // Stats, caption and chart are one block with tight spacing (no 20 dp gap between caption and chart).
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Weighted widths (Best is the widest value); every value stays on one line and shrinks if it must.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                ProgressStat(
                    view.best?.let { formatBestValue(it, view.metric) }, bestLabel(view.metric), Modifier.weight(STAT_WEIGHT_BEST),
                    trailing = if (view.bestIsPr) ({ PrPill(Modifier.padding(start = 4.dp, bottom = 2.dp)) }) else null
                )
                ProgressStat(view.sessionsInRange.toString(), "Sessions", Modifier.weight(STAT_WEIGHT_SESSIONS))
                ProgressStat(
                    when (change) {
                        is Change.Value -> formatSignedPercent(change.percent)
                        Change.NotEnoughSessions -> "-"
                    },
                    "Change", Modifier.weight(STAT_WEIGHT_CHANGE),
                    valueColor = when (if (change is Change.Value) changeTone(change.percent) else ChangeTone.NEUTRAL) {
                        ChangeTone.POSITIVE -> colors.Recovered
                        ChangeTone.NEGATIVE -> colors.Fatigued
                        ChangeTone.NEUTRAL -> colors.TextSecondary
                    }
                )
            }
            Text(
                when (change) {
                    is Change.Value -> spanCaption(change.from, change.to)
                    Change.NotEnoughSessions -> NOT_ENOUGH_SESSIONS_CAPTION
                },
                style = MaterialTheme.typography.labelSmall
            )

            if (view.dots.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (state.sessions.isEmpty()) "Log this exercise to see a trend." else "No data in this range.",
                        style = MaterialTheme.typography.bodyLarge, color = colors.TextSecondary
                    )
                }
            } else {
                LineChart(
                    points = view.dots.map { ChartPoint(it.date, it.value, it.detail, it.isPr) },
                    bounds = view.bounds,
                    formatY = { v -> formatAxisValue(v, view.metric) },
                    contentDescription = progressDescription(view),
                    selectionKey = Pair(view.range, view.bounds)
                )
            }
        }
        if (!isCardioHistory(state.sessions)) {
            Text("Estimated 1RM uses the Epley formula (sets up to 15 reps).", style = MaterialTheme.typography.labelSmall)
        }

        val accuracy = remember(state.sessions) { accuracySummaryForSessions(state.sessions, System.currentTimeMillis()) }
        if (accuracy.scored > 0) {
            Text(
                "Prescription accuracy (30 days): ${accuracy.hitPercent}% on target, ${accuracy.easyPercent}% too easy, " +
                    "${accuracy.missPercent}% too hard (${accuracy.scored} sets)",
                style = MaterialTheme.typography.labelSmall
            )
        }

        if (state.sessions.isNotEmpty()) {
            SectionDivider()
            Text("All sessions", style = MaterialTheme.typography.labelMedium)
            state.sessions.asReversed().forEach { session ->
                val best = bestSet(session.exercise)
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenWorkout(session.workoutId) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(shortDate(session.finishedAt.atZone(zone).toLocalDate()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (state.prs.any { it.workoutId == session.workoutId }) PrPill(Modifier.padding(end = 10.dp))
                    if (best != null) {
                        Text(formatSetText(session.exercise, best), style = MaterialTheme.typography.bodyLarge, color = AutoFitTheme.colors.TextBody)
                    } else if (session.exercise.isCardio) {
                        session.exercise.sets.firstOrNull()?.let {
                            Text(formatSetText(session.exercise, it), style = MaterialTheme.typography.bodyLarge, color = AutoFitTheme.colors.TextBody)
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        CustomRangeDialog(
            today = LocalDate.now(zone),
            current = state.custom,
            onConfirm = { from, to ->
                showPicker = false
                onCustomRange(from, to)
            },
            onDismiss = { showPicker = false }
        )
    }
}

/** Best is the widest value ("190.67 kg"), Sessions the narrowest; together they fit a 360 dp screen. */
private const val STAT_WEIGHT_BEST = 1.6f
private const val STAT_WEIGHT_SESSIONS = 0.85f
private const val STAT_WEIGHT_CHANGE = 1.15f
/** If a value is still too wide at its weight it shrinks by this factor per step, never below the minimum. */
private const val STAT_SHRINK_STEP = 0.92f
private const val STAT_MIN_SCALE = 0.55f

/**
 * One stat: the value never wraps (one line, no soft wrap) and shrinks a little when it does not fit its width, so
 * big font scales stay readable instead of breaking "-4.8%" over two lines.
 */
@Composable
private fun ProgressStat(
    value: String?,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = AutoFitTheme.colors.Ink,
    trailing: (@Composable () -> Unit)? = null
) {
    val base = MaterialTheme.typography.headlineMedium
    var scale by remember(value) { mutableFloatStateOf(1f) }
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value ?: "--",
                style = base.copy(fontSize = base.fontSize * scale, lineHeight = base.lineHeight * scale),
                color = if (value == null) AutoFitTheme.colors.TextDisabled else valueColor,
                maxLines = 1, softWrap = false,
                modifier = Modifier.weight(1f, fill = false),
                onTextLayout = { if (it.didOverflowWidth && scale > STAT_MIN_SCALE) scale *= STAT_SHRINK_STEP }
            )
            trailing?.invoke()
        }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
    }
}

/** Material3 date-range picker: the future cannot be picked, and the range always has from <= to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRangeDialog(today: LocalDate, current: DateBounds?, onConfirm: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    fun LocalDate.utcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val todayMillis = today.utcMillis()
    val selectable = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    }
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = current?.start?.utcMillis(),
        initialSelectedEndDateMillis = current?.end?.utcMillis(),
        selectableDates = selectable
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextAction(
                "OK", enabled = pickerState.selectedStartDateMillis != null,
                onClick = {
                    val start = pickerState.selectedStartDateMillis ?: return@TextAction
                    val end = pickerState.selectedEndDateMillis ?: start // one tapped day is a one-day range
                    onConfirm(
                        Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC).toLocalDate(),
                        Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate()
                    )
                }
            )
        },
        dismissButton = { TextAction("Cancel", onClick = onDismiss) }
    ) {
        DateRangePicker(pickerState, modifier = Modifier.height(500.dp))
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ExerciseProgressPreview() {
    fun session(id: Long, day: Long, kg: Float) = ExerciseSession(
        id, Instant.parse("2026-09-06T10:00:00Z").plusSeconds(day * 86_400),
        CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, kg, 8, 2f)))
    )
    val sessions = listOf(session(1, 0, 90f), session(2, 7, 95f), session(3, 14, 92.5f), session(4, 58, 100f))
    AutoFitTheme {
        ExerciseProgressContent(
            progressUiState(
                MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet()), sessions, exercisePrs(sessions),
                ProgressRange.DEFAULT, null, LocalDate.of(2026, 11, 10), ZoneId.of("UTC")
            ),
            ZoneId.of("UTC"), {}
        )
    }
}
