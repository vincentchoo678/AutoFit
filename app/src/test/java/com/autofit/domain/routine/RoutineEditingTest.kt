package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineEditingTest {

    private fun ex(name: String, sets: Int = 3, low: Int = 8, high: Int = 12, rir: Float = 2f) =
        RoutineExercise(name, sets, low, high, rir)

    private fun routine(vararg days: RoutineDay, name: String = "My Routine") = GeneratedRoutine(name, days.toList())
    private fun day(name: String, vararg exercises: RoutineExercise) = RoutineDay(name, exercises.toList())
    private fun master(name: String, compound: Boolean) = MasterExercise(1, name, "Chest", "Barbell", compound, emptySet())

    private val valid = routine(day("Push", ex("Bench Press"), ex("Dips")), day("Pull", ex("Row")))

    // ---- defaults ----

    @Test fun `compound default is 3 x 6-10 at RIR 2`() {
        assertEquals(RoutineExercise("Squat", 3, 6, 10, 2f), defaultRoutineExercise(master("Squat", true)))
    }

    @Test fun `isolation default is 3 x 10-15 at RIR 1`() {
        assertEquals(RoutineExercise("Curl", 3, 10, 15, 1f), defaultRoutineExercise(master("Curl", false)))
    }

    // ---- days ----

    @Test fun `addDay appends an empty day and leaves the original unchanged`() {
        val original = routine(day("Day 1"))
        val updated = original.addDay("Day 2")
        assertEquals(listOf("Day 1", "Day 2"), updated.days.map { it.dayName })
        assertTrue(updated.days[1].exercises.isEmpty())
        assertEquals(1, original.days.size)
    }

    @Test fun `addDay is a no-op at the max days`() {
        val full = GeneratedRoutine("R", List(AutoFitConstants.BUILDER_MAX_DAYS) { day("D$it") })
        assertEquals(full, full.addDay("Extra"))
    }

    @Test fun `renameDay renames and ignores a bad index`() {
        assertEquals("Legs", valid.renameDay(1, "Legs").days[1].dayName)
        assertEquals(valid, valid.renameDay(5, "X"))
        assertEquals(valid, valid.renameDay(-1, "X"))
        assertEquals("Push", valid.days[0].dayName)
    }

    @Test fun `removeDay removes and ignores a bad index`() {
        assertEquals(listOf("Pull"), valid.removeDay(0).days.map { it.dayName })
        assertEquals(valid, valid.removeDay(2))
        assertEquals(2, valid.days.size)
    }

    // ---- exercises ----

    @Test fun `addExercises appends and skips names already in the day`() {
        val updated = valid.addExercises(0, listOf(ex("Dips"), ex("Fly")))
        assertEquals(listOf("Bench Press", "Dips", "Fly"), updated.days[0].exercises.map { it.exerciseName })
        assertEquals(2, valid.days[0].exercises.size)
    }

    @Test fun `addExercises duplicate check is case-insensitive and covers the batch itself`() {
        val updated = valid.addExercises(0, listOf(ex("dips"), ex("Fly"), ex("FLY")))
        assertEquals(listOf("Bench Press", "Dips", "Fly"), updated.days[0].exercises.map { it.exerciseName })
    }

    @Test fun `addExercises allows the same exercise on different days`() {
        assertEquals(2, valid.addExercises(1, listOf(ex("Dips"))).days[1].exercises.size)
    }

    @Test fun `addExercises stops at the per-day maximum`() {
        val nearFull = routine(day("D", *Array(AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY - 1) { ex("E$it") }))
        val updated = nearFull.addExercises(0, listOf(ex("A"), ex("B")))
        assertEquals(AutoFitConstants.BUILDER_MAX_EXERCISES_PER_DAY, updated.days[0].exercises.size)
        assertEquals("A", updated.days[0].exercises.last().exerciseName)
    }

    @Test fun `addExercises with a bad index is a no-op`() {
        assertEquals(valid, valid.addExercises(9, listOf(ex("Fly"))))
    }

    @Test fun `removeExercise removes and ignores bad indices`() {
        assertEquals(listOf("Dips"), valid.removeExercise(0, 0).days[0].exercises.map { it.exerciseName })
        assertEquals(valid, valid.removeExercise(0, 5))
        assertEquals(valid, valid.removeExercise(7, 0))
        assertEquals(2, valid.days[0].exercises.size)
    }

    @Test fun `moveExercise swaps neighbours`() {
        assertEquals(listOf("Dips", "Bench Press"), valid.moveExercise(0, 0, 1).days[0].exercises.map { it.exerciseName })
        assertEquals(listOf("Dips", "Bench Press"), valid.moveExercise(0, 1, -1).days[0].exercises.map { it.exerciseName })
        assertEquals("Bench Press", valid.days[0].exercises[0].exerciseName)
    }

    @Test fun `moveExercise is a no-op at both ends and for bad indices`() {
        assertEquals(valid, valid.moveExercise(0, 0, -1))
        assertEquals(valid, valid.moveExercise(0, 1, 1))
        assertEquals(valid, valid.moveExercise(0, 9, 1))
        assertEquals(valid, valid.moveExercise(9, 0, 1))
    }

    @Test fun `updateExercise replaces one exercise and ignores bad indices`() {
        val updated = valid.updateExercise(0, 1, ex("Dips", sets = 5))
        assertEquals(5, updated.days[0].exercises[1].sets)
        assertEquals(3, valid.days[0].exercises[1].sets)
        assertEquals(valid, valid.updateExercise(0, 4, ex("X")))
        assertEquals(valid, valid.updateExercise(4, 0, ex("X")))
    }

    // ---- validation ----

    @Test fun `a valid routine has no issues`() {
        assertTrue(validateRoutine(valid).isEmpty())
    }

    @Test fun `blank routine name`() {
        assertEquals(listOf(RoutineIssue.BlankRoutineName), validateRoutine(valid.copy(routineName = "  ")))
    }

    @Test fun `routine name too long`() {
        val long = "x".repeat(AutoFitConstants.BUILDER_MAX_NAME_LENGTH + 1)
        assertEquals(listOf(RoutineIssue.RoutineNameTooLong), validateRoutine(valid.copy(routineName = long)))
    }

    @Test fun `no days`() {
        assertEquals(listOf(RoutineIssue.NoDays), validateRoutine(valid.copy(days = emptyList())))
    }

    @Test fun `blank day name`() {
        val issues = validateRoutine(routine(day(" ", ex("A"))))
        assertEquals(listOf<RoutineIssue>(RoutineIssue.BlankDayName(0)), issues)
    }

    @Test fun `day name too long`() {
        val long = "x".repeat(AutoFitConstants.BUILDER_MAX_NAME_LENGTH + 1)
        assertEquals(listOf<RoutineIssue>(RoutineIssue.DayNameTooLong(0)), validateRoutine(routine(day(long, ex("A")))))
    }

    @Test fun `duplicate day names differing only by case`() {
        val issues = validateRoutine(routine(day("Push", ex("A")), day("push", ex("B"))))
        assertEquals(listOf<RoutineIssue>(RoutineIssue.DuplicateDayName(1, "push")), issues)
    }

    @Test fun `empty day`() {
        val issues = validateRoutine(routine(day("Push", ex("A")), day("Pull")))
        assertEquals(listOf<RoutineIssue>(RoutineIssue.EmptyDay(1, "Pull")), issues)
    }

    @Test fun `same exercise twice in one day`() {
        val issues = validateRoutine(routine(day("Push", ex("Dips"), ex("dips"))))
        assertEquals(listOf<RoutineIssue>(RoutineIssue.DuplicateExercise(0, "Push", "dips")), issues)
    }

    @Test fun `sets outside the limits`() {
        assertEquals(1, validateRoutine(routine(day("D", ex("A", sets = 0)))).size)
        val issues = validateRoutine(routine(day("D", ex("A", sets = AutoFitConstants.BUILDER_MAX_SETS + 1))))
        assertTrue(issues.single() is RoutineIssue.SetsOutOfRange)
    }

    @Test fun `reps outside the limits`() {
        assertTrue(validateRoutine(routine(day("D", ex("A", low = 0)))).single() is RoutineIssue.RepsOutOfRange)
        val tooHigh = ex("A", low = 5, high = AutoFitConstants.BUILDER_MAX_REPS + 1)
        assertTrue(validateRoutine(routine(day("D", tooHigh))).single() is RoutineIssue.RepsOutOfRange)
    }

    @Test fun `rep range high below low`() {
        val issues = validateRoutine(routine(day("D", ex("A", low = 10, high = 8))))
        assertEquals(listOf<RoutineIssue>(RoutineIssue.RepRangeInverted(0, "A")), issues)
    }

    @Test fun `target RIR out of range or off the half step grid`() {
        assertTrue(validateRoutine(routine(day("D", ex("A", rir = -0.5f)))).single() is RoutineIssue.InvalidTargetRir)
        assertTrue(validateRoutine(routine(day("D", ex("A", rir = 5.5f)))).single() is RoutineIssue.InvalidTargetRir)
        assertTrue(validateRoutine(routine(day("D", ex("A", rir = 1.3f)))).single() is RoutineIssue.InvalidTargetRir)
        // Spec change (routine-prompt): the hard RIR limit is now 0..4 (was 0..5), so 4 is the valid boundary and 4.5 is not.
        assertTrue(validateRoutine(routine(day("D", ex("A", rir = 4.5f)))).single() is RoutineIssue.InvalidTargetRir)
        assertTrue(validateRoutine(routine(day("D", ex("A", rir = 0f), ex("B", rir = 4f), ex("C", rir = 2.5f)))).isEmpty())
    }

    @Test fun `issues carry the day index so the tab can be highlighted`() {
        val issue = validateRoutine(routine(day("A", ex("X")), day("B"))).single()
        assertEquals(1, issue.dayIndex)
        assertEquals(null, RoutineIssue.NoDays.dayIndex)
    }
}
