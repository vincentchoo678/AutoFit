package com.autofit.domain.importing

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

// Hand-written parser for the Strong app's "Export data" CSV (RFC 4180 quoting, optional BOM). Pure Kotlin.

/** What a Set Order cell means. */
enum class SetKind { NORMAL, WARMUP, DROP, FAILURE, OTHER }

/** One CSV row after parsing. Numbers are exactly as in the file (no unit conversion yet). */
data class StrongRow(
    val start: LocalDateTime,
    val workoutName: String,
    /** Seconds; null when the cell is empty or unreadable (treated as "missing"). */
    val durationSec: Int?,
    val exerciseName: String,
    val kind: SetKind,
    /** Set number for [SetKind.NORMAL], otherwise null. */
    val setOrder: Int?,
    val weight: Double,
    val reps: Double,
    val distance: Double,
    val seconds: Double,
    /** Null when the RPE cell is empty. */
    val rpe: Double?
)

sealed interface StrongParseResult {
    data class Success(val rows: List<StrongRow>, val invalidRows: Int) : StrongParseResult

    /** Not a Strong export (or empty). */
    data class NotStrong(val reason: String) : StrongParseResult
}

private val DateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

private val RequiredHeaders = listOf("date", "workout name", "exercise name", "set order", "weight", "reps")

/**
 * Parses the whole file. A row with an unreadable date or number is counted in `invalidRows` and left out; it never
 * throws and never stops the other rows.
 */
fun parseStrongCsv(text: String): StrongParseResult {
    val records = splitCsv(text.removePrefix("\uFEFF"))
    if (records.isEmpty()) return StrongParseResult.NotStrong("The file is empty.")

    val header = records.first().map { it.trim().lowercase() }
    val missing = RequiredHeaders.filter { it !in header }
    if (missing.isNotEmpty()) {
        return StrongParseResult.NotStrong("This does not look like a Strong export (missing: ${missing.joinToString()}).")
    }
    fun col(name: String) = header.indexOf(name)
    val iDate = col("date"); val iWorkout = col("workout name"); val iDuration = col("duration")
    val iExercise = col("exercise name"); val iOrder = col("set order"); val iWeight = col("weight"); val iReps = col("reps")
    val iDistance = col("distance"); val iSeconds = col("seconds"); val iRpe = col("rpe")

    val rows = mutableListOf<StrongRow>()
    var invalid = 0
    for (record in records.drop(1)) {
        if (record.all { it.isBlank() }) continue // a trailing blank line is not a row
        fun cell(i: Int) = if (i >= 0 && i in record.indices) record[i] else ""
        val row = parseRow(
            date = cell(iDate), workout = cell(iWorkout), duration = cell(iDuration), exercise = cell(iExercise),
            order = cell(iOrder), weight = cell(iWeight), reps = cell(iReps), distance = cell(iDistance),
            seconds = cell(iSeconds), rpe = cell(iRpe)
        )
        if (row == null) invalid++ else rows += row
    }
    return StrongParseResult.Success(rows, invalid)
}

private fun parseRow(
    date: String, workout: String, duration: String, exercise: String, order: String,
    weight: String, reps: String, distance: String, seconds: String, rpe: String
): StrongRow? {
    val start = try { LocalDateTime.parse(date.trim(), DateFormat) } catch (e: DateTimeParseException) { return null }
    if (exercise.isBlank()) return null
    // Empty numeric cells mean 0 (bodyweight weight, cardio rows without reps); text that is not a number is invalid.
    fun number(s: String): Double? =
        if (s.isBlank()) 0.0 else s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    val w = number(weight) ?: return null
    val r = number(reps) ?: return null
    val d = number(distance) ?: return null
    val sec = number(seconds) ?: return null
    val rpeValue = if (rpe.isBlank()) null else (rpe.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null)

    val o = order.trim().uppercase()
    val (kind, setNumber) = when {
        o.toIntOrNull() != null -> SetKind.NORMAL to o.toInt()
        o == "W" -> SetKind.WARMUP to null
        o == "D" -> SetKind.DROP to null
        o == "F" -> SetKind.FAILURE to null
        o.isEmpty() -> return null
        else -> SetKind.OTHER to null // anything else non-numeric
    }
    return StrongRow(
        start = start, workoutName = workout.trim(), durationSec = parseStrongDuration(duration),
        exerciseName = exercise, kind = kind, setOrder = setNumber,
        weight = w, reps = r, distance = d, seconds = sec, rpe = rpeValue
    )
}

/** "1h 58m", "1h", "41m", "48s", "1h 2m" -> seconds. Null for an empty or unreadable cell. */
fun parseStrongDuration(text: String): Int? {
    val t = text.trim().lowercase()
    if (t.isEmpty()) return null
    val parts = Regex("""(\d+)\s*([hms])""").findAll(t).toList()
    if (parts.isEmpty()) return null
    // Everything in the cell must be consumed by h / m / s parts, otherwise it is unreadable.
    if (parts.joinToString("") { it.value.filterNot(Char::isWhitespace) } != t.filterNot(Char::isWhitespace)) return null
    var total = 0
    for (p in parts) {
        val n = p.groupValues[1].toInt()
        total += when (p.groupValues[2]) { "h" -> n * 3600; "m" -> n * 60; else -> n }
    }
    return total
}

/** RFC 4180: quoted fields, "" for a quote, commas and newlines inside quotes, CRLF or LF row ends. */
internal fun splitCsv(text: String): List<List<String>> {
    val records = mutableListOf<List<String>>()
    var fields = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    fun endField() { fields.add(field.toString()); field.setLength(0) }
    fun endRecord() { endField(); records.add(fields); fields = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            inQuotes -> when {
                c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { field.append('"'); i++ }
                c == '"' -> inQuotes = false
                else -> field.append(c)
            }
            c == '"' -> inQuotes = true
            c == ',' -> endField()
            c == '\r' -> { if (i + 1 < text.length && text[i + 1] == '\n') i++; endRecord() }
            c == '\n' -> endRecord()
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || fields.isNotEmpty()) endRecord() // last line without a newline
    return records
}
