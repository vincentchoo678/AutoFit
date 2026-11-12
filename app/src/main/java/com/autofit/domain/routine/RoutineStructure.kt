package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.GeneratedRoutine

/**
 * The hard rules [H] of docs/training-principles.md for a whole routine, fail-closed: any issue rejects the routine.
 * Built on [validateRoutine] (names, duplicates, sets, reps, RIR, cardio, strength work on every day) and adds the
 * rules that need more context:
 *  - the day count equals the profile's days per week ([expectedDays]; AI routines only, a custom routine may have any
 *    number of days, so the editor passes null);
 *  - 3-8 items per day (a cardio item is an item);
 *  - a rep range that is 2-6 wide, so the on-phone progression has room.
 * Every number comes from [AutoFitConstants], the same constants the prompt is built from.
 */
fun validateRoutineStructure(routine: GeneratedRoutine, expectedDays: Int?): List<RoutineIssue> {
    val issues = validateRoutine(routine).toMutableList()

    if (expectedDays != null && routine.days.size != expectedDays) {
        issues += RoutineIssue.WrongDayCount(expected = expectedDays, actual = routine.days.size)
    }

    routine.days.forEachIndexed { dayIndex, day ->
        val name = day.dayName.trim()
        val count = day.exercises.size
        // An empty day is already reported by validateRoutine (EmptyDay); do not say it twice.
        if (count in 1 until AutoFitConstants.ROUTINE_MIN_EXERCISES_PER_DAY) issues += RoutineIssue.TooFewExercises(dayIndex, name, count)
        if (count > AutoFitConstants.ROUTINE_MAX_EXERCISES_PER_DAY) issues += RoutineIssue.TooManyExercises(dayIndex, name, count)

        day.exercises.filter { !it.isCardio }.forEach { e ->
            val repsRange = AutoFitConstants.ROUTINE_MIN_REPS..AutoFitConstants.ROUTINE_MAX_REPS
            val validPair = e.repRangeLow in repsRange && e.repRangeHigh in repsRange && e.repRangeHigh >= e.repRangeLow
            val width = e.repRangeHigh - e.repRangeLow
            if (validPair && width !in AutoFitConstants.ROUTINE_MIN_REP_WIDTH..AutoFitConstants.ROUTINE_MAX_REP_WIDTH) {
                issues += RoutineIssue.RepRangeWidth(dayIndex, e.exerciseName, width)
            }
        }
    }
    return issues
}

/** Use-case wrapper so the repository (and its tests) depend on one small object. */
class ValidateRoutineStructureUseCase {
    operator fun invoke(routine: GeneratedRoutine, expectedDays: Int?): List<RoutineIssue> = validateRoutineStructure(routine, expectedDays)
}

/** The repair note sent with the ONE automatic retry, e.g. "Day count was 6, must be 4. \"Push A\" has 2 exercises, ..." */
fun repairNote(issues: List<RoutineIssue>): String =
    issues.map { it.message() }.distinct().take(MAX_REPAIR_NOTE_ISSUES).joinToString(" ")

private const val MAX_REPAIR_NOTE_ISSUES = 8
