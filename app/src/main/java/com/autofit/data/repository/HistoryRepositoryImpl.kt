package com.autofit.data.repository

import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.WorkoutLogDao
import com.autofit.data.mapper.toCompletedWorkout
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.HistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class HistoryRepositoryImpl(
    private val workoutLogDao: WorkoutLogDao,
    private val masterExerciseDao: MasterExerciseDao
) : HistoryRepository {

    // Local history UI only. Never use for AI payloads; the AI path is getRecentCompletedWorkouts(limit = 2).
    override fun observeCompletedWorkouts(): Flow<List<CompletedWorkout>> =
        combine(workoutLogDao.observeCompletedWithPerformances(), masterExerciseDao.observeAll()) { logs, masters ->
            val byId = masters.associateBy { it.id }
            logs.mapNotNull { it.toCompletedWorkout(byId) }
        }

    override fun observeCompletedWorkout(id: Long): Flow<CompletedWorkout?> =
        combine(workoutLogDao.observeWithPerformances(id), masterExerciseDao.observeAll()) { log, masters ->
            log?.toCompletedWorkout(masters.associateBy { it.id })
        }

    override fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSession>> =
        observeCompletedWorkouts().map { workouts ->
            workouts.mapNotNull { w ->
                w.exercises.firstOrNull { it.exerciseId == exerciseId }
                    ?.let { ExerciseSession(w.id, w.finishedAt, it) }
            }
        }

    // Sets cascade (FK ON DELETE CASCADE). Deleting also removes the workout from progression inputs
    // (the "last performance" read for the next prescription), which is intended.
    override suspend fun deleteWorkout(id: Long) = workoutLogDao.deleteById(id)

    override suspend fun updateWorkoutTimes(id: Long, startedAtMillis: Long, completedAtMillis: Long) {
        val workout = workoutLogDao.getById(id) ?: return
        workoutLogDao.update(workout.copy(startedAtMillis = startedAtMillis, completedAtMillis = completedAtMillis))
    }
}
