package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.workout.moveItem
import kotlin.math.round

// Pure, immutable routine editing for the manual builder. Every function returns a NEW value;
// out-of-range indices and limit breaches return the input unchanged (never throw).
// Exercises are picked from the master library, so names are valid by construction.

fun defaultRoutineExercise(master: MasterExercise): RoutineExercise =
    if (master.isCardio) {
        RoutineExercise(
            exerciseName = master.name,
            sets = 1, repRangeLow = 0, repRangeHigh = 0, targetRir = 0f, // unused for cardio
            kind = TrackingType.CARDIO,
            minutes = AutoFitConstants.CARDIO_DEFAULT_MINUTES,
            effort = CardioEffort.EASY
        )
    } else if (master.isCompound) {
        RoutineExercise(
            exerciseName = master.name,
            sets = AutoFitConstants.BUILDER_DEFAULT_SETS,
            repRangeLow = AutoFitConstants.BUILDER_COMPOUND_REPS_LOW,
            repRangeHigh = AutoFitConstants.BUILDER_COMPOUND_REPS_HIGH,
            targetRir = AutoFitConstants.BUILDER_COMPOUND_RIR
        )
    } else {
        RoutineExercise(
            exerciseName = master.name,
            sets = AutoFitConstants.BUILDER_DEFAULT_SETS,
            repRangeLow = AutoFitConstants.BUILDER_ISOLATION_REPS_LOW,
            repRangeHigh = AutoFitConstants.BUILDER_ISOLATION_REPS_HIGH,
            targetRir = AutoFitConstants.BUILDER_ISOLATION_RIR
        )
    }

// ------------------------------------------------------------------ edits

/** Appends an empty day. No-op at [AutoFitConstants.BUILDER_MAX_DAYS]. */
fun GeneratedRoutine.addDay(dayName: String): GeneratedRoutine =
    if (days.size >= AutoFitConstants.BUILDER_MAX_DAYS) this
    else copy(days = days + RoutineDay(dayName = dayName, exercises = emptyList()))

fun GeneratedRoutine.renameDay(dayIndex: Int, newName: String): GeneratedRoutine =
    updateDay(dayIndex) { it.copy(dayName = newName) }

/** Moves a day to a new position (days are ordered; "Up next" follows this order). Out-of-range = unchanged. */
fun GeneratedRoutine.moveDay(fromIndex: Int, toIndex: Int): GeneratedRoutine {
    if (fromIndex !in days.indices || toIndex !in days.indices || fromIndex == toIndex) return this
    val list = days.toMutableList()
    list.add(toIndex, list.removeAt(fromIndex))
    return copy(days = list)
}

fun GeneratedRoutine.removeDay(dayIndex: Int): GeneratedRoutine =
    if (dayIndex !in days.indices) this else copy(days = days.filterIndexed { i, _ -> i != dayIndex })

/**
 * Appends [toAdd] to the day, skipping names already in it (case-insensitive) and stopping at
 * [AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY].
 */
fun GeneratedRoutine.addExercises(dayIndex: Int, toAdd: List<RoutineExercise>): GeneratedRoutine =
    updateDay(dayIndex) { day ->
        val names = day.exercises.map { it.exerciseName.lowercase() }.toMutableSet()
        val room = AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY - day.exercises.size
        // At most one cardio item per day: the first one wins, extra ones are skipped.
        var cardioSeats = AutoFitConstants.CARDIO_MAX_PER_DAY - day.exercises.count { it.isCardio }
        val accepted = toAdd.filter { e ->
            names.add(e.exerciseName.lowercase()) && (!e.isCardio || cardioSeats-- > 0)
        }.take(room.coerceAtLeast(0))
        if (accepted.isEmpty()) day else day.copy(exercises = day.exercises + accepted)
    }

fun GeneratedRoutine.removeExercise(dayIndex: Int, exerciseIndex: Int): GeneratedRoutine =
    updateDay(dayIndex) { day ->
        if (exerciseIndex !in day.exercises.indices) day
        else day.copy(exercises = day.exercises.filterIndexed { i, _ -> i != exerciseIndex })
    }

/** Moves one exercise by [delta] positions (typically -1 / +1). No-op if the target is off either end. */
fun GeneratedRoutine.moveExercise(dayIndex: Int, exerciseIndex: Int, delta: Int): GeneratedRoutine =
    updateDay(dayIndex) { day ->
        val target = exerciseIndex + delta
        if (exerciseIndex !in day.exercises.indices || target !in day.exercises.indices || delta == 0) {
            day
        } else {
            val list = day.exercises.toMutableList()
            val moved = list.removeAt(exerciseIndex)
            list.add(target, moved)
            day.copy(exercises = list)
        }
    }

/** Drag-reorder: moves one exercise to [toIndex] (moveItem semantics, out-of-range = no-op). */
fun GeneratedRoutine.moveExerciseTo(dayIndex: Int, fromIndex: Int, toIndex: Int): GeneratedRoutine =
    updateDay(dayIndex) { day -> day.copy(exercises = moveItem(day.exercises, fromIndex, toIndex)) }

/** Undo for a swipe-delete: re-inserts at [index] (clamped). No-op if the day is full or the name is already there. */
fun GeneratedRoutine.insertExerciseAt(dayIndex: Int, index: Int, exercise: RoutineExercise): GeneratedRoutine =
    updateDay(dayIndex) { day ->
        if (day.exercises.size >= AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY ||
            day.exercises.any { it.exerciseName.equals(exercise.exerciseName, ignoreCase = true) } ||
            (exercise.isCardio && day.exercises.count { it.isCardio } >= AutoFitConstants.CARDIO_MAX_PER_DAY)
        ) day
        else day.copy(exercises = day.exercises.toMutableList().also { it.add(index.coerceIn(0, it.size), exercise) })
    }

fun GeneratedRoutine.updateExercise(dayIndex: Int, exerciseIndex: Int, updated: RoutineExercise): GeneratedRoutine =
    updateDay(dayIndex) { day ->
        if (exerciseIndex !in day.exercises.indices) day
        else day.copy(exercises = day.exercises.mapIndexed { i, e -> if (i == exerciseIndex) updated else e })
    }

private fun GeneratedRoutine.updateDay(dayIndex: Int, transform: (RoutineDay) -> RoutineDay): GeneratedRoutine =
    if (dayIndex !in days.indices) this
    else copy(days = days.mapIndexed { i, d -> if (i == dayIndex) transform(d) else d })

// -------------------------------------------------------------- validation

sealed interface RoutineIssue {
    /** Day the problem belongs to, or null for routine-level issues. Used to highlight a tab. */
    val dayIndex: Int?

    data object BlankRoutineName : RoutineIssue { override val dayIndex: Int? = null }
    data object RoutineNameTooLong : RoutineIssue { override val dayIndex: Int? = null }
    data object NoDays : RoutineIssue { override val dayIndex: Int? = null }
    data class BlankDayName(override val dayIndex: Int) : RoutineIssue
    data class DayNameTooLong(override val dayIndex: Int) : RoutineIssue
    data class DuplicateDayName(override val dayIndex: Int, val dayName: String) : RoutineIssue
    data class EmptyDay(override val dayIndex: Int, val dayName: String) : RoutineIssue
    data class DuplicateExercise(override val dayIndex: Int, val dayName: String, val exerciseName: String) : RoutineIssue
    data class SetsOutOfRange(override val dayIndex: Int, val exerciseName: String, val sets: Int) : RoutineIssue
    data class RepsOutOfRange(override val dayIndex: Int, val exerciseName: String) : RoutineIssue
    data class RepRangeInverted(override val dayIndex: Int, val exerciseName: String) : RoutineIssue
    data class InvalidTargetRir(override val dayIndex: Int, val exerciseName: String, val targetRir: Float) : RoutineIssue
    data class CardioMinutesOutOfRange(override val dayIndex: Int, val exerciseName: String, val minutes: Int) : RoutineIssue
    data class TooManyCardioItems(override val dayIndex: Int, val dayName: String) : RoutineIssue
    data class NoStrengthWork(override val dayIndex: Int, val dayName: String) : RoutineIssue
    // Added by the routine-prompt spec; reported by validateRoutineStructure (RoutineStructure.kt), not by validateRoutine.
    data class WrongDayCount(val expected: Int, val actual: Int) : RoutineIssue { override val dayIndex: Int? = null }
    data class TooFewExercises(override val dayIndex: Int, val dayName: String, val count: Int) : RoutineIssue
    data class TooManyExercises(override val dayIndex: Int, val dayName: String, val count: Int) : RoutineIssue
    data class RepRangeWidth(override val dayIndex: Int, val exerciseName: String, val width: Int) : RoutineIssue
}

/** Empty list = valid. */
fun validateRoutine(routine: GeneratedRoutine): List<RoutineIssue> {
    val issues = mutableListOf<RoutineIssue>()
    val max = AutoFitConstants.BUILDER_MAX_NAME_LENGTH

    if (routine.routineName.isBlank()) issues += RoutineIssue.BlankRoutineName
    else if (routine.routineName.trim().length > max) issues += RoutineIssue.RoutineNameTooLong
    if (routine.days.isEmpty()) issues += RoutineIssue.NoDays

    val seenDayNames = mutableSetOf<String>()
    routine.days.forEachIndexed { dayIndex, day ->
        val trimmed = day.dayName.trim()
        when {
            trimmed.isEmpty() -> issues += RoutineIssue.BlankDayName(dayIndex)
            trimmed.length > max -> issues += RoutineIssue.DayNameTooLong(dayIndex)
        }
        // Report the duplicate on the later day; blank names are already flagged above.
        if (trimmed.isNotEmpty() && !seenDayNames.add(trimmed.lowercase())) {
            issues += RoutineIssue.DuplicateDayName(dayIndex, trimmed)
        }
        if (day.exercises.isEmpty()) issues += RoutineIssue.EmptyDay(dayIndex, trimmed)
        // [H] cardio rules (principles 6b): at most one cardio item a day, and every day has strength work.
        if (day.exercises.count { it.isCardio } > AutoFitConstants.CARDIO_MAX_PER_DAY) {
            issues += RoutineIssue.TooManyCardioItems(dayIndex, trimmed)
        }
        if (day.exercises.isNotEmpty() && day.exercises.all { it.isCardio }) {
            issues += RoutineIssue.NoStrengthWork(dayIndex, trimmed)
        }

        val seenExercises = mutableSetOf<String>()
        day.exercises.forEach { e ->
            if (!seenExercises.add(e.exerciseName.lowercase())) {
                issues += RoutineIssue.DuplicateExercise(dayIndex, trimmed, e.exerciseName)
            }
            if (e.isCardio) {
                // Cardio has minutes, not sets / reps / RIR.
                if (e.minutes !in AutoFitConstants.CARDIO_MIN_MINUTES..AutoFitConstants.CARDIO_MAX_ITEM_MINUTES) {
                    issues += RoutineIssue.CardioMinutesOutOfRange(dayIndex, e.exerciseName, e.minutes)
                }
                return@forEach
            }
            if (e.sets !in AutoFitConstants.BUILDER_MIN_SETS..AutoFitConstants.BUILDER_MAX_SETS) {
                issues += RoutineIssue.SetsOutOfRange(dayIndex, e.exerciseName, e.sets)
            }
            val repsRange = AutoFitConstants.BUILDER_MIN_REPS..AutoFitConstants.BUILDER_MAX_REPS
            if (e.repRangeLow !in repsRange || e.repRangeHigh !in repsRange) {
                issues += RoutineIssue.RepsOutOfRange(dayIndex, e.exerciseName)
            } else if (e.repRangeHigh < e.repRangeLow) {
                issues += RoutineIssue.RepRangeInverted(dayIndex, e.exerciseName)
            }
            val onHalfStep = e.targetRir * 2f == round(e.targetRir * 2f)
            if (e.targetRir !in 0f..AutoFitConstants.BUILDER_MAX_TARGET_RIR || !onHalfStep) {
                issues += RoutineIssue.InvalidTargetRir(dayIndex, e.exerciseName, e.targetRir)
            }
        }
    }
    return issues
}

/** Human-readable message for the Save error list. */
fun RoutineIssue.message(): String = when (this) {
    RoutineIssue.BlankRoutineName -> "Give the routine a name."
    RoutineIssue.RoutineNameTooLong -> "Routine name is too long (max ${AutoFitConstants.BUILDER_MAX_NAME_LENGTH})."
    RoutineIssue.NoDays -> "Add at least one day."
    is RoutineIssue.BlankDayName -> "Day ${dayIndex + 1} needs a name."
    is RoutineIssue.DayNameTooLong -> "Day ${dayIndex + 1}: name is too long (max ${AutoFitConstants.BUILDER_MAX_NAME_LENGTH})."
    is RoutineIssue.DuplicateDayName -> "Two days are named \"$dayName\"."
    is RoutineIssue.EmptyDay -> "\"$dayName\" has no exercises."
    is RoutineIssue.DuplicateExercise -> "\"$dayName\" lists $exerciseName twice."
    is RoutineIssue.SetsOutOfRange ->
        "$exerciseName: sets must be ${AutoFitConstants.BUILDER_MIN_SETS}-${AutoFitConstants.BUILDER_MAX_SETS}."
    is RoutineIssue.RepsOutOfRange ->
        "$exerciseName: reps must be ${AutoFitConstants.BUILDER_MIN_REPS}-${AutoFitConstants.BUILDER_MAX_REPS}."
    is RoutineIssue.RepRangeInverted -> "$exerciseName: the top of the rep range is below the bottom."
    is RoutineIssue.InvalidTargetRir -> "$exerciseName: RIR must be 0-${AutoFitConstants.BUILDER_MAX_TARGET_RIR} in 0.5 steps."
    is RoutineIssue.CardioMinutesOutOfRange ->
        "$exerciseName: cardio must be ${AutoFitConstants.CARDIO_MIN_MINUTES}-${AutoFitConstants.CARDIO_MAX_ITEM_MINUTES} minutes."
    is RoutineIssue.TooManyCardioItems -> "\"$dayName\" has more than ${AutoFitConstants.CARDIO_MAX_PER_DAY} cardio item."
    is RoutineIssue.NoStrengthWork -> "\"$dayName\" needs at least one strength exercise."
    is RoutineIssue.WrongDayCount -> "Day count was $actual, must be $expected."
    is RoutineIssue.TooFewExercises ->
        "\"$dayName\" has $count exercises, it needs at least ${AutoFitConstants.ROUTINE_MIN_EXERCISES_PER_DAY}."
    is RoutineIssue.TooManyExercises ->
        "\"$dayName\" has $count exercises, the most a day can have is ${AutoFitConstants.ROUTINE_MAX_EXERCISES_PER_DAY}."
    is RoutineIssue.RepRangeWidth ->
        "$exerciseName: the rep range is $width wide, it must be ${AutoFitConstants.ROUTINE_MIN_REP_WIDTH}-${AutoFitConstants.ROUTINE_MAX_REP_WIDTH} wide."
}
