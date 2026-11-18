package com.autofit.data.mapper

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.RirSource
import com.autofit.domain.workout.EDIT_NEEDS_A_SET
import com.autofit.domain.workout.EditedExercise
import com.autofit.domain.workout.EditedSet
import com.autofit.domain.workout.canSaveEdit
import com.autofit.domain.workout.withContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditedWorkoutMappersTest {

    private fun s(kg: Float, reps: Int, rir: Float? = 2f, source: RirSource? = RirSource.LOGGED, target: Float? = 2f) =
        EditedSet(kg, reps, rir, source, target)

    @Test fun sets_areRenumbered_1ToN_perExercise() {
        val rows = toPerformanceEntities(7, listOf(
            EditedExercise(1, listOf(s(80f, 8), s(80f, 7), s(80f, 6))),
            EditedExercise(2, listOf(s(20f, 12)))
        ), baseMillis = 1_000)
        assertEquals(listOf(1, 2, 3), rows.filter { it.exerciseId == 1L }.map { it.setNumber })
        assertEquals(listOf(1), rows.filter { it.exerciseId == 2L }.map { it.setNumber })
        assertTrue(rows.all { it.workoutLogId == 7L })
    }

    @Test fun prescribedColumns_areKept_andANewSetHasNone() {
        val rows = toPerformanceEntities(7, listOf(
            EditedExercise(1, listOf(EditedSet(80f, 8, 2f, RirSource.LOGGED, 2f, prescribedWeightKg = 80f, prescribedReps = 8), s(80f, 7)))
        ), baseMillis = 1_000)
        assertEquals(80f, rows[0].prescribedWeightKg)
        assertEquals(8, rows[0].prescribedReps)
        assertNull(rows[1].prescribedWeightKg)
        assertNull(rows[1].prescribedReps)
    }

    @Test fun timestamps_followTheScreenOrder_fromTheOriginalBase() {
        val rows = toPerformanceEntities(7, listOf(
            EditedExercise(2, listOf(s(20f, 12))),
            EditedExercise(1, listOf(s(80f, 8), s(80f, 7)))
        ), baseMillis = 5_000)
        assertEquals(listOf(5_000L, 5_001L, 5_002L), rows.map { it.timestampMillis })
        assertEquals(listOf(2L, 1L, 1L), rows.map { it.exerciseId }) // the history mapper reads this order back
    }

    @Test fun values_andSources_areKept() {
        val row = toPerformanceEntities(7, listOf(EditedExercise(1, listOf(s(62.5f, 5, 1.5f, RirSource.IMPORTED_RPE, null)))), 0).single()
        assertEquals(62.5f, row.weightKg, 0f)
        assertEquals(5, row.reps)
        assertEquals(1.5f, row.rirAchieved)
        assertEquals("IMPORTED_RPE", row.rirSource)
        assertNull(row.targetRir)
    }

    @Test fun noRir_isStoredAsNullWithNoSource() {
        val row = toPerformanceEntities(7, listOf(EditedExercise(1, listOf(s(40f, 10, null, null)))), 0).single()
        assertNull(row.rirAchieved)
        assertNull(row.rirSource)
    }

    @Test fun cardio_isOneRow_set1_weight0_reps0() {
        val rows = toPerformanceEntities(7, listOf(EditedExercise(4, cardio = CardioResult(1_200, 5_000, CardioEffort.HARD))), 0)
        val row = rows.single()
        assertEquals(1, row.setNumber)
        assertEquals(0f, row.weightKg, 0f)
        assertEquals(0, row.reps)
        assertEquals(1_200, row.durationSec)
        assertEquals(5_000, row.distanceMeters)
        assertEquals("HARD", row.effort)
        assertNull(row.rirAchieved)
    }

    @Test fun exercisesWithNothingTicked_areDropped() {
        val rows = toPerformanceEntities(7, listOf(EditedExercise(1), EditedExercise(2, listOf(s(20f, 12)))), 0)
        assertEquals(listOf(2L), rows.map { it.exerciseId })
        assertEquals(1, withContent(listOf(EditedExercise(1), EditedExercise(2, listOf(s(1f, 1))))).size)
    }

    @Test fun validation_needsOneSetOrOneCardioLog() {
        assertFalse(canSaveEdit(emptyList()))
        assertFalse(canSaveEdit(listOf(EditedExercise(1))))
        assertTrue(canSaveEdit(listOf(EditedExercise(1, listOf(s(1f, 1))))))
        assertTrue(canSaveEdit(listOf(EditedExercise(4, cardio = CardioResult(600)))))
        assertEquals("A workout needs at least one set. To remove it, delete the workout.", EDIT_NEEDS_A_SET)
    }
}
