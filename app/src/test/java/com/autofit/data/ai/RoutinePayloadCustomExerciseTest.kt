package com.autofit.data.ai

import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.LoggedSetSummary
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private class FakeLibrary(private val all: List<MasterExercise>) : MasterExerciseRepository {
    override suspend fun getAll() = all
    override suspend fun getById(id: Long) = all.firstOrNull { it.id == id }
    override suspend fun existsByName(name: String) = all.any { it.name.equals(name, true) }
    override suspend fun findByName(name: String) = all.firstOrNull { it.name.equals(name, true) }
    override suspend fun getByMuscleGroup(muscleGroup: String) = all.filter { it.primaryMuscleGroup == muscleGroup }
    override fun observeAll(): Flow<List<MasterExercise>> = flowOf(all)
    override suspend fun insertCustom(exercise: MasterExercise): Long = throw NotImplementedError()
    override suspend fun updateCustom(id: Long, muscleGroup: String, equipmentType: String, required: Set<Equipment>, isCompound: Boolean) = Unit
    override suspend fun deleteCustom(id: Long) = Unit
    override suspend fun countLoggedSets(exerciseId: Long) = 0
    override suspend fun countLoggedWorkouts(exerciseId: Long) = 0
}

private class FakeRecentWorkouts(private val recent: List<CompletedWorkoutSummary>) : WorkoutRepository {
    override suspend fun getRecentCompletedWorkouts(limit: Int) = recent.take(limit)
    override suspend fun getCompletedSessionsSince(sinceMillis: Long): List<com.autofit.domain.model.HistorySession> = emptyList()
    override suspend fun startWorkout(routineDayName: String, routineId: Long?) = throw NotImplementedError()
    override suspend fun getUnfinishedWorkout(): UnfinishedWorkout? = throw NotImplementedError()
    override suspend fun getLoggedSets(workoutId: Long): List<LoggedSetRecord> = throw NotImplementedError()
    override suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long) = throw NotImplementedError()
    override suspend fun completeWorkout(workoutId: Long) = throw NotImplementedError()
    override suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long) = throw NotImplementedError()
    override suspend fun logSet(workoutId: Long, exerciseId: Long, setNumber: Int, weightKg: Float, reps: Int, rirAchieved: Float?, targetRir: Float, rirSource: com.autofit.domain.model.RirSource?, prescribedWeightKg: Float?, prescribedReps: Int?) = throw NotImplementedError()
    override suspend fun setExerciseEffort(workoutId: Long, exerciseId: Long, tap: com.autofit.domain.model.EffortTap?) = Unit
    override suspend fun getPreviousSessionSetsBefore(exerciseId: Long, excludeWorkoutId: Long, beforeMillis: Long): List<com.autofit.domain.model.PreviousSet> = emptyList()
    override suspend fun replaceWorkout(workoutId: Long, exercises: List<com.autofit.domain.workout.EditedExercise>, times: com.autofit.domain.workout.WorkoutTimes?) = Unit
    override suspend fun logCardio(workoutId: Long, exerciseId: Long, result: com.autofit.domain.model.CardioResult) = Unit
    override suspend fun getLastCardioResult(exerciseId: Long): com.autofit.domain.model.CardioResult? = null
    override suspend fun removeExerciseFromWorkout(workoutId: Long, exerciseId: Long) = Unit
    override suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int) = throw NotImplementedError()
    override suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet> = throw NotImplementedError()
    override suspend fun buildPerformanceLogForExercise(exerciseId: Long, exerciseName: String, targetRir: Float, experienceLevel: ExperienceLevel): PerformanceLog? = throw NotImplementedError()
    override suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary? = throw NotImplementedError()
    override suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary? = throw NotImplementedError()
    override fun observeLastDoneByDay(): Flow<Map<String, Long>> = throw NotImplementedError()
    override suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int) = throw NotImplementedError()
    override suspend fun discardWorkout(workoutId: Long) = throw NotImplementedError()
}

/** The routine-generation payload must never carry a custom exercise name. */
class RoutinePayloadCustomExerciseTest {

    private val library = listOf(
        MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet()),
        MasterExercise(2, "Dumbbell Row", "Back", "Dumbbell", true, setOf(Equipment.DUMBBELLS)),
        MasterExercise(3, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
    )

    private val profile = UserProfile(ExperienceLevel.SOME, TrainingGoal.GENERAL_FITNESS, 3, TrainingLocation.GYM, emptySet())

    private fun set(name: String, n: Int) = LoggedSetSummary(name, n, 20f, 8, 2f)

    private val recent = listOf(
        CompletedWorkoutSummary("Pull", LocalDate.of(2026, 11, 3), listOf(set("Ring Row", 1), set("Ring Row", 2), set("Dumbbell Row", 1)))
    )

    private fun payload() = runBlocking {
        RoutinePayloadBuilder(FakeRecentWorkouts(recent), FakeLibrary(library)).buildRoutineGenerationPayload(profile)
    }

    @Test fun allowedList_excludesCustomExercises_evenWhenAvailable() {
        val allowed = payload().allowedExercises
        assertTrue(allowed.containsAll(listOf("Push-Up", "Dumbbell Row")))
        assertFalse("Ring Row" in allowed)
    }

    @Test fun recentWorkouts_doNotLeakCustomNames() {
        val names = payload().recentWorkouts.flatMap { w -> w.exercises.map { it.name } }
        assertEquals(listOf("Dumbbell Row"), names)
    }
}
