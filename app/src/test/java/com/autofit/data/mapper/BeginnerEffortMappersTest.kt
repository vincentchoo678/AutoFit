package com.autofit.data.mapper

import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.model.EffortTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Beginner sets store a null RIR until a tap: the mappers must keep that "no signal" and never invent a 0. */
class BeginnerEffortMappersTest {

    private fun perf(id: Long, set: Int, rir: Float?, source: String?, exercise: Long = 1) = ExercisePerformanceEntity(
        id = id, workoutLogId = 1, exerciseId = exercise, setNumber = set, weightKg = 40f, reps = 10,
        rirAchieved = rir, timestampMillis = id, targetRir = 2f, rirSource = source
    )

    private fun workout(vararg p: ExercisePerformanceEntity) =
        WorkoutWithPerformances(WorkoutLogEntity(id = 1, routineDayName = "Push", startedAtMillis = 0, completedAtMillis = 60_000), p.toList())

    private val names = mapOf(1L to "Press", 2L to "Curl")

    @Test fun sessionSummary_keepsNullRirNull_soAnUnratedSessionHasNoEffort() {
        val s = workout(perf(1, 1, null, null), perf(2, 2, null, null)).toSessionSummary(names)!!
        assertNull(s.effort)
        assertEquals(0, s.ratedExercises)
    }

    @Test fun sessionSummary_readsTheTapSource() {
        val s = workout(
            perf(1, 1, 2f, "EFFORT_TAP"), perf(2, 2, 2f, "EFFORT_TAP"), perf(3, 1, null, null, exercise = 2)
        ).toSessionSummary(names)!!
        assertEquals(1, s.ratedExercises)
        assertEquals(2, s.strengthExercises)
        assertEquals(EffortTap.GOOD, s.mostlyEffort)
        assertEquals(0f, s.effort!!.delta, 1e-6f)
    }

    @Test fun aiPayloadPath_keepsSetsWithoutRir_withTheRirNull_soNoTapIsNeverCountedAsZero() {
        // history-routine part B: the unrated set now reaches the payload (so the exercise is known to the AI), but its
        // RIR stays null and is left out of avgRir; it is never turned into 0 ("very hard").
        val summary = workout(perf(1, 1, null, null), perf(2, 2, 2f, "EFFORT_TAP")).toSummary(names)
        assertEquals(listOf(1, 2), summary.sets.map { it.setNumber })
        assertEquals(listOf(null, 2f), summary.sets.map { it.rirAchieved })
    }
}
