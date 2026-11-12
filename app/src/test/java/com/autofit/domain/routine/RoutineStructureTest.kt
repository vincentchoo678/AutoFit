package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants as C
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test per hard rule [H] of docs/training-principles.md, at the boundary (passes) and just beyond it (fails). */
class RoutineStructureTest {

    private fun ex(name: String, sets: Int = 3, low: Int = 8, high: Int = 12, rir: Float = 2f) = RoutineExercise(name, sets, low, high, rir)
    private fun cardio(name: String = "Bike", minutes: Int = 20) = RoutineExercise(
        name, 1, 0, 0, 0f, kind = TrackingType.CARDIO, minutes = minutes, effort = CardioEffort.EASY
    )

    /** Three distinct strength items, the smallest valid day. */
    private fun items(prefix: String = "E", count: Int = 3) = (1..count).map { ex("$prefix$it") }
    private fun day(name: String, exercises: List<RoutineExercise> = items(name)) = RoutineDay(name, exercises)
    private fun routine(vararg days: RoutineDay, name: String = "My routine") = GeneratedRoutine(name, days.toList())

    private fun issues(r: GeneratedRoutine, days: Int? = null) = validateRoutineStructure(r, days)

    private val good = routine(day("A"), day("B"), day("C"))

    @Test fun aValidRoutine_hasNoIssues() = assertEquals(emptyList<RoutineIssue>(), issues(good, 3))

    // ---- day count (AI only) ----

    @Test fun dayCount_mustEqualDaysPerWeek_whenGiven() {
        assertTrue(issues(good, 3).isEmpty())
        val wrong = issues(good, 4).single()
        assertEquals(RoutineIssue.WrongDayCount(expected = 4, actual = 3), wrong)
        assertEquals("Day count was 3, must be 4.", wrong.message())
    }

    @Test fun dayCount_isNotChecked_forACustomRoutine() {
        assertTrue(issues(routine(day("Only")), null).isEmpty())
        assertTrue(issues(routine(*(1..7).map { day("D$it") }.toTypedArray()), null).isEmpty())
    }

    // ---- day names ----

    @Test fun dayNames_mustBeUnique_andNotBlank() {
        assertTrue(issues(routine(day("A"), day("A", items("X")))).single() is RoutineIssue.DuplicateDayName)
        assertTrue(issues(routine(day("a"), day("A", items("X")))).single() is RoutineIssue.DuplicateDayName) // case-insensitive
        assertTrue(issues(routine(day("  ", items("X")))).single() is RoutineIssue.BlankDayName)
    }

    // ---- items per day: 3-8, cardio counts ----

    @Test fun itemsPerDay_threeIsTheMinimum() {
        assertTrue(issues(routine(day("A", items("A", C.ROUTINE_MIN_EXERCISES_PER_DAY)))).isEmpty())
        val few = issues(routine(day("A", items("A", C.ROUTINE_MIN_EXERCISES_PER_DAY - 1)))).single()
        assertEquals(RoutineIssue.TooFewExercises(0, "A", 2), few)
    }

    @Test fun itemsPerDay_eightIsTheMaximum() {
        assertTrue(issues(routine(day("A", items("A", C.ROUTINE_MAX_EXERCISES_PER_DAY)))).isEmpty())
        val many = issues(routine(day("A", items("A", C.ROUTINE_MAX_EXERCISES_PER_DAY + 1)))).single()
        assertEquals(RoutineIssue.TooManyExercises(0, "A", 9), many)
    }

    @Test fun itemsPerDay_aCardioItemCountsAsAnItem() {
        assertTrue(issues(routine(day("A", items("A", 7) + cardio()))).isEmpty()) // 8 items
        assertTrue(issues(routine(day("A", items("A", 8) + cardio()))).single() is RoutineIssue.TooManyExercises) // 9 items
        assertTrue(issues(routine(day("A", items("A", 2) + cardio()))).isEmpty()) // 3 items
    }

    @Test fun anEmptyDay_isReportedOnce() {
        assertEquals(listOf<RoutineIssue>(RoutineIssue.EmptyDay(0, "A")), issues(routine(day("A", emptyList()))))
    }

    // ---- no duplicate exercise ----

    @Test fun noDuplicateExerciseInADay() {
        val dup = issues(routine(day("A", listOf(ex("Squat"), ex("squat"), ex("Row"))))).single()
        assertTrue(dup is RoutineIssue.DuplicateExercise)
        assertTrue(issues(routine(day("A", listOf(ex("Squat"), ex("Row"), ex("Curl"))), day("B", listOf(ex("Squat"), ex("Row"), ex("Curl"))))).isEmpty())
    }

    // ---- sets 1-5 ----

    @Test fun sets_oneToFive() {
        fun withSets(s: Int) = issues(routine(day("A", listOf(ex("A1", sets = s), ex("A2"), ex("A3")))))
        assertTrue(withSets(C.ROUTINE_MIN_SETS).isEmpty())
        assertTrue(withSets(C.ROUTINE_MAX_SETS).isEmpty())
        assertTrue(withSets(C.ROUTINE_MIN_SETS - 1).single() is RoutineIssue.SetsOutOfRange)
        assertTrue(withSets(C.ROUTINE_MAX_SETS + 1).single() is RoutineIssue.SetsOutOfRange)
    }

    // ---- reps 3 <= low <= high <= 30 ----

    private fun withReps(low: Int, high: Int) = issues(routine(day("A", listOf(ex("A1", low = low, high = high), ex("A2"), ex("A3")))))

    @Test fun reps_lowAtLeastThree_highAtMostThirty() {
        assertTrue(withReps(3, 6).isEmpty())
        assertTrue(withReps(24, 30).isEmpty())
        assertTrue(withReps(2, 6).single() is RoutineIssue.RepsOutOfRange)
        assertTrue(withReps(26, 31).single() is RoutineIssue.RepsOutOfRange)
    }

    @Test fun reps_highBelowLow_isInverted() {
        assertTrue(withReps(10, 8).single() is RoutineIssue.RepRangeInverted)
    }

    // ---- width 2-6 ----

    @Test fun repRangeWidth_twoToSix() {
        assertTrue(withReps(8, 10).isEmpty()) // width 2
        assertTrue(withReps(8, 14).isEmpty()) // width 6
        assertEquals(RoutineIssue.RepRangeWidth(0, "A1", 1), withReps(8, 9).single())
        assertEquals(RoutineIssue.RepRangeWidth(0, "A1", 7), withReps(8, 15).single())
        assertEquals(RoutineIssue.RepRangeWidth(0, "A1", 0), withReps(10, 10).single())
    }

    @Test fun repRangeWidth_isNotCheckedForCardio() {
        assertTrue(issues(routine(day("A", items("A", 2) + cardio()))).isEmpty())
    }

    // ---- RIR 0-4 in 0.5 steps ----

    @Test fun targetRir_zeroToFour_halfSteps() {
        fun withRir(r: Float) = issues(routine(day("A", listOf(ex("A1", rir = r), ex("A2"), ex("A3")))))
        assertTrue(withRir(0f).isEmpty())
        assertTrue(withRir(4f).isEmpty())
        assertTrue(withRir(2.5f).isEmpty())
        assertTrue(withRir(-0.5f).single() is RoutineIssue.InvalidTargetRir)
        assertTrue(withRir(4.5f).single() is RoutineIssue.InvalidTargetRir)
        assertTrue(withRir(1.3f).single() is RoutineIssue.InvalidTargetRir)
    }

    // ---- cardio ----

    @Test fun cardio_fiveToSixtyMinutes() {
        fun withMinutes(m: Int) = issues(routine(day("A", items("A", 2) + cardio(minutes = m))))
        assertTrue(withMinutes(5).isEmpty())
        assertTrue(withMinutes(60).isEmpty())
        assertTrue(withMinutes(4).single() is RoutineIssue.CardioMinutesOutOfRange)
        assertTrue(withMinutes(61).single() is RoutineIssue.CardioMinutesOutOfRange)
    }

    @Test fun cardio_atMostOnePerDay() {
        assertTrue(issues(routine(day("A", items("A", 2) + cardio("Bike")))).isEmpty())
        assertTrue(issues(routine(day("A", items("A", 2) + cardio("Bike") + cardio("Run")))).single() is RoutineIssue.TooManyCardioItems)
    }

    @Test fun everyDay_hasStrengthWork() {
        val onlyCardio = issues(routine(day("A", listOf(cardio("Bike"))))) // also too few items
        assertTrue(onlyCardio.any { it is RoutineIssue.NoStrengthWork })
    }

    // ---- routine name 1-40 ----

    @Test fun routineName_oneToForty() {
        assertTrue(issues(routine(day("A"), name = "x")).isEmpty())
        assertTrue(issues(routine(day("A"), name = "x".repeat(C.ROUTINE_NAME_MAX_LENGTH))).isEmpty())
        assertTrue(issues(routine(day("A"), name = "x".repeat(C.ROUTINE_NAME_MAX_LENGTH + 1))).single() is RoutineIssue.RoutineNameTooLong)
        assertTrue(issues(routine(day("A"), name = "  ")).single() is RoutineIssue.BlankRoutineName)
    }

    // ---- repair note ----

    @Test fun repairNote_listsTheBrokenRules_andIsCapped() {
        val note = repairNote(issues(routine(day("A", items("A", 2))), days = 4))
        assertTrue(note.contains("Day count was 1, must be 4."))
        assertTrue(note.contains("\"A\" has 2 exercises"))
        val many = routine(*(1..20).map { day("D$it", items("D$it", 1)) }.toTypedArray())
        assertTrue(repairNote(issues(many)).split("\" has ").size <= 9)
    }

    @Test fun useCase_isTheSameFunction() {
        assertEquals(issues(good, 4), ValidateRoutineStructureUseCase()(good, 4))
    }

    // ---- editor limits are the same constants ----

    @Test fun builderLimits_areTheHardLimits() {
        assertEquals(C.ROUTINE_MAX_SETS, C.BUILDER_MAX_SETS)
        assertEquals(C.ROUTINE_MIN_REPS, C.BUILDER_MIN_REPS)
        assertEquals(C.ROUTINE_MAX_REPS, C.BUILDER_MAX_REPS)
        assertEquals(C.ROUTINE_MAX_TARGET_RIR, C.BUILDER_MAX_TARGET_RIR, 0f)
        assertEquals(C.ROUTINE_MAX_EXERCISES_PER_DAY, C.BUILDER_MAX_EXERCISES_PER_DAY)
    }
}
