package com.autofit.presentation.history

import android.content.res.Configuration
import com.autofit.presentation.common.format.plural
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.bestSet
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.common.format.formatVolume
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.CardShape
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/** One row of the grouped list. */
private sealed interface HistoryItem {
    data class Month(val month: YearMonth) : HistoryItem
    data class Workout(val workout: CompletedWorkout) : HistoryItem
}

private fun CompletedWorkout.localDate(zone: ZoneId): LocalDate = startedAt.atZone(zone).toLocalDate()

private fun groupByMonth(workouts: List<CompletedWorkout>, zone: ZoneId): List<HistoryItem> {
    val items = mutableListOf<HistoryItem>()
    var current: YearMonth? = null
    for (w in workouts) { // already newest first
        val month = YearMonth.from(w.localDate(zone))
        if (month != current) {
            items += HistoryItem.Month(month)
            current = month
        }
        items += HistoryItem.Workout(w)
    }
    return items
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenWorkout: (Long) -> Unit,
    onGoToRoutine: () -> Unit,
    modifier: Modifier = Modifier,
    onEditWorkout: (Long) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryContent(
        state = state,
        today = LocalDate.now(),
        zone = ZoneId.systemDefault(),
        onOpenWorkout = onOpenWorkout,
        onGoToRoutine = onGoToRoutine,
        onDelete = viewModel::delete,
        modifier = modifier,
        onEdit = onEditWorkout
    )
}

/** Stateless: list, calendar sheet and delete dialog are all driven from [state]. */
@Composable
fun HistoryContent(
    state: HistoryUiState,
    today: LocalDate,
    zone: ZoneId,
    onOpenWorkout: (Long) -> Unit,
    onGoToRoutine: () -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (Long) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val items = remember(state.workouts) { groupByMonth(state.workouts, zone) }

    if (showCalendar) {
        CalendarSheet(
            workoutDays = state.workouts.map { it.localDate(zone) }.toSet(),
            today = today,
            onDismiss = { showCalendar = false },
            onDayClick = { day ->
                showCalendar = false
                val matches = state.workouts.filter { it.localDate(zone) == day }
                val target = matches.firstOrNull() ?: return@CalendarSheet
                if (state.workouts.size == 1) {
                    // Only one workout in the whole history: scrolling is pointless, open it.
                    onOpenWorkout(target.id)
                } else {
                    val index = items.indexOfFirst { it is HistoryItem.Workout && it.workout.id == target.id }
                    if (index >= 0) scope.launch { listState.animateScrollToItem(index) }
                }
            }
        )
    }

    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("Delete this workout?") },
            text = { Text("Its sets are removed from your history and from future progression.") },
            confirmButton = {
                TextAction("Delete", color = AutoFitTheme.colors.Fatigued, onClick = {
                    deleteId = null
                    onDelete(id)
                })
            },
            dismissButton = { TextAction("Cancel", onClick = { deleteId = null }) }
        )
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.Top) {
            ScreenHeader(title = "History", modifier = Modifier.weight(1f))
            TextAction("Calendar", onClick = { showCalendar = true })
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
            }

            state.workouts.isEmpty() -> Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AppCard { Text("No workouts yet. Finished workouts appear here.", style = MaterialTheme.typography.bodyLarge) }
                PrimaryButton("Go to your routine", onClick = onGoToRoutine)
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.accuracy?.let { acc ->
                    item(key = "accuracy", contentType = "accuracy") {
                        AppCard { Text(acc.cardText(), style = MaterialTheme.typography.bodyLarge) }
                    }
                }
                // Stable keys + content types let Lazy reuse and skip rows instead of recomposing them on every scroll.
                items(
                    items,
                    key = { item ->
                        when (item) {
                            is HistoryItem.Month -> "m-${item.month}" // YearMonth.toString() is yyyy-MM
                            is HistoryItem.Workout -> "w-${item.workout.id}"
                        }
                    },
                    contentType = { item -> if (item is HistoryItem.Month) "month" else "workout" }
                ) { item ->
                    when (item) {
                        is HistoryItem.Month -> Text(
                            monthHeader(item.month),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                            modifier = Modifier.padding(top = 8.dp)
                        )

                        is HistoryItem.Workout -> WorkoutCard(
                            workout = item.workout,
                            prs = state.prs,
                            zone = zone,
                            onClick = { onOpenWorkout(item.workout.id) },
                            onDelete = { deleteId = item.workout.id },
                            onEdit = { onEdit(item.workout.id) }
                        )
                    }
                }
            }
        }
    }
}

private const val MAX_EXERCISE_ROWS = 5

@Composable
private fun WorkoutCard(
    workout: CompletedWorkout,
    prs: Set<PrKey>,
    zone: ZoneId,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    val start = LocalDateTime.ofInstant(workout.startedAt, zone)
    val prCount = prs.count { it.workoutId == workout.id }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(BorderStroke(1.dp, AutoFitTheme.colors.Divider), CardShape)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(workout.dayName, style = MaterialTheme.typography.titleMedium)
            workout.readiness?.let {
                Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(it.flagColor()))
            }
            Box(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Workout options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edit workout") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(cardDateLine(start) + if (workout.isImported) " \u00B7 Imported" else "", style = MaterialTheme.typography.labelMedium)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val stat = TextStyle(fontSize = 13.sp)
                Text(formatDurationMinutes(workout.durationMinutes), style = stat)
                if (workout.volumeKg > 0) Text("${formatVolume(workout.volumeKg)} kg", style = stat)
                if (prCount > 0) InfoChip(plural(prCount, "PR", "PRs"), Modifier.height(24.dp))
            }

            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                workout.exercises.take(MAX_EXERCISE_ROWS).forEach { ex ->
                    ExerciseRow(workout, ex, prs)
                }
                val more = workout.exercises.size - MAX_EXERCISE_ROWS
                if (more > 0) Text("+$more more", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ExerciseRow(workout: CompletedWorkout, ex: CompletedExercise, prs: Set<PrKey>) {
    val best = bestSet(ex)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (ex.isCardio) ex.name else "${ex.sets.size} × ${ex.name}",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        if (best != null) {
            if (PrKey(workout.id, ex.exerciseId, best.setNumber) in prs) PrPill(Modifier.padding(end = 6.dp))
            Text(formatSetText(ex, best), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
        } else if (ex.isCardio) {
            ex.sets.firstOrNull()?.let {
                Text(formatSetText(ex, it), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
            }
        }
    }
}

/** Small Ink "PR" pill. */
@Composable
fun PrPill(modifier: Modifier = Modifier) {
    Box(
        modifier.height(18.dp).clip(RoundedCornerShape(9.dp)).background(AutoFitTheme.colors.Ink).padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("PR", style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = AutoFitTheme.colors.OnInk))
    }
}

// ---- Previews ----

private fun previewWorkout(id: Long, day: String, daysAgo: Long, bench: Float): CompletedWorkout {
    val start = Instant.parse("2026-11-03T10:05:00Z").minusSeconds(daysAgo * 86_400)
    return CompletedWorkout(
        id, day, start, start.plusSeconds(3000), 50,
        listOf(
            CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, bench, 10, 2f), LoggedSet(2, bench, 8, 2f))),
            CompletedExercise(2, "Push-Up", true, listOf(LoggedSet(1, 0f, 20, 1f)))
        )
    )
}

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 700)
@Preview(showBackground = true, heightDp = 700)
@Composable
private fun HistoryPreview() {
    val newest = previewWorkout(2, "Push A", 0, 105f)
    val older = previewWorkout(1, "Push A", 5, 100f)
    AutoFitTheme {
        HistoryContent(
            HistoryUiState(false, listOf(newest, older), detectPersonalRecords(listOf(older, newest))),
            LocalDate.of(2026, 11, 4), ZoneId.of("UTC"), {}, {}, {}
        )
    }
}

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun HistoryEmptyPreview() {
    AutoFitTheme { HistoryContent(HistoryUiState(false), LocalDate.of(2026, 11, 4), ZoneId.of("UTC"), {}, {}, {}) }
}
