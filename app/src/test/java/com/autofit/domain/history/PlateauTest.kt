package com.autofit.domain.history

import com.autofit.domain.dashboard.Insight
import com.autofit.domain.dashboard.buildInsights
import com.autofit.domain.dashboard.stalledExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class PlateauTest {

    private val now = Instant.parse("2026-11-18T12:00:00Z")

    // ---- detectPlateau (scores oldest to newest) ----

    @Test fun rising_isNull() {
        assertNull(detectPlateau(listOf(100.0, 102.0, 104.0, 106.0, 108.0, 110.0)))
    }

    @Test fun flatFourAfterTwoRising_isPlateau() {
        val p = detectPlateau(listOf(100.0, 105.0, 105.0, 105.0, 105.0, 105.0))
        assertNotNull(p)
        assertEquals(4, p!!.flatSessions)
        assertEquals(105.0, p.recentBest, 0.0)
        assertEquals(105.0, p.earlierBest, 0.0)
    }

    @Test fun exactlyOnePercentGain_isNotAPlateau() {
        assertNull(detectPlateau(listOf(90.0, 100.0, 101.0, 101.0, 101.0, 101.0)))
    }

    @Test fun justUnderOnePercent_isAPlateau() {
        assertNotNull(detectPlateau(listOf(90.0, 100.0, 100.9, 100.9, 100.9, 100.9)))
    }

    @Test fun fiveSessionsOnly_isNull() {
        assertNull(detectPlateau(listOf(100.0, 105.0, 105.0, 105.0, 105.0)))
    }

    @Test fun oneGoodSessionInTheLastFour_isProgress() {
        assertNull(detectPlateau(listOf(100.0, 105.0, 105.0, 105.0, 110.0, 105.0)))
    }

    @Test fun lowSessionInsideTheWindow_stillAPlateau() {
        // Best-of-four tolerates one poor (e.g. deload) session among the last four.
        assertNotNull(detectPlateau(listOf(100.0, 105.0, 105.0, 80.0, 105.0, 105.0)))
    }

    // ---- detectExercisePlateau (sessions) ----

    private fun session(daysAgo: Long, kg: Float, reps: Int = 1, bodyweight: Boolean = false, cardio: Boolean = false, id: Long = 1) =
        ExerciseSession(
            workoutId = daysAgo, finishedAt = now.minus(daysAgo, ChronoUnit.DAYS),
            exercise = CompletedExercise(id, "Bench Press", bodyweight, listOf(LoggedSet(1, kg, reps, null)), isCardio = cardio)
        )

    private fun flatHistory(id: Long = 1, newestDaysAgo: Long = 2) = listOf(
        session(newestDaysAgo + 15, 90f, id = id), session(newestDaysAgo + 12, 100f, id = id),
        session(newestDaysAgo + 9, 100f, id = id), session(newestDaysAgo + 6, 100f, id = id),
        session(newestDaysAgo + 3, 100f, id = id), session(newestDaysAgo, 100f, id = id)
    )

    @Test fun sessions_flat_isPlateau_inAnyOrder() {
        assertNotNull(detectExercisePlateau(flatHistory(), now))
        assertNotNull(detectExercisePlateau(flatHistory().reversed(), now))
    }

    @Test fun sessions_breakLongerThanLayoffHold_isNotAStall() {
        assertNotNull(detectExercisePlateau(flatHistory(newestDaysAgo = 14), now))
        assertNull(detectExercisePlateau(flatHistory(newestDaysAgo = 15), now))
    }

    @Test fun sessions_olderThanLookback_areIgnored() {
        // Six sessions, but two are older than 120 days: four remain, below the minimum history.
        val h = listOf(session(200, 90f), session(150, 100f), session(30, 100f), session(20, 100f), session(10, 100f), session(2, 100f))
        assertNull(detectExercisePlateau(h, now))
    }

    @Test fun sessions_bodyweightReps_useReps() {
        fun bw(daysAgo: Long, reps: Int) = session(daysAgo, 0f, reps, bodyweight = true)
        val flat = listOf(bw(20, 8), bw(17, 10), bw(14, 10), bw(11, 10), bw(8, 10), bw(5, 10))
        assertEquals(10.0, detectExercisePlateau(flat, now)!!.recentBest, 0.0)
        val rising = listOf(bw(20, 8), bw(17, 9), bw(14, 10), bw(11, 11), bw(8, 12), bw(5, 13))
        assertNull(detectExercisePlateau(rising, now))
    }

    @Test fun sessions_withoutAScore_areSkipped() {
        // A 20-rep weighted set has no e1RM: those sessions are not scored sessions.
        val unscored = listOf(session(1, 50f, reps = 20), session(2, 50f, reps = 20))
        assertNotNull(detectExercisePlateau(flatHistory(newestDaysAgo = 4) + unscored, now))
        assertNull(detectExercisePlateau(flatHistory(newestDaysAgo = 4).drop(1) + unscored, now))
    }

    @Test fun sessions_cardio_isNeverAPlateau() {
        val h = flatHistory().map { it.copy(exercise = it.exercise.copy(isCardio = true)) }
        assertNull(detectExercisePlateau(h, now))
    }

    // ---- snooze ----

    @Test fun snooze_hiddenFor28Days_thenBack() {
        val day = LocalDate.of(2026, 11, 1)
        assertFalse(isPlateauSnoozed(null, day))
        assertTrue(isPlateauSnoozed(day, day))
        assertTrue(isPlateauSnoozed(day, day.plusDays(27)))
        assertFalse(isPlateauSnoozed(day, day.plusDays(28)))
    }

    // ---- Today insight ----

    private fun workouts(history: List<ExerciseSession>) = history.map {
        CompletedWorkout(it.workoutId, "Push", it.finishedAt, it.finishedAt, 45, listOf(it.exercise))
    }

    private val today = LocalDate.of(2026, 11, 18)

    @Test fun stalledExercise_namesTheStalledOne() {
        val s = stalledExercise(workouts(flatHistory()), now, today)
        assertEquals("Bench Press", s!!.exerciseName)
        assertEquals(4, s.sessions)
        assertNull(stalledExercise(emptyList(), now, today))
    }

    @Test fun stalledExercise_skipsASnoozedExercise_untilTheSnoozeEnds() {
        val all = workouts(flatHistory(id = 1)) + workouts(flatHistory(id = 2).map { s -> s.copy(workoutId = s.workoutId + 1000, exercise = s.exercise.copy(name = "Squat")) })
        // Both stall: the tie goes to the more recent one, then snoozing it hands the line to the other.
        assertNotNull(stalledExercise(all, now, today))
        val onlyBench = stalledExercise(all, now, today, mapOf(2L to today.minusDays(27)))
        assertEquals("Bench Press", onlyBench!!.exerciseName)
        // Everything snoozed: no line. Day 28 the snooze is over and the line is back.
        assertNull(stalledExercise(all, now, today, mapOf(1L to today.minusDays(3), 2L to today.minusDays(27))))
        assertNotNull(stalledExercise(all, now, today, mapOf(1L to today.minusDays(3), 2L to today.minusDays(28))))
    }

    @Test fun insights_stalledSitsAfterGoalAndImprover_beforeStreak_maxTwo() {
        val stalled = stalledExercise(workouts(flatHistory()), now, today)
        assertEquals(listOf(Insight.Stalled("Bench Press", 4)), buildInsights(false, 1, 4, null, 0, null, stalled))
        assertEquals(
            listOf(Insight.Stalled("Bench Press", 4), Insight.Streak(3)),
            buildInsights(false, 1, 4, null, 3, 9, stalled)
        )
        assertEquals(
            listOf(Insight.WeeklyGoal(4, 4), Insight.Stalled("Bench Press", 4)),
            buildInsights(false, 4, 4, null, 3, 9, stalled)
        )
        assertEquals(
            listOf(Insight.DeloadDue, Insight.WeeklyGoal(4, 4)),
            buildInsights(true, 4, 4, null, 3, 9, stalled)
        )
    }

    /**
     * Probe for the report: how many exercises show the note on a history shaped like an imported one
     * (synthetic dates; the real database is never read).
     */
    @Test fun probe_importedStyleHistory_countsExercisesShowingTheNote() {
        val sessions = listOf(
            flatHistory(1), flatHistory(2), // stalled
            (0 until 6).map { i -> session(40L - i * 7, 100f + i * 5, id = 3) }, // rising
            flatHistory(4, newestDaysAgo = 40), // a break, not a stall
            flatHistory(5).take(4) // too little history
        ).flatten()
        val showing = sessions.groupBy { it.exercise.exerciseId }.count { detectExercisePlateau(it.value, now) != null }
        println("PROBE plateau note would show on $showing of 5 synthetic exercises")
        assertEquals(2, showing)
    }
}
