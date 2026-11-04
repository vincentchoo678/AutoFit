package com.autofit.domain.routine

import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class RoutineReorderTest {
    private fun ex(name: String) = RoutineExercise(name, 3, 8, 12, 2f)
    private val routine = GeneratedRoutine("R", listOf(RoutineDay("D", listOf(ex("A"), ex("B"), ex("C")))))
    private fun names(r: GeneratedRoutine) = r.days[0].exercises.map { it.exerciseName }

    @Test fun moveExerciseTo_normal() = assertEquals(listOf("B", "C", "A"), names(routine.moveExerciseTo(0, 0, 2)))
    @Test fun moveExerciseTo_backward() = assertEquals(listOf("C", "A", "B"), names(routine.moveExerciseTo(0, 2, 0)))

    @Test fun moveExerciseTo_outOfRangeIsNoOp() {
        assertEquals(names(routine), names(routine.moveExerciseTo(0, 0, 3)))
        assertEquals(names(routine), names(routine.moveExerciseTo(0, -1, 1)))
        assertEquals(names(routine), names(routine.moveExerciseTo(5, 0, 1)))
    }

    @Test fun moveExerciseTo_doesNotMutateInput() {
        val before = routine.days[0].exercises
        routine.moveExerciseTo(0, 0, 2)
        assertSame(before, routine.days[0].exercises)
        assertEquals(listOf("A", "B", "C"), names(routine))
    }

    @Test fun insertExerciseAt_restoresAtOldIndex() {
        val removed = routine.removeExercise(0, 1)
        assertEquals(listOf("A", "B", "C"), names(removed.insertExerciseAt(0, 1, ex("B"))))
    }

    @Test fun insertExerciseAt_skipsDuplicateName() =
        assertEquals(listOf("A", "B", "C"), names(routine.insertExerciseAt(0, 0, ex("b"))))
}
