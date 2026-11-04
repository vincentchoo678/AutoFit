package com.autofit.presentation.history

import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.PrKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class ProgressMathTest {

    private fun session(workoutId: Long, day: Long, bodyweight: Boolean, vararg sets: LoggedSet) = ExerciseSession(
        workoutId, Instant.EPOCH.plusSeconds(day * 86_400), CompletedExercise(1, "X", bodyweight, sets.toList())
    )

    private fun set(n: Int, kg: Float, reps: Int) = LoggedSet(n, kg, reps, 2f)

    @Test fun metrics_weightedHasTwo_unloadedBodyweightOnlyReps() {
        val weighted = listOf(session(1, 0, false, set(1, 100f, 5)))
        assertEquals(listOf(ProgressMetric.EST_1RM, ProgressMetric.TOP_WEIGHT), availableMetrics(weighted))
        val bw = listOf(session(1, 0, true, set(1, 0f, 20)))
        assertEquals(listOf(ProgressMetric.REPS), availableMetrics(bw))
        // Bodyweight that once carried added load behaves like a weighted exercise.
        val loaded = bw + session(2, 7, true, set(1, 5f, 10))
        assertEquals(2, availableMetrics(loaded).size)
    }

    @Test fun metricValues() {
        val s = session(1, 0, false, set(1, 100f, 10), set(2, 110f, 3))
        assertEquals(133.3, metricValue(s, ProgressMetric.EST_1RM)!!, 0.1) // best set by e1RM is 100 x 10 = 133.3 vs 110 x 3 = 121
        assertEquals(110.0, metricValue(s, ProgressMetric.TOP_WEIGHT)!!, 1e-9)
        assertEquals(20.0, metricValue(session(1, 0, true, set(1, 0f, 20)), ProgressMetric.REPS)!!, 1e-9)
    }

    @Test fun points_flagPrSessionsAndSkipUnscorable() {
        val sessions = listOf(
            session(1, 0, false, set(1, 100f, 5)),
            session(2, 7, false, set(1, 105f, 5)),
            session(3, 14, false, set(1, 40f, 20)) // reps above the e1RM limit: no e1RM point
        )
        val prs = exercisePrs(sessions)
        assertEquals(setOf(PrKey(2, 1, 1)), prs)
        val points = progressPoints(sessions, ProgressMetric.EST_1RM, prs)
        assertEquals(2, points.size)
        assertEquals(listOf(false, true), points.map { it.isPr })
    }

    @Test fun bestChangeAndFormatting() {
        val points = listOf(
            ProgressPoint(1, Instant.EPOCH, 100.0, false),
            ProgressPoint(2, Instant.EPOCH, 108.0, true)
        )
        assertEquals(108.0, bestOf(points)!!, 1e-9)
        assertEquals("+8.0%", changeText(points))
        assertNull(changeText(points.take(1)))
        assertEquals("102.4 kg e1RM", formatMetricValue(102.4, ProgressMetric.EST_1RM))
        assertEquals("25 reps", formatMetricValue(25.0, ProgressMetric.REPS))
        assertTrue(chartDescription(points, ProgressMetric.EST_1RM).contains("+8.0%"))
        assertEquals("Not enough data for a trend.", chartDescription(points.take(1), ProgressMetric.EST_1RM))
    }

    // ---- calendar helpers ----

    @Test fun calendarMonths_fromFirstWorkoutToCurrent() {
        val months = calendarMonths(setOf(LocalDate.of(2026, 9, 14), LocalDate.of(2026, 11, 3)), LocalDate.of(2026, 11, 4))
        assertEquals(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11)), months)
        assertEquals(listOf(YearMonth.of(2026, 11)), calendarMonths(emptySet(), LocalDate.of(2026, 11, 4)))
    }

    @Test fun leadingBlanks_mondayFirst() {
        assertEquals(6, leadingBlanks(YearMonth.of(2026, 11))) // 1 Nov 2026 is a Sunday
        assertEquals(0, leadingBlanks(YearMonth.of(2026, 6)))  // 1 Jun 2026 is a Monday
    }
}
