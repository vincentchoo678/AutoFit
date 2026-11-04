package com.autofit.presentation.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Months from the first workout month to the current one, oldest first. */
internal fun calendarMonths(workoutDays: Set<LocalDate>, today: LocalDate): List<YearMonth> {
    val current = YearMonth.from(today)
    val first = workoutDays.minOrNull()?.let { YearMonth.from(it) } ?: current
    val months = mutableListOf<YearMonth>()
    var m = if (first.isAfter(current)) current else first
    while (!m.isAfter(current)) {
        months += m
        m = m.plusMonths(1)
    }
    return months
}

/** Leading blank cells before day 1 for a Monday-first grid. */
internal fun leadingBlanks(month: YearMonth): Int = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value

@Composable
fun CalendarSheet(
    workoutDays: Set<LocalDate>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onDayClick: (LocalDate) -> Unit
) {
    AutoFitSheet(onDismiss = onDismiss) {
        CalendarContent(workoutDays, today, onDismiss, onDayClick)
    }
}

@Composable
fun CalendarContent(
    workoutDays: Set<LocalDate>,
    today: LocalDate,
    onClose: () -> Unit,
    onDayClick: (LocalDate) -> Unit
) {
    val months = calendarMonths(workoutDays, today)
    // The current month is the last item: start scrolled to it.
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = months.lastIndex)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Calendar", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextAction("Close", onClick = onClose)
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        LazyColumn(state = listState, modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(months.size) { i -> MonthGrid(months[i], workoutDays, today, onDayClick) }
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, workoutDays: Set<LocalDate>, today: LocalDate, onDayClick: (LocalDate) -> Unit) {
    val blanks = leadingBlanks(month)
    val cells: List<LocalDate?> = List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            monthHeader(month),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
            modifier = Modifier.padding(bottom = 4.dp)
        )
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day -> DayCell(day, workoutDays, today, onDayClick, Modifier.weight(1f)) }
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate?, workoutDays: Set<LocalDate>, today: LocalDate, onDayClick: (LocalDate) -> Unit, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (day == null) return@Box
        val isWorkout = day in workoutDays
        val isFuture = day.isAfter(today)
        val base = Modifier.size(36.dp).clip(CircleShape)
        val styled = when {
            isWorkout -> base.background(AutoFitColors.Ink)
            day == today -> base.border(1.4.dp, AutoFitColors.Ink, CircleShape)
            else -> base
        }
        Box(
            if (isWorkout) styled.clickable { onDayClick(day) } else styled,
            contentAlignment = Alignment.Center
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = TextStyle(fontSize = 14.sp),
                color = when {
                    isWorkout -> AutoFitColors.OnInk
                    isFuture -> AutoFitColors.TextDisabled
                    else -> AutoFitColors.Ink
                }
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 560)
@Composable
private fun CalendarPreview() {
    AutoFitTheme {
        Column(Modifier.padding(horizontal = 20.dp)) {
            CalendarContent(
                workoutDays = setOf(LocalDate.of(2026, 10, 12), LocalDate.of(2026, 11, 3)),
                today = LocalDate.of(2026, 11, 4), onClose = {}, onDayClick = {}
            )
        }
    }
}
