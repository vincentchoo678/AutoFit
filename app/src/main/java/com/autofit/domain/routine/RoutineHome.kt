package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Pure helpers for the Routine home cards. Compares LOCAL CALENDAR DATES (not 24 h spans)
// so a workout at 23:50 reads "Yesterday" at 00:10.
fun formatRelativeDay(thenMillis: Long, nowMillis: Long, zone: ZoneId): String {
    val then = Instant.ofEpochMilli(thenMillis).atZone(zone).toLocalDate()
    val now = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(then, now)
    return when {
        days <= 0 -> "Today" // includes clock skew (then after now)
        days == 1L -> "Yesterday"
        days < 14 -> "$days days ago"
        days < 60 -> "${days / 7} weeks ago"
        else -> "${days / 30} months ago"
    }
}

fun summarizeExercises(
    names: List<String>,
    maxShown: Int = AutoFitConstants.ROUTINE_CARD_MAX_NAMES
): String {
    if (names.isEmpty()) return "No exercises"
    val shown = names.take(maxShown).joinToString(", ")
    val extra = names.size - maxShown
    return if (extra > 0) "$shown, +$extra more" else shown
}
