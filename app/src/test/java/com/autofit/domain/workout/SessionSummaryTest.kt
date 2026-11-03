package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionSummaryTest {

    private fun set(
        name: String,
        weight: Float,
        reps: Int,
        rir: Float = 2f,
        target: Float? = 2f,
        setNumber: Int = 1
    ) = SessionSet(name, setNumber, weight, reps, rir, target)

    private fun summarise(vararg sets: SessionSet, started: Long = 0L, completed: Long = 60_000L) =
        buildSessionSummary(1L, "Push", started, completed, sets.toList())

    // ---- classifyRirDelta ----

    @Test fun `positive and zero delta are green`() {
        assertEquals(ReadinessLevel.GREEN, classifyRirDelta(1f))
        assertEquals(ReadinessLevel.GREEN, classifyRirDelta(0f))
    }

    @Test fun `small negative and exactly the fatigue delta are yellow`() {
        assertEquals(ReadinessLevel.YELLOW, classifyRirDelta(-0.5f))
        assertEquals(ReadinessLevel.YELLOW, classifyRirDelta(AutoFitConstants.RIR_FATIGUE_DELTA))
    }

    @Test fun `below the fatigue delta is red`() {
        assertEquals(ReadinessLevel.RED, classifyRirDelta(-1.01f))
    }

    // ---- roundToHalfRir ----

    @Test fun `rounds to the nearest half`() {
        assertEquals(1.5f, roundToHalfRir(1.74f), 0f)
        assertEquals(2.0f, roundToHalfRir(1.75f), 0f)
    }

    @Test fun `clamps to the stepper range`() {
        assertEquals(5.0f, roundToHalfRir(6.0f), 0f)
        assertEquals(0.0f, roundToHalfRir(-1.0f), 0f)
    }

    // ---- buildSessionSummary ----

    @Test fun `totals and volume are summed`() {
        val s = summarise(
            set("Bench", 100f, 5, setNumber = 1),
            set("Bench", 100f, 4, setNumber = 2),
            set("Row", 50f, 10, setNumber = 1)
        )
        assertEquals(3, s.totalSets)
        assertEquals(500f + 400f + 500f, s.totalVolumeKg, 0.001f)
        assertEquals(900f, s.exercises[0].volumeKg, 0.001f)
        assertEquals(2, s.exercises[0].setCount)
    }

    @Test fun `best set is heaviest and ties go to more reps`() {
        val s = summarise(
            set("Bench", 100f, 5),
            set("Bench", 100f, 8),
            set("Bench", 90f, 12)
        )
        assertEquals(BestSet(100f, 8), s.exercises[0].bestSet)
    }

    @Test fun `exercises keep first logged order`() {
        val s = summarise(
            set("Squat", 100f, 5),
            set("Bench", 80f, 5),
            set("Squat", 100f, 5),
            set("Row", 60f, 5)
        )
        assertEquals(listOf("Squat", "Bench", "Row"), s.exercises.map { it.exerciseName })
    }

    @Test fun `duration is whole seconds floored at zero`() {
        assertEquals(90L, summarise(set("A", 1f, 1), started = 0L, completed = 90_999L).durationSeconds)
        assertEquals(0L, summarise(set("A", 1f, 1), started = 5_000L, completed = 1_000L).durationSeconds)
    }

    @Test fun `effort is null when no set has a target`() {
        val s = summarise(set("A", 10f, 5, target = null), set("A", 10f, 5, target = null))
        assertNull(s.effort)
    }

    @Test fun `effort uses only sets that have a target`() {
        val s = summarise(
            set("A", 10f, 5, rir = 0f, target = null), // ignored: no target
            set("A", 10f, 5, rir = 1f, target = 2f),
            set("A", 10f, 5, rir = 2f, target = 3f)
        )
        val effort = s.effort ?: error("expected effort for targeted sets")
        assertEquals(2.5f, effort.avgTargetRir, 0.001f)
        assertEquals(1.5f, effort.avgAchievedRir, 0.001f)
        assertEquals(-1.0f, effort.delta, 0.001f)
        assertEquals(ReadinessLevel.YELLOW, effort.level)
    }

    @Test fun `bodyweight set adds no volume`() {
        val s = summarise(set("Pull-up", 0f, 10), set("Row", 50f, 10))
        assertEquals(500f, s.totalVolumeKg, 0.001f)
        assertEquals(0f, s.exercises[0].volumeKg, 0.001f)
        assertEquals(2, s.totalSets)
    }
}
