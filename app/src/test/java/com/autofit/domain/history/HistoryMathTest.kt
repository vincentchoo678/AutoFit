package com.autofit.domain.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class HistoryMathTest {

    // ---- e1RM ----

    @Test fun e1rm_oneRepIsTheWeight_tenRepsEpley_overLimitIsNull() {
        assertEquals(100.0, estimatedOneRepMax(100f, 1)!!, 1e-9)
        assertEquals(133.3, estimatedOneRepMax(100f, 10)!!, 0.1)
        assertEquals(150.0, estimatedOneRepMax(100f, 15)!!, 1e-9) // limit itself is allowed
        assertNull(estimatedOneRepMax(100f, 16))
    }

    // ---- setScore ----

    private fun ex(id: Long, bodyweight: Boolean, vararg sets: LoggedSet) =
        CompletedExercise(id, "Ex$id", bodyweight, sets.toList())

    private fun s(n: Int, kg: Float, reps: Int) = LoggedSet(n, kg, reps, 2f)

    @Test fun setScore_weighted_isE1rm() {
        val bench = ex(1, false)
        assertEquals(133.3, setScore(bench, s(1, 100f, 10))!!, 0.1)
        assertNull(setScore(bench, s(1, 40f, 20)))
    }

    @Test fun setScore_bodyweightNoLoad_isReps() {
        assertEquals(20.0, setScore(ex(2, true), s(1, 0f, 20))!!, 1e-9)
    }

    @Test fun setScore_bodyweightWithLoad_isE1rmOfAddedLoad() {
        assertEquals(5.0 * (1 + 10 / 30.0), setScore(ex(2, true), s(1, 5f, 10))!!, 1e-9)
    }

    // ---- bestSet ----

    @Test fun bestSet_highestScore_tieKeepsEarlierSet() {
        val e = ex(1, false, s(1, 100f, 5), s(2, 100f, 8), s(3, 100f, 8))
        assertEquals(2, bestSet(e)!!.setNumber) // sets 2 and 3 tie; the later one loses
        assertNull(bestSet(ex(1, false)))
    }

    @Test fun bestSet_allUnscorable_fallsBackToHeaviest() {
        val e = ex(1, false, s(1, 30f, 20), s(2, 40f, 18))
        assertEquals(2, bestSet(e)!!.setNumber)
    }

    // ---- PRs ----

    private var nextId = 1L
    private fun workout(vararg exercises: CompletedExercise): CompletedWorkout {
        val id = nextId++
        return CompletedWorkout(id, "Day", Instant.EPOCH, Instant.EPOCH, 50, exercises.toList())
    }

    @Test fun firstSession_neverCounts() {
        assertTrue(detectPersonalRecords(listOf(workout(ex(1, false, s(1, 100f, 5))))).isEmpty())
    }

    @Test fun secondSessionBetter_isOnePr() {
        val a = workout(ex(1, false, s(1, 100f, 5)))
        val b = workout(ex(1, false, s(1, 100f, 6), s(2, 90f, 5)))
        assertEquals(setOf(PrKey(b.id, 1, 1)), detectPersonalRecords(listOf(a, b)))
    }

    @Test fun equalOrWorse_isNotAPr() {
        val a = workout(ex(1, false, s(1, 100f, 5)))
        val equal = workout(ex(1, false, s(1, 100f, 5)))
        val worse = workout(ex(1, false, s(1, 90f, 5)))
        assertTrue(detectPersonalRecords(listOf(a, equal, worse)).isEmpty())
    }

    @Test fun exercisesAreIndependent() {
        val a = workout(ex(1, false, s(1, 100f, 5)), ex(2, false, s(1, 50f, 5)))
        val b = workout(ex(1, false, s(1, 105f, 5)), ex(2, false, s(1, 40f, 5)))
        assertEquals(setOf(PrKey(b.id, 1, 1)), detectPersonalRecords(listOf(a, b)))
    }

    @Test fun onlyOnePrPerExercisePerWorkout() {
        val a = workout(ex(1, false, s(1, 100f, 5)))
        val b = workout(ex(1, false, s(1, 110f, 5), s(2, 120f, 5), s(3, 115f, 5)))
        val prs = detectPersonalRecords(listOf(a, b))
        assertEquals(1, prs.size)
        assertEquals(PrKey(b.id, 1, 2), prs.single())
    }

    @Test fun bodyweightRepsPr() {
        val a = workout(ex(2, true, s(1, 0f, 15)))
        val b = workout(ex(2, true, s(1, 0f, 17)))
        assertEquals(setOf(PrKey(b.id, 2, 1)), detectPersonalRecords(listOf(a, b)))
    }

    @Test fun laterSessionBeatsBestOfAllEarlier_notJustThePreviousOne() {
        val a = workout(ex(1, false, s(1, 100f, 5)))
        val b = workout(ex(1, false, s(1, 80f, 5))) // worse
        val c = workout(ex(1, false, s(1, 95f, 5))) // beats b but not a
        assertFalse(detectPersonalRecords(listOf(a, b, c)).contains(PrKey(c.id, 1, 1)))
    }

    // ---- weeks ----

    @Test fun weekStart_isMonday() {
        assertEquals(LocalDate.of(2026, 11, 2), weekStart(LocalDate.of(2026, 11, 2))) // Monday
        assertEquals(LocalDate.of(2026, 11, 2), weekStart(LocalDate.of(2026, 11, 8))) // Sunday
        assertEquals(LocalDate.of(2025, 12, 29), weekStart(LocalDate.of(2026, 1, 1))) // across the year boundary
    }

    @Test fun workoutsPerWeek_zeroFilledOldestFirst() {
        val today = LocalDate.of(2026, 11, 4) // Wednesday, week of Nov 2
        val dates = listOf(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 2), LocalDate.of(2026, 10, 19))
        val result = workoutsPerWeek(dates, today, 4)
        assertEquals(
            listOf(
                WeekCount(LocalDate.of(2026, 10, 12), 0),
                WeekCount(LocalDate.of(2026, 10, 19), 1),
                WeekCount(LocalDate.of(2026, 10, 26), 0),
                WeekCount(LocalDate.of(2026, 11, 2), 2)
            ),
            result
        )
    }

    // ---- edit workout: PRs read the sets live, so a corrected set is picked up ----

    @Test fun anEdit_thatRaisesASetAboveTheOldBest_marksThePr() {
        val first = workout(ex(1, false, s(1, 100f, 5)))
        val secondBefore = workout(ex(1, false, s(1, 100f, 5))) // equals the old best: no PR
        assertTrue(detectPersonalRecords(listOf(first, secondBefore)).isEmpty())
        // The user fixes a typo (100 -> 102.5 kg): the same workout, edited, now beats the old best.
        val secondEdited = secondBefore.copy(exercises = listOf(ex(1, false, s(1, 102.5f, 5))))
        assertEquals(setOf(PrKey(secondBefore.id, 1, 1)), detectPersonalRecords(listOf(first, secondEdited)))
    }

    @Test fun anEdit_thatLowersTheBest_removesThePr() {
        val first = workout(ex(1, false, s(1, 100f, 5)))
        val second = workout(ex(1, false, s(1, 110f, 5)))
        assertEquals(1, detectPersonalRecords(listOf(first, second)).size)
        val lowered = second.copy(exercises = listOf(ex(1, false, s(1, 90f, 5))))
        assertTrue(detectPersonalRecords(listOf(first, lowered)).isEmpty())
    }
}
