package com.autofit.data.mapper

import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.local.entity.WorkoutWithPerformances
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryMappersTest {

    private val bench = MasterExerciseEntity(
        id = 1, name = "Barbell Bench Press", primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true
    )
    private val pushUp = MasterExerciseEntity(
        id = 2, name = "Push-Up", primaryMuscleGroup = "Chest", equipmentType = "Bodyweight", isCompound = true
    )
    private val masters = listOf(bench, pushUp).associateBy { it.id }

    private fun perf(id: Long, exerciseId: Long, set: Int, kg: Float, reps: Int, t: Long) = ExercisePerformanceEntity(
        id = id, workoutLogId = 7, exerciseId = exerciseId, setNumber = set, weightKg = kg, reps = reps,
        rirAchieved = 2f, timestampMillis = t, targetRir = 2f
    )

    @Test fun oneWorkoutTwoExercises_orderedAndResolved() {
        val log = WorkoutLogEntity(id = 7, routineDayName = "Push A", startedAtMillis = 0L, completedAtMillis = 3_000_000L)
        // Stored out of order on purpose: sets 2 then 1 of bench, push-ups logged after the bench sets.
        val rows = listOf(
            perf(1, 1, 2, 82.5f, 8, 200),
            perf(2, 1, 1, 80f, 8, 100),
            perf(3, 2, 1, 0f, 20, 300)
        )
        val w = WorkoutWithPerformances(log, rows).toCompletedWorkout(masters)!!

        assertEquals(7L, w.id)
        assertEquals("Push A", w.dayName)
        assertEquals(50, w.durationMinutes) // 3,000,000 ms
        assertEquals(listOf("Barbell Bench Press", "Push-Up"), w.exercises.map { it.name }) // first-logged order
        assertEquals(listOf(1, 2), w.exercises[0].sets.map { it.setNumber }) // ordered by set number
        assertFalse(w.exercises[0].isBodyweight)
        assertTrue(w.exercises[1].isBodyweight)
        assertNull(w.readiness)
        assertEquals(3, w.totalSets)
    }

    @Test fun notCompletedOrEmpty_isNull() {
        val open = WorkoutLogEntity(id = 7, routineDayName = "X", startedAtMillis = 0L, completedAtMillis = null)
        assertNull(WorkoutWithPerformances(open, listOf(perf(1, 1, 1, 50f, 5, 1))).toCompletedWorkout(masters))
        val done = open.copy(completedAtMillis = 1000L)
        assertNull(WorkoutWithPerformances(done, emptyList()).toCompletedWorkout(masters))
    }

    @Test fun unknownExercise_getsAPlaceholderName() {
        val log = WorkoutLogEntity(id = 7, routineDayName = "X", startedAtMillis = 0L, completedAtMillis = 1000L)
        val w = WorkoutWithPerformances(log, listOf(perf(1, 99, 1, 50f, 5, 1))).toCompletedWorkout(masters)!!
        assertEquals("Unknown Exercise", w.exercises.single().name)
    }
}
