package com.autofit.data.repository

import com.autofit.data.local.dao.ExercisePerformanceDao
import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.WorkoutLogDao
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.mapper.toPerformanceLog
import com.autofit.data.mapper.toSessionSummary
import com.autofit.data.mapper.toSummary
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Depends on [ReadinessRepository] (the domain interface) rather than
 * reaching into ReadinessHistoryDao directly. This is still a repository
 * depending on another repository — not textbook Clean Architecture, where
 * that kind of cross-feature combination would live in a dedicated
 * application-level use case sitting above both repositories. It's a
 * deliberate, documented trade-off for FYP scope: it keeps
 * "give me a ready-to-use PerformanceLog" a single call site instead of
 * pushing that assembly into every ViewModel that needs it. If you later
 * add more cross-repository combinations, promote this into a proper
 * `PrepareOverloadInputUseCase(workoutRepo, readinessRepo)` instead.
 */
class WorkoutRepositoryImpl(
    private val workoutLogDao: WorkoutLogDao,
    private val exercisePerformanceDao: ExercisePerformanceDao,
    private val masterExerciseDao: MasterExerciseDao,
    private val readinessRepository: ReadinessRepository
) : WorkoutRepository {

    override suspend fun startWorkout(routineDayName: String, routineId: Long?): Long {
        return workoutLogDao.insert(
            WorkoutLogEntity(
                routineDayName = routineDayName,
                startedAtMillis = System.currentTimeMillis(),
                routineId = routineId
            )
        )
    }

    override suspend fun getUnfinishedWorkout(): UnfinishedWorkout? {
        val log = workoutLogDao.getNewestUnfinished() ?: return null
        val sets = exercisePerformanceDao.getForWorkout(log.id)
        return UnfinishedWorkout(
            id = log.id,
            dayName = log.routineDayName,
            routineId = log.routineId,
            startedAtMillis = log.startedAtMillis,
            setCount = sets.size,
            lastSetMillis = sets.maxOfOrNull { it.timestampMillis }
        )
    }

    override suspend fun getLoggedSets(workoutId: Long): List<LoggedSetRecord> =
        exercisePerformanceDao.getForWorkout(workoutId).map {
            LoggedSetRecord(it.exerciseId, it.setNumber, it.weightKg, it.reps, it.rirAchieved, it.targetRir, it.timestampMillis)
        }

    override suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long) {
        val workout = workoutLogDao.getById(workoutId) ?: return
        workoutLogDao.update(workout.copy(completedAtMillis = completedAtMillis))
    }

    override suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long) {
        val workout = workoutLogDao.getById(workoutId) ?: return
        workoutLogDao.update(workout.copy(startedAtMillis = startedAtMillis, completedAtMillis = completedAtMillis))
    }

    override suspend fun completeWorkout(workoutId: Long) {
        val workout = workoutLogDao.getById(workoutId) ?: return
        workoutLogDao.update(workout.copy(completedAtMillis = System.currentTimeMillis()))
    }

    override suspend fun logSet(
        workoutId: Long,
        exerciseId: Long,
        setNumber: Int,
        weightKg: Float,
        reps: Int,
        rirAchieved: Float,
        targetRir: Float
    ) {
        // Delete-then-insert keeps logging idempotent for the same set number.
        exercisePerformanceDao.deleteSet(workoutId, exerciseId, setNumber)
        exercisePerformanceDao.insert(
            ExercisePerformanceEntity(
                workoutLogId = workoutId,
                exerciseId = exerciseId,
                setNumber = setNumber,
                weightKg = weightKg,
                reps = reps,
                rirAchieved = rirAchieved,
                timestampMillis = System.currentTimeMillis(),
                targetRir = targetRir
            )
        )
    }

    override suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int) {
        exercisePerformanceDao.deleteSet(workoutId, exerciseId, setNumber)
    }

    override suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int) {
        exercisePerformanceDao.deleteSetAndRenumber(workoutId, exerciseId, setNumber)
    }

    // Performances cascade (FK workoutLogId ON DELETE CASCADE), so one delete removes the whole session.
    override suspend fun discardWorkout(workoutId: Long) {
        workoutLogDao.deleteById(workoutId)
    }

    override suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet> =
        exercisePerformanceDao.getPreviousSessionSets(exerciseId, excludeWorkoutId).map {
            PreviousSet(it.setNumber, it.weightKg, it.reps, it.rirAchieved)
        }

    override suspend fun buildPerformanceLogForExercise(
        exerciseId: Long,
        exerciseName: String,
        targetRir: Float,
        experienceLevel: ExperienceLevel
    ): PerformanceLog? {
        val lastPerformance = exercisePerformanceDao.getLastPerformanceForExercise(exerciseId)
            ?: return null

        val streak = readinessRepository.getConsecutiveRedFlagsStreak()

        return lastPerformance.toPerformanceLog(
            exerciseName = exerciseName,
            targetRir = targetRir,
            experienceLevel = experienceLevel,
            consecutiveRedFlags = streak
        )
    }

    override suspend fun getRecentCompletedWorkouts(limit: Int): List<CompletedWorkoutSummary> {
        val workouts = workoutLogDao.getRecentCompletedWorkoutsWithPerformances(limit)

        // Batch-resolve every distinct exerciseId referenced across these
        // workouts in one pass, rather than one DB hit per set row.
        val exerciseIds = workouts.flatMap { it.performances.map { p -> p.exerciseId } }.distinct()
        val namesById = exerciseIds.associateWith { id ->
            masterExerciseDao.getById(id)?.name ?: "Unknown Exercise"
        }

        return workouts.map { it.toSummary(namesById) }
    }

    override suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary? =
        workoutLogDao.getWithPerformances(workoutId)?.let { summaryFor(it) }

    override suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary? =
        workoutLogDao.getRecentCompletedWorkoutsWithPerformances(1).firstOrNull()?.let { summaryFor(it) }

    override fun observeLastDoneByDay(): Flow<Map<String, Long>> =
        workoutLogDao.observeLastDoneByDay().map { rows -> rows.associate { it.routineDayName to it.lastDoneMillis } }

    private suspend fun summaryFor(workout: WorkoutWithPerformances): WorkoutSessionSummary? {
        // Batch-resolve names once, like getRecentCompletedWorkouts does.
        val namesById = workout.performances.map { it.exerciseId }.distinct().associateWith { id ->
            masterExerciseDao.getById(id)?.name ?: "Unknown Exercise"
        }
        return workout.toSessionSummary(namesById)
    }
}
