package com.autofit.presentation.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.domain.workout.timesFromForm
import com.autofit.domain.workout.validateWorkoutTimes
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.history.formatDurationMinutes
import com.autofit.presentation.theme.AutoFitTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ClockFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val DateFormat = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())

/** "18:05 - 19:12, 1 h 7 min" */
fun formatTimeRange(startMillis: Long, endMillis: Long, zone: ZoneId): String {
    val start = Instant.ofEpochMilli(startMillis).atZone(zone)
    val end = Instant.ofEpochMilli(endMillis).atZone(zone)
    val minutes = ((endMillis - startMillis) / 60_000L).toInt()
    return "${ClockFormat.format(start)} - ${ClockFormat.format(end)}, ${formatDurationMinutes(minutes)}"
}

private fun formatMinuteOfDay(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

/**
 * The shared manual-time fields: a date and a start and end time, each opening a Material 3 picker, with the
 * validation message (from [validateWorkoutTimes]) under them. Nothing here talks to a ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualTimeFields(
    date: LocalDate,
    startMinute: Int,
    endMinute: Int,
    errorMessage: String?,
    onDate: (LocalDate) -> Unit,
    onStart: (Int) -> Unit,
    onEnd: (Int) -> Unit
) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    when (picking) {
        "date" -> {
            val today = LocalDate.now()
            val state = rememberDatePickerState(
                initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                // The picker works in UTC midnights; no future days (the full rule is in validateWorkoutTimes).
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) =
                        Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today
                }
            )
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextAction("OK", onClick = {
                        state.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                        picking = null
                    })
                },
                dismissButton = { TextAction("Cancel", onClick = { picking = null }) }
            ) { DatePicker(state) }
        }

        "start", "end" -> {
            val isStart = picking == "start"
            val initial = if (isStart) startMinute else endMinute
            val state = rememberTimePickerState(initialHour = initial / 60, initialMinute = initial % 60, is24Hour = true)
            AlertDialog(
                onDismissRequest = { picking = null },
                containerColor = AutoFitTheme.colors.Surface,
                title = { Text(if (isStart) "Start time" else "End time") },
                text = { TimePicker(state) },
                confirmButton = {
                    TextAction("OK", onClick = {
                        val minute = state.hour * 60 + state.minute
                        if (isStart) onStart(minute) else onEnd(minute)
                        picking = null
                    })
                },
                dismissButton = { TextAction("Cancel", onClick = { picking = null }) }
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeFieldRow("Date", DateFormat.format(date)) { picking = "date" }
        TimeFieldRow("Start", formatMinuteOfDay(startMinute)) { picking = "start" }
        TimeFieldRow("End", formatMinuteOfDay(endMinute)) { picking = "end" }
        if (errorMessage != null) {
            Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = AutoFitTheme.colors.Fatigued)
        }
    }
}

@Composable
private fun TimeFieldRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AutoFitTheme.colors.Fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

private fun minuteOf(millis: Long, zone: ZoneId): Int {
    val t = Instant.ofEpochMilli(millis).atZone(zone)
    return t.hour * 60 + t.minute
}

/**
 * "Finish workout?" sheet. Time = Automatic (start = when the session started, end = now) or Set manually.
 * [unticked] > 0 shows the existing "sets aren't ticked" warning. [onFinish] gets null for Automatic.
 */
@Composable
fun FinishWorkoutSheet(
    unticked: Int,
    /** Working sets in the session; with [unticked] it decides which button is primary (rule 12). */
    totalSets: Int = 0,
    startedAtMillis: Long,
    nowMillis: Long,
    onFinish: (WorkoutTimes?) -> Unit,
    onDismiss: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault()
) {
    var manual by rememberSaveable { mutableStateOf(false) }
    // Manual defaults: the session's own date and start, ending now.
    var epochDay by rememberSaveable { mutableLongStateOf(Instant.ofEpochMilli(startedAtMillis).atZone(zone).toLocalDate().toEpochDay()) }
    var startMinute by rememberSaveable { mutableIntStateOf(minuteOf(startedAtMillis, zone)) }
    var endMinute by rememberSaveable { mutableIntStateOf(minuteOf(nowMillis, zone)) }
    val date = LocalDate.ofEpochDay(epochDay)
    val manualTimes = timesFromForm(date, startMinute, endMinute, zone)
    val error = if (manual) validateWorkoutTimes(manualTimes.startMillis, manualTimes.endMillis, System.currentTimeMillis()) else null

    AutoFitSheet(onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Finish workout?", style = MaterialTheme.typography.titleLarge)
            if (unticked > 0) {
                Text(
                    "${plural(unticked, "set", "sets")} ${if (unticked == 1) "isn't" else "aren't"} ticked. Unticked sets are discarded.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitTheme.colors.TextBody
                )
            }
            Text("Time", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("Automatic", selected = !manual, onClick = { manual = false }, modifier = Modifier.testTag(TestTags.FINISH_SHEET_AUTOMATIC))
                ChoiceChip("Set manually", selected = manual, onClick = { manual = true }, modifier = Modifier.testTag(TestTags.FINISH_SHEET_MANUAL))
            }
            if (manual) {
                ManualTimeFields(
                    date = date, startMinute = startMinute, endMinute = endMinute, errorMessage = error?.message,
                    onDate = { epochDay = it.toEpochDay() }, onStart = { startMinute = it }, onEnd = { endMinute = it }
                )
            } else {
                Text(formatTimeRange(startedAtMillis, nowMillis, zone), style = MaterialTheme.typography.bodyLarge)
            }
            val finish = { onFinish(if (manual) manualTimes else null) }
            // ui-polish-v2 rule 12: with most sets unticked, carrying on is the likelier intent, so it is the filled button.
            if (keepTrainingFirst(unticked, totalSets)) {
                PrimaryButton("Keep training", onClick = onDismiss, modifier = Modifier.testTag(TestTags.FINISH_SHEET_KEEP))
                SecondaryButton(
                    "Finish", onClick = finish, enabled = !manual || error == null,
                    modifier = Modifier.testTag(TestTags.FINISH_SHEET_FINISH)
                )
            } else {
                PrimaryButton(
                    "Finish",
                    onClick = finish,
                    enabled = !manual || error == null,
                    modifier = Modifier.testTag(TestTags.FINISH_SHEET_FINISH)
                )
                TextAction(
                    "Keep training", onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterHorizontally).testTag(TestTags.FINISH_SHEET_KEEP)
                )
            }
        }
    }
}

/** Workout detail > "Edit date and time": same fields and validation, prefilled; saves only the two timestamps. */
@Composable
fun EditWorkoutTimesSheet(
    startedAtMillis: Long,
    finishedAtMillis: Long,
    onSave: (WorkoutTimes) -> Unit,
    onDismiss: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault()
) {
    var epochDay by rememberSaveable { mutableLongStateOf(Instant.ofEpochMilli(startedAtMillis).atZone(zone).toLocalDate().toEpochDay()) }
    var startMinute by rememberSaveable { mutableIntStateOf(minuteOf(startedAtMillis, zone)) }
    var endMinute by rememberSaveable { mutableIntStateOf(minuteOf(finishedAtMillis, zone)) }
    val times = timesFromForm(LocalDate.ofEpochDay(epochDay), startMinute, endMinute, zone)
    val error = validateWorkoutTimes(times.startMillis, times.endMillis, System.currentTimeMillis())

    AutoFitSheet(onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Edit date and time", style = MaterialTheme.typography.titleLarge)
            ManualTimeFields(
                date = LocalDate.ofEpochDay(epochDay), startMinute = startMinute, endMinute = endMinute,
                errorMessage = error?.message,
                onDate = { epochDay = it.toEpochDay() }, onStart = { startMinute = it }, onEnd = { endMinute = it }
            )
            PrimaryButton("Save", onClick = { onSave(times) }, enabled = error == null)
            TextAction("Cancel", onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TimeRangePreview() {
    AutoFitTheme { Text(formatTimeRange(0L, 4_020_000L, ZoneId.of("UTC"))) }
}
