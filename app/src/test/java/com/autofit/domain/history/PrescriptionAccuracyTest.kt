package com.autofit.domain.history

import com.autofit.domain.history.SetOutcome.EASY
import com.autofit.domain.history.SetOutcome.HIT
import com.autofit.domain.history.SetOutcome.MISS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** prescription-accuracy spec, Part 2: the outcome table and the summary. Target RIR 2 unless stated. */
class PrescriptionAccuracyTest {

    private fun out(kg: Float = 100f, reps: Int = 8, rir: Float? = 2f, pKg: Float? = 100f, pReps: Int? = 8, target: Float? = 2f) =
        setOutcome(pKg, pReps, target, kg, reps, rir)

    @Test fun nothingPrescribed_isNotScored() = assertNull(out(pKg = null, pReps = null))
    @Test fun onTarget_isHit() = assertEquals(HIT, out())
    @Test fun heavierAndMoreReps_isStillHit() = assertEquals(HIT, out(kg = 102.5f, reps = 9))

    @Test fun weightLowerByOneStep_isMiss() = assertEquals(MISS, out(kg = 98.75f))
    @Test fun fewerReps_isMiss() = assertEquals(MISS, out(reps = 7))
    @Test fun rirGapExactlyMinusOne_isHit() = assertEquals(HIT, out(rir = 1f))
    @Test fun rirJustBelowMinusOne_isMiss() = assertEquals(MISS, out(rir = 0.5f))
    @Test fun rirGapExactlyPlusTwo_isEasy() = assertEquals(EASY, out(rir = 4f))
    @Test fun rirJustBelowPlusTwo_isHit() = assertEquals(HIT, out(rir = 3.5f))
    @Test fun unknownRir_isHitWhenWeightAndRepsMet() = assertEquals(HIT, out(rir = null))
    @Test fun unknownRir_butFewerReps_isMiss() = assertEquals(MISS, out(rir = null, reps = 7))
    @Test fun missBeatsEasy_whenRepsShort() = assertEquals(MISS, out(reps = 7, rir = 5f))
    @Test fun bodyweightRepsOnly_skipsTheWeightCheck() = assertEquals(HIT, out(kg = 0f, pKg = null, reps = 10, pReps = 10))

    @Test fun summary_countsAndPercentages() {
        val s = accuracySummary(List(82) { HIT } + List(11) { EASY } + List(7) { MISS } + listOf(null, null))
        assertEquals(100, s.scored)
        assertEquals(82, s.hitPercent); assertEquals(11, s.easyPercent); assertEquals(7, s.missPercent)
        assertTrue(s.isEnough)
        assertEquals("Prescription accuracy (30 days): 82% on target, 11% too easy, 7% too hard", s.cardText())
    }

    @Test fun summary_hiddenBelowTwentySets() {
        assertFalse(accuracySummary(List(19) { HIT }).isEnough)
        assertTrue(accuracySummary(List(20) { HIT }).isEnough)
        assertEquals(0, accuracySummary(emptyList()).hitPercent)
    }

    private val now = Instant.parse("2026-11-18T12:00:00Z").toEpochMilli()

    private fun workout(id: Long, daysAgo: Long, sets: List<LoggedSet>, cardio: Boolean = false) = CompletedWorkout(
        id = id, dayName = "A", startedAt = Instant.ofEpochMilli(now - daysAgo * 86_400_000L),
        finishedAt = Instant.ofEpochMilli(now - daysAgo * 86_400_000L), durationMinutes = 30,
        exercises = listOf(CompletedExercise(7, "Bench", false, sets, isCardio = cardio))
    )

    private fun set(n: Int, rir: Float? = 2f, prescribed: Boolean = true) =
        LoggedSet(n, 100f, 8, rir, prescribedWeightKg = if (prescribed) 100f else null, prescribedReps = if (prescribed) 8 else null, targetRir = 2f)

    @Test fun window_onlyLastThirtyDays_andUnprescribedSetsScoreNothing() {
        val inWindow = workout(1, 5, listOf(set(1), set(2, rir = 4f), set(3, prescribed = false)))
        val old = workout(2, 31, listOf(set(1), set(2)))
        val s = accuracySummary(listOf(inWindow, old), now)
        assertEquals(2, s.scored); assertEquals(1, s.hit); assertEquals(1, s.easy)
    }

    @Test fun window_cardioIsExcluded_andExerciseFilterWorks() {
        val strength = workout(1, 1, listOf(set(1)))
        val cardio = workout(2, 1, listOf(set(1)), cardio = true)
        assertEquals(1, accuracySummary(listOf(strength, cardio), now).scored)
        assertEquals(0, accuracySummary(listOf(strength), now, exerciseId = 99).scored)
    }

    @Test fun csv_hasOnlyScoredSets_andNoNames() {
        val csv = prescriptionAccuracyCsv(listOf(workout(1, 0, listOf(set(1), set(2, prescribed = false)))), ZoneOffset.UTC)
        val lines = csv.trim().lines()
        assertEquals("date,exercise_id,prescribed,logged,outcome", lines[0])
        assertEquals(2, lines.size)
        assertEquals("2026-11-18,7,100.0 x 8,100.0 x 8,HIT", lines[1])
        assertFalse(csv.contains("Bench"))
    }
}
