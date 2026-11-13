package com.autofit.data.mapper

import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.overload.prescribeBodyweightReps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Imported workouts have no RIR and no target RIR: they must read as history, never as effort evidence. */
class ImportedWorkoutMappersTest {

    private val bench = MasterExerciseEntity(id = 1, name = "Barbell Bench Press", primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true)

    private fun workout(id: Long, start: Long, imported: Boolean, vararg sets: Triple<Float, Int, Float?>) = WorkoutWithPerformances(
        WorkoutLogEntity(
            id = id, routineDayName = "Push", startedAtMillis = start, completedAtMillis = start + 3_600_000,
            importSource = if (imported) "STRONG_CSV" else null, importBatchId = if (imported) "b1" else null
        ),
        sets.mapIndexed { i, (kg, reps, rir) ->
            ExercisePerformanceEntity(id * 10 + i, id, 1, i + 1, kg, reps, rir, start + i * 1000L, targetRir = null)
        }
    )

    @Test fun importedWorkout_isFlagged_andItsUnknownRirStaysNull() {
        val w = workout(1, 1_000_000, true, Triple(60f, 8, null), Triple(60f, 7, 2f)).toCompletedWorkout(mapOf(1L to bench))!!
        assertTrue(w.isImported)
        assertNull(w.exercises.single().sets[0].rir) // not 0
        assertEquals(2f, w.exercises.single().sets[1].rir)
        assertFalse(workout(2, 2_000_000, false, Triple(60f, 8, 2f)).toCompletedWorkout(mapOf(1L to bench))!!.isImported)
    }

    @Test fun importedHistory_producesPersonalRecords() {
        val a = workout(1, 1_000_000, true, Triple(60f, 8, null)).toCompletedWorkout(mapOf(1L to bench))!!
        val b = workout(2, 9_000_000, true, Triple(70f, 8, null)).toCompletedWorkout(mapOf(1L to bench))!!
        val prs = detectPersonalRecords(listOf(a, b))
        assertEquals(1, prs.size)
        assertEquals(2L, prs.single().workoutId)
    }

    @Test fun importedSets_haveNoEffortEvidence_inTheSessionSummary() {
        val summary = workout(1, 1_000_000, true, Triple(60f, 8, null), Triple(60f, 8, null)).toSessionSummary(mapOf(1L to "Barbell Bench Press"))!!
        assertNull(summary.effort) // no target RIR and no RIR: no readiness RIR signal
        assertEquals(2, summary.totalSets)
    }

    @Test fun lastPerformance_withoutRir_countsAsOnTarget_notAHardSession() {
        val set = ExercisePerformanceEntity(1, 1, 1, 1, 80f, 8, rirAchieved = null, timestampMillis = 1L)
        val log = set.toPerformanceLog("Barbell Bench Press", targetRir = 2f, experienceLevel = ExperienceLevel.CONSISTENT, consecutiveRedFlags = 0)
        assertEquals(2f, log.lastRirAchieved, 0f) // on target, so progression continues from the real weight
        assertEquals(80f, log.lastWeightKg, 0f)
    }

    @Test fun bodyweightProgression_treatsMissingRirAsOnTarget() {
        val unknown = prescribeBodyweightReps(listOf(PreviousSet(1, 0f, 10, null)), 8, 15, 2f, ReadinessLevel.YELLOW, 0)!!
        val onTarget = prescribeBodyweightReps(listOf(PreviousSet(1, 0f, 10, 2f)), 8, 15, 2f, ReadinessLevel.YELLOW, 0)!!
        assertEquals(onTarget.recommendedReps, unknown.recommendedReps)
        val hard = prescribeBodyweightReps(listOf(PreviousSet(1, 0f, 10, 0f)), 8, 15, 2f, ReadinessLevel.YELLOW, 0)!!
        assertTrue(unknown.recommendedReps > hard.recommendedReps) // RIR 0 would have held, unknown must not
    }

    @Test fun aiPayloadSummary_keepsSetsWithoutRir_withTheRirLeftNull() {
        // history-routine part B: an imported set has no RIR, but the exercise still tells the AI what the user does.
        // The payload builder then leaves avgRir out for an exercise with no RIR at all (see RoutinePayloadHistoryTest).
        val summary = workout(1, 1_000_000, true, Triple(60f, 8, null), Triple(60f, 7, 2f)).toSummary(mapOf(1L to "Barbell Bench Press"))
        assertEquals(2, summary.sets.size)
        assertEquals(null, summary.sets[0].rirAchieved)
        assertEquals(2f, summary.sets[1].rirAchieved!!, 0f)
    }
}
