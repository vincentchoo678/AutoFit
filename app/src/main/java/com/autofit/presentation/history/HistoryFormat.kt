package com.autofit.presentation.history

import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.cardioText
import com.autofit.domain.workout.formatDistanceKm

import com.autofit.presentation.common.format.plural
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.LoggedSet
import com.autofit.presentation.common.format.formatKg
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

// Pure text builders for the History screens (fixed Locale so tests and screens match).

private val DayLine = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH)
private val DayLineWithYear = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH)
private val TimeOfDay = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val ShortDate = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val MonthName = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** 50 -> "50 min", 82 -> "1 h 22 min", 60 -> "1 h". */
fun formatDurationMinutes(minutes: Int): String {
    val m = minutes.coerceAtLeast(0)
    return when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }
}

/** "NOVEMBER 2026" (the caller adds letter spacing). */
fun monthHeader(month: YearMonth): String = month.format(MonthName).uppercase(Locale.ENGLISH)

/** "Tuesday, 3 Nov  ·  18:05" style pieces for the card. */
fun cardDateLine(start: LocalDateTime): String = "${start.format(DayLine)}, ${start.format(TimeOfDay)}"

/** "Tuesday, 3 Nov 2026, 18:05" for the detail subtitle. */
fun detailSubtitle(start: LocalDateTime): String = "${start.format(DayLineWithYear)}, ${start.format(TimeOfDay)}"

fun shortDate(date: LocalDate): String = date.format(ShortDate)

/**
 * "84.0 kg × 8"; bodyweight with no added load "20 reps"; bodyweight with added load "+5 kg × 17".
 * (× is U+00D7.)
 */
fun formatSetText(exercise: CompletedExercise, set: LoggedSet): String = when {
    exercise.isCardio -> cardioSetText(set)
    exercise.isBodyweight && set.weightKg == 0f -> plural(set.reps, "rep", "reps")
    exercise.isBodyweight -> "+${formatKg(set.weightKg)} kg × ${set.reps}"
    else -> "${formatKg(set.weightKg)} kg × ${set.reps}"
}

/** "20 min, easy" (and ", 3.5 km" when a distance was logged). A cardio row keeps its time in seconds. */
fun cardioSetText(set: LoggedSet): String {
    val base = cardioText(CardioResult(set.durationSec ?: 0, set.distanceMeters, set.effort).minutes, set.effort)
    return set.distanceMeters?.let { "$base, ${formatDistanceKm(it)} km" } ?: base
}

/**
 * Session detail, right of a set: "RIR 1.5", or "as planned" for an assumed RIR (RirSource.PLANNED, rule 9). Null = show
 * nothing: no RIR (imported without RPE), a tapped effort (an estimate, never a number) or simplified mode (never RIR).
 */
fun detailRirLabel(rir: Float?, source: com.autofit.domain.model.RirSource?, simplified: Boolean): String? =
    if (rir != null && !simplified && source == com.autofit.domain.model.RirSource.PLANNED) "as planned"
    else rir?.takeIf { !simplified && source != com.autofit.domain.model.RirSource.EFFORT_TAP }?.let {
        if (it % 1f != 0f) "RIR ${String.format(java.util.Locale.US, "%.1f", it)}" else "RIR ${String.format(java.util.Locale.US, "%.0f", it)}"
    }
