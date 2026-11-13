package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.HistorySession
import com.autofit.domain.model.HistorySet
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import kotlin.math.roundToInt

// "From my history": turn recent workouts into a draft routine. Pure and LOCAL: no AI, no weights, nothing saved here.
// The draft opens in the routine editor, which runs the usual hard-rule checks on Save.

private const val DAY_MILLIS = 24L * 60 * 60 * 1000

/** Workouts finished at or after this time are offered (boundary inclusive). */
fun historyWindowStartMillis(nowMillis: Long): Long = nowMillis - AutoFitConstants.HISTORY_ROUTINE_WINDOW_DAYS * DAY_MILLIS

/** One selectable workout name on the pick screen. */
data class HistoryPick(val name: String, val count: Int, val lastMillis: Long)

/** Trim and collapse inner spaces, so "Upper", " upper " and "UPPER" are one workout name. */
private fun cleanName(name: String): String = name.trim().replace(Regex("\\s+"), " ")

private fun nameKey(name: String): String = cleanName(name).lowercase()

/**
 * The distinct workout names of [sessions] (grouped case-insensitively, trimmed), each with how many times it was done
 * and when last; most frequent first, then most recent. The shown spelling is the newest session's.
 */
fun buildHistoryPickList(sessions: List<HistorySession>): List<HistoryPick> =
    sessions.filter { cleanName(it.dayName).isNotEmpty() }
        .groupBy { nameKey(it.dayName) }
        .map { (_, group) ->
            val newest = group.maxBy { it.completedAtMillis }
            HistoryPick(cleanName(newest.dayName), group.size, newest.completedAtMillis)
        }
        .sortedWith(compareByDescending<HistoryPick> { it.count }.thenByDescending { it.lastMillis }.thenBy { it.name.lowercase() })

/**
 * One routine day per picked name, in the picked order, built from that name's MOST RECENT session. Exercises keep
 * their logged order and appear once. No weights are stored (routines never hold weights; the first workout prescribes
 * from the same history as always). Exercises that are not in [infoByName] (lower-case name -> library entry) are
 * skipped: a routine item must be a library exercise. The result still goes through the editor's structure checks.
 */
fun buildRoutineFromHistory(
    sessions: List<HistorySession>,
    pickedNames: List<String>,
    infoByName: Map<String, MasterExercise>
): GeneratedRoutine {
    val days = pickedNames.mapNotNull { picked ->
        val key = nameKey(picked)
        val session = sessions.filter { nameKey(it.dayName) == key }.maxByOrNull { it.completedAtMillis }
            ?: return@mapNotNull null
        RoutineDay(
            dayName = cleanName(picked).take(AutoFitConstants.ROUTINE_NAME_MAX_LENGTH).trim(),
            exercises = exercisesOf(session, infoByName)
        )
    }
    val name = (pickedNames.map(::cleanName).filter { it.isNotEmpty() }.joinToString(" / ") + " (from history)")
        .trim().take(AutoFitConstants.ROUTINE_NAME_MAX_LENGTH).trimEnd()
    return GeneratedRoutine(routineName = name, days = days)
}

private fun exercisesOf(session: HistorySession, infoByName: Map<String, MasterExercise>): List<RoutineExercise> {
    // Group the rows by exercise, in the order each exercise was first logged (repeats are merged).
    val byExercise = LinkedHashMap<String, MutableList<HistorySet>>()
    session.sets.forEach { byExercise.getOrPut(it.exerciseName.trim().lowercase()) { mutableListOf() }.add(it) }

    val items = mutableListOf<RoutineExercise>()
    var cardioAdded = false
    for ((key, rows) in byExercise) {
        val info = infoByName[key] ?: continue
        if (info.isCardio || rows.any { it.isCardioRow }) {
            if (cardioAdded) continue // at most one cardio item per day
            cardioAdded = true
            items += cardioItem(info.name, rows)
        } else {
            strengthItem(info.name, rows.filter { !it.isCardioRow })?.let { items += it }
        }
    }
    return items.take(AutoFitConstants.ROUTINE_MAX_EXERCISES_PER_DAY)
}

private fun cardioItem(name: String, rows: List<HistorySet>): RoutineExercise {
    val seconds = rows.firstNotNullOfOrNull { it.durationSec }
    val minutes = if (seconds != null) (seconds + 30) / 60 else AutoFitConstants.CARDIO_DEFAULT_MINUTES // nearest minute
    return RoutineExercise(
        exerciseName = name, sets = 1, repRangeLow = 0, repRangeHigh = 0, targetRir = 0f,
        kind = TrackingType.CARDIO,
        minutes = minutes.coerceIn(AutoFitConstants.CARDIO_MIN_MINUTES, AutoFitConstants.CARDIO_MAX_ITEM_MINUTES),
        effort = rows.firstNotNullOfOrNull { it.effort } ?: CardioEffort.EASY
    )
}

private fun strengthItem(name: String, rows: List<HistorySet>): RoutineExercise? {
    if (rows.isEmpty()) return null
    val (low, high) = fitRepRange(rows.map { it.reps })
    return RoutineExercise(
        exerciseName = name,
        sets = rows.size.coerceIn(AutoFitConstants.ROUTINE_MIN_SETS, AutoFitConstants.ROUTINE_MAX_SETS),
        repRangeLow = low,
        repRangeHigh = high,
        targetRir = meanRirOrDefault(rows.mapNotNull { it.rirAchieved })
    )
}

/** Mean of the logged RIR values rounded to 0.5 and clamped to the hard limit; 2.0 when none was logged. */
private fun meanRirOrDefault(values: List<Float>): Float {
    if (values.isEmpty()) return DEFAULT_HISTORY_RIR
    val rounded = (values.average() * 2).roundToInt() / 2f
    return rounded.coerceIn(0f, AutoFitConstants.ROUTINE_MAX_TARGET_RIR)
}

private const val DEFAULT_HISTORY_RIR = 2.0f

/**
 * The logged reps as a rep range that satisfies the hard rules: low = min, high = max, both clamped to 3..30;
 * a width below 2 becomes low + 2; a width above 6 is centred on the median (low = max(3, median - 3), high = low + 6).
 * The result always stays inside 3..30.
 */
internal fun fitRepRange(reps: List<Int>): Pair<Int, Int> {
    val minReps = AutoFitConstants.ROUTINE_MIN_REPS
    val maxReps = AutoFitConstants.ROUTINE_MAX_REPS
    val clamped = reps.map { it.coerceIn(minReps, maxReps) }.sorted()
    var low = clamped.first()
    var high = clamped.last()
    val width = high - low
    if (width < AutoFitConstants.ROUTINE_MIN_REP_WIDTH) {
        high = low + AutoFitConstants.ROUTINE_MIN_REP_WIDTH
    } else if (width > AutoFitConstants.ROUTINE_MAX_REP_WIDTH) {
        val median = clamped[clamped.size / 2]
        low = maxOf(minReps, median - AutoFitConstants.ROUTINE_MAX_REP_WIDTH / 2)
        high = low + AutoFitConstants.ROUTINE_MAX_REP_WIDTH
    }
    if (high > maxReps) { // keep the width and slide the range down, e.g. 30 reps -> 28-30
        val w = high - low
        high = maxReps
        low = high - w
    }
    return low to high
}
