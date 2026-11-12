package com.autofit.domain.history

import com.autofit.domain.dashboard.bestImprover
import com.autofit.domain.dashboard.cardioMinutesThisWeek
import com.autofit.domain.dashboard.plannedWeeklyCardioMinutes
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.workout.SessionSet
import com.autofit.domain.workout.buildSessionSummary
import com.autofit.domain.workout.sessionRirDelta
import com.autofit.presentation.history.ProgressMetric
import com.autofit.presentation.history.availableMetrics
import com.autofit.presentation.history.formatMetricValue
import com.autofit.presentation.history.formatSetText
import com.autofit.presentation.history.metricValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Cardio must never reach volume, PRs, e1RM, "improver", RIR delta or the set counts. */
class CardioExclusionTest {

    private val zone = ZoneId.of("UTC")

    private fun cardioSet(sec: Int = 1200, meters: Int? = null, effort: CardioEffort? = CardioEffort.EASY) =
        LoggedSet(1, 0f, 0, 0f, durationSec = sec, distanceMeters = meters, effort = effort)

    private fun cardio(id: Long = 10, sec: Int = 1200) = CompletedExercise(id, "Stationary Bike", false, listOf(cardioSet(sec)), isCardio = true)
    private val bench = CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, 100f, 5, 2f), LoggedSet(2, 100f, 5, 2f)))

    private fun workout(id: Long, day: String, vararg ex: CompletedExercise, start: String = "2026-11-09T10:00:00Z") = CompletedWorkout(
        id, day, Instant.parse(start), Instant.parse(start).plusSeconds(3600), 60, ex.toList()
    )

    @Test fun cardio_hasNoBestSet_andNoScore() {
        assertNull(bestSet(cardio()))
        assertNull(setScore(cardio(), cardioSet()))
    }

    @Test fun cardio_isNeverAPersonalRecord_evenWhenItGetsLonger() {
        val a = workout(1, "A", cardio(sec = 600), start = "2026-11-02T10:00:00Z")
        val b = workout(2, "A", cardio(sec = 3000), start = "2026-11-09T10:00:00Z")
        assertTrue(detectPersonalRecords(listOf(a, b)).isEmpty())
    }

    @Test fun cardio_isNeverTheBestImprover() {
        val now = Instant.parse("2026-11-12T10:00:00Z")
        val a = workout(1, "A", cardio(sec = 600), start = "2026-11-02T10:00:00Z")
        val b = workout(2, "A", cardio(sec = 3000), start = "2026-11-09T10:00:00Z")
        assertNull(bestImprover(listOf(a, b), now))
    }

    @Test fun workoutTotals_ignoreCardio() {
        val w = workout(1, "A", bench, cardio())
        assertEquals(2, w.totalSets)
        assertEquals(1000.0, w.volumeKg, 0.0)
        assertEquals(20, w.cardioMinutes)
    }

    @Test fun sessionSummary_cardioRowIsShown_butNotCounted() {
        val sets = listOf(
            SessionSet("Barbell Bench Press", 1, 100f, 5, 1f, 2f),
            SessionSet("Barbell Bench Press", 2, 100f, 5, 1f, 2f),
            // A cardio row with a bogus RIR / target must not move any figure.
            SessionSet("Stationary Bike", 1, 0f, 0, 0f, 3f, cardio = CardioResult(1200, 3500, CardioEffort.EASY))
        )
        val s = buildSessionSummary(1, "Push", 0, 60_000, sets)
        assertEquals(2, s.totalSets)
        assertEquals(1000f, s.totalVolumeKg, 0f)
        assertEquals(2, s.exercises.size)
        val bike = s.exercises.single { it.exerciseName == "Stationary Bike" }
        assertEquals(CardioResult(1200, 3500, CardioEffort.EASY), bike.cardio)
        assertEquals(0f, bike.volumeKg, 0f)
        // Effort uses the strength sets only: achieved 1 vs target 2 = -1.
        assertEquals(-1f, s.effort!!.delta, 0f)
        assertEquals(2f, s.effort!!.avgTargetRir, 0f)
    }

    @Test fun sessionRirDelta_ignoresCardioRows() {
        val strength = listOf(SessionSet("Squat", 1, 100f, 5, 2f, 2f))
        val withCardio = strength + SessionSet("Bike", 1, 0f, 0, 0f, 3f, cardio = CardioResult(600))
        assertEquals(sessionRirDelta(strength), sessionRirDelta(withCardio))
        // Only a cardio row: nothing to average.
        assertNull(sessionRirDelta(listOf(SessionSet("Bike", 1, 0f, 0, 0f, 3f, cardio = CardioResult(600)))))
    }

    @Test fun cardioMinutesThisWeek_countsOnlyThisWeek() {
        val today = LocalDate.of(2026, 11, 11) // Wednesday; the week starts Monday 9 Nov
        val thisWeek = workout(1, "A", bench, cardio(sec = 1200), start = "2026-11-09T10:00:00Z")
        val lastWeek = workout(2, "A", bench, cardio(sec = 3000), start = "2026-11-02T10:00:00Z")
        assertEquals(20, cardioMinutesThisWeek(listOf(thisWeek, lastWeek), today, zone))
    }

    @Test fun plannedWeeklyCardio_sumsTheActiveRoutine_andIsZeroWithoutCardio() {
        val bike = RoutineExercise("Stationary Bike", 1, 0, 0, 0f, TrackingType.CARDIO, 20, CardioEffort.EASY)
        val walk = RoutineExercise("Walking", 1, 0, 0, 0f, TrackingType.CARDIO, 30, CardioEffort.EASY)
        val squat = RoutineExercise("Squat", 3, 5, 8, 2f)
        val routine = GeneratedRoutine("R", listOf(RoutineDay("A", listOf(squat, bike)), RoutineDay("B", listOf(squat, walk))))
        assertEquals(50, plannedWeeklyCardioMinutes(routine))
        assertEquals(0, plannedWeeklyCardioMinutes(GeneratedRoutine("R", listOf(RoutineDay("A", listOf(squat))))))
        assertEquals(0, plannedWeeklyCardioMinutes(null))
    }

    @Test fun progress_cardioUsesMinutesOnly() {
        val sessions = listOf(
            ExerciseSession(1, Instant.parse("2026-11-02T10:00:00Z"), cardio(sec = 1200)),
            ExerciseSession(2, Instant.parse("2026-11-09T10:00:00Z"), cardio(sec = 1320))
        )
        assertEquals(listOf(ProgressMetric.MINUTES), availableMetrics(sessions))
        assertEquals(22.0, metricValue(sessions[1], ProgressMetric.MINUTES)!!, 0.0)
        assertEquals("22 min", formatMetricValue(22.0, ProgressMetric.MINUTES))
    }

    @Test fun historyText_isMinutesAndEffort() {
        assertEquals("20 min, easy", formatSetText(cardio(), cardioSet()))
        assertEquals("20 min, easy, 3.5 km", formatSetText(cardio(), cardioSet(meters = 3500)))
        assertEquals("20 min", formatSetText(cardio(), cardioSet(effort = null)))
        assertNotNull(formatSetText(bench, bench.sets.first()))
    }
}
