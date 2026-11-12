package com.autofit.domain.workout

import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RirSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BeginnerEffortSummaryTest {

    private fun tapped(name: String, n: Int, tap: EffortTap, target: Float = 2f) =
        SessionSet(name, n, 40f, 10, tap.estimatedRir, target, rirSource = RirSource.EFFORT_TAP)

    private fun untapped(name: String, n: Int, target: Float = 2f) = SessionSet(name, n, 40f, 10, null, target)

    private fun summary(vararg sets: SessionSet) = buildSessionSummary(1, "Push", 0L, 60_000L, sets.toList())

    @Test fun setsWithoutATap_areNotRir0_theyAreNoSignal() {
        assertNull(sessionRirDelta(listOf(untapped("Press", 1), untapped("Press", 2))))
        assertNull(summary(untapped("Press", 1), untapped("Press", 2)).effort)
    }

    @Test fun anEstimatedRir_countsLikeATypedRir_withTheSameThresholds() {
        assertEquals(1.0, sessionRirDelta(listOf(tapped("Press", 1, EffortTap.EASY)))!!, 1e-9)
        assertEquals(0.0, sessionRirDelta(listOf(tapped("Press", 1, EffortTap.GOOD)))!!, 1e-9)
        assertEquals(-2.0, sessionRirDelta(listOf(tapped("Press", 1, EffortTap.HARD)))!!, 1e-9)
        assertEquals(ReadinessLevel.GREEN, summary(tapped("Press", 1, EffortTap.EASY)).effort!!.level)
        assertEquals(ReadinessLevel.GREEN, summary(tapped("Press", 1, EffortTap.GOOD)).effort!!.level)
        assertEquals(ReadinessLevel.RED, summary(tapped("Press", 1, EffortTap.HARD)).effort!!.level)
    }

    @Test fun onlyTheRatedExercisesTakePartInTheEffortFigure() {
        val s = summary(tapped("Press", 1, EffortTap.GOOD), untapped("Curl", 1), untapped("Curl", 2))
        assertEquals(0f, s.effort!!.delta, 1e-6f) // Curl has no signal, so only the Good Press counts
    }

    @Test fun ratedExercises_andMostlyEffort() {
        val s = summary(
            tapped("Press", 1, EffortTap.GOOD), tapped("Press", 2, EffortTap.GOOD),
            tapped("Row", 1, EffortTap.GOOD), tapped("Curl", 1, EffortTap.HARD),
            untapped("Squat", 1), untapped("Squat", 2)
        )
        assertEquals(3, s.ratedExercises)
        assertEquals(4, s.strengthExercises)
        assertEquals(EffortTap.GOOD, s.mostlyEffort)
    }

    @Test fun nothingRated_meansNoCaption() {
        val s = summary(untapped("Press", 1))
        assertEquals(0, s.ratedExercises)
        assertNull(s.mostlyEffort)
    }

    @Test fun cardioIsNeverRated_andNeverCounted() {
        val bike = SessionSet("Bike", 1, 0f, 0, null, 3f, cardio = CardioResult(1200))
        val s = summary(tapped("Press", 1, EffortTap.EASY), bike)
        assertEquals(1, s.ratedExercises)
        assertEquals(1, s.strengthExercises)
    }

    @Test fun typedRirSessions_stayExactlyAsBefore() {
        val s = summary(SessionSet("Press", 1, 80f, 5, 1f, 2f, rirSource = RirSource.LOGGED), SessionSet("Press", 2, 80f, 5, 2f, 2f))
        assertEquals(-0.5f, s.effort!!.delta, 1e-6f)
        assertEquals(0, s.ratedExercises) // typed RIR is not an effort tap
    }
}
