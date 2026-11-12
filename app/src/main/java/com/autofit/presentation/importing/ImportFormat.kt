package com.autofit.presentation.importing

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Pure wording for the import screen (fixed Locale, JVM-tested).

private val DateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun count(n: Int) = String.format(Locale.US, "%,d", n)

private fun noun(n: Int, one: String, many: String) = "${count(n)} ${if (n == 1) one else many}"

fun importDate(millis: Long, zone: ZoneId): String = DateFormat.format(Instant.ofEpochMilli(millis).atZone(zone))

/** "462 workouts, 24 Apr 2024 - 10 Nov 2026, 6,151 sets". */
fun previewHeadline(p: ImportPreview, zone: ZoneId): String {
    val range = if (p.firstStartMillis != null && p.lastStartMillis != null) {
        ", ${importDate(p.firstStartMillis, zone)} - ${importDate(p.lastStartMillis, zone)}"
    } else {
        ""
    }
    return "${noun(p.workouts, "workout", "workouts")}$range, ${noun(p.sets, "set", "sets")}"
}

/** "Skipped: 1,200 warm-ups, 40 drop sets, 3 duplicates"; only non-zero parts, or "Nothing skipped". */
fun skippedLine(p: ImportPreview): String {
    val parts = buildList {
        if (p.warmupsSkipped > 0) add(noun(p.warmupsSkipped, "warm-up", "warm-ups"))
        if (p.dropsSkipped > 0) add(noun(p.dropsSkipped, "drop set", "drop sets"))
        if (p.duplicates > 0) add(noun(p.duplicates, "duplicate workout", "duplicate workouts"))
        if (p.invalidRows > 0) add(noun(p.invalidRows, "invalid row", "invalid rows"))
    }
    return if (parts.isEmpty()) "Nothing skipped" else "Skipped: ${parts.joinToString(", ")}"
}

fun cardioLine(p: ImportPreview): String? =
    if (p.cardioRows > 0) "${noun(p.cardioRows, "cardio or timed row", "cardio or timed rows")} (imported as cardio logs where the exercise is cardio)" else null

/** "Exercises: 61 matched, 25 need a decision". */
fun exercisesLine(p: ImportPreview): String = "Exercises: ${count(p.exercisesMatched)} matched, ${count(p.exercisesToReview)} need a decision"

/** "Imported 462 workouts", or "0 new workouts (462 duplicates)" when everything was already there. */
fun resultTitle(r: ImportResult): String =
    if (r.importedWorkouts == 0 && r.duplicates > 0) "0 new workouts (${noun(r.duplicates, "duplicate", "duplicates")})"
    else "Imported ${noun(r.importedWorkouts, "workout", "workouts")}"

fun resultDetail(r: ImportResult): String = buildList {
    add(noun(r.sets, "set", "sets"))
    if (r.cardioLogs > 0) add(noun(r.cardioLogs, "cardio log", "cardio logs"))
    if (r.duplicates > 0 && r.importedWorkouts > 0) add(noun(r.duplicates, "duplicate skipped", "duplicates skipped"))
    if (r.timedSkipped > 0) add("${noun(r.timedSkipped, "timed row", "timed rows")} skipped")
}.joinToString(", ")

/** "Delete 462 imported workouts? Your AutoFit workouts are kept." */
fun removeConfirmText(workouts: Int): String =
    "Delete ${noun(workouts, "imported workout", "imported workouts")}? Your AutoFit workouts are kept."
