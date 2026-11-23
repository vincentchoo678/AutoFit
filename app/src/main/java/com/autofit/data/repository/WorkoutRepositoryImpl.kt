package com.autofit.data.repository

import com.autofit.data.local.dao.ExercisePerformanceDao
import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.WorkoutLogDao
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.mapper.cardioEffortFromDb
import com.autofit.data.mapper.rirSourceFromDb
import com.autofit.data.mapper.toPerformanceEntities
import com.autofit.domain.workout.EditedExercise
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.data.mapper.toDb
import com.autofit.data.mapper.toDbText
import com.autofit.data.mapper.toPerformanceLog
import com.autofit.data.mapper.toSessionSummary
import com.autofit.data.mapper.toSummary
import com.autofit.data.mapper.toHistorySession
import com.autofit.data.local.entity.WorkoutWithPerformances
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.HistorySession
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RirSource
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.history.SetOutcome
import com.autofit.domain.history.setOutcome
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.overload.SessionRef
import com.autofit.domain.overload.selectReferenceSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId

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
            LoggedSetRecord(
                it.exerciseId, it.setNumber, it.weightKg, it.reps, it.rirAchieved, it.targetRir, it.timestampMillis,
                cardio = it.durationSec?.let { sec -> CardioResult(sec, it.distanceMeters, cardioEffortFromDb(it.effort)) },
                rirSource = rirSourceFromDb(it.rirSource),
                prescribedWeightKg = it.prescribedWeightKg,
                prescribedReps = it.prescribedReps
            )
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
        rirAchieved: Float?,
        targetRir: Float,
        rirSource: RirSource?,
        prescribedWeightKg: Float?,
        prescribedReps: Int?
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
                targetRir = targetRir,
                rirSource = rirSource?.toDb(),
                prescribedWeightKg = prescribedWeightKg,
                prescribedReps = prescribedReps
            )
        )
    }

    override suspend fun setExerciseEffort(workoutId: Long, exerciseId: Long, tap: EffortTap?) {
        exercisePerformanceDao.setEffortForExercise(
            workoutId, exerciseId, tap?.estimatedRir, tap?.let { RirSource.EFFORT_TAP.toDb() }
        )
    }

    override suspend fun logCardio(workoutId: Long, exerciseId: Long, result: CardioResult) {
        exercisePerformanceDao.deleteSet(workoutId, exerciseId, 1)
        exercisePerformanceDao.insert(
            ExercisePerformanceEntity(
                workoutLogId = workoutId,
                exerciseId = exerciseId,
                setNumber = 1,
                weightKg = 0f,
                reps = 0,
                rirAchieved = null,
                timestampMillis = System.currentTimeMillis(),
                targetRir = null,
                durationSec = result.durationSec,
                distanceMeters = result.distanceMeters,
                effort = result.effort?.toDbText()
            )
        )
    }

    override suspend fun getLastCardioResult(exerciseId: Long): CardioResult? =
        exercisePerformanceDao.getLastPerformanceForExercise(exerciseId)?.let {
            it.durationSec?.let { sec -> CardioResult(sec, it.distanceMeters, cardioEffortFromDb(it.effort)) }
        }

    override suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int) {
        exercisePerformanceDao.deleteSet(workoutId, exerciseId, setNumber)
    }

    override suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int) {
        exercisePerformanceDao.deleteSetAndRenumber(workoutId, exerciseId, setNumber)
    }

    override suspend fun removeExerciseFromWorkout(workoutId: Long, exerciseId: Long) {
        exercisePerformanceDao.deleteForExercise(workoutId, exerciseId)
    }

    // Performances cascade (FK workoutLogId ON DELETE CASCADE), so one delete removes the whole session.
    override suspend fun discardWorkout(workoutId: Long) {
        workoutLogDao.deleteById(workoutId)
    }

    override suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet> =
        exercisePerformanceDao.getPreviousSessionSets(exerciseId, excludeWorkoutId).map {
            PreviousSet(it.setNumber, it.weightKg, it.reps, it.rirAchieved, rirSourceFromDb(it.rirSource))
        }

    override suspend fun getReferenceSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet> {
        val skippedTo = referenceSessionAfterDeload(exerciseId, excludeWorkoutId)
            ?: return getPreviousSessionSets(exerciseId, excludeWorkoutId)
        return exercisePerformanceDao.getForWorkout(skippedTo).filter { it.exerciseId == exerciseId }.map {
            PreviousSet(it.setNumber, it.weightKg, it.reps, it.rirAchieved, rirSourceFromDb(it.rirSource))
        }
    }

    /**
     * post-deload 2.2: the workout id of the session to use INSTEAD of the previous one, or null when the previous
     * session is itself the reference (not a deload, no readiness row, or every session was a deload). Null keeps the
     * existing reads byte-identical. A session's day is its FINISH date: FinishWorkoutUseCase saves the row under that day.
     */
    private suspend fun referenceSessionAfterDeload(exerciseId: Long, excludeWorkoutId: Long): Long? {
        val zone = ZoneId.systemDefault()
        val sessions = exercisePerformanceDao.getCompletedSessionsForExercise(exerciseId, excludeWorkoutId).map {
            SessionRef(it.workoutLogId, Instant.ofEpochMilli(it.completedAtMillis).atZone(zone).toLocalDate())
        }
        val chosen = selectReferenceSession(sessions) { readinessRepository.getAssessmentForDate(it) } ?: return null
        return chosen.workoutId.takeIf { chosen != sessions.first() }
    }

    override suspend fun getRecentSessionOutcomes(exerciseId: Long, excludeWorkoutId: Long): List<List<SetOutcome>> =
        exercisePerformanceDao.getLastTwoSessionsSets(exerciseId, excludeWorkoutId)
            .groupBy { it.workoutLogId } // LinkedHashMap: newest session first, as queried
            .values
            .map { sets ->
                sets.mapNotNull { setOutcome(it.prescribedWeightKg, it.prescribedReps, it.targetRir, it.weightKg, it.reps, it.rirAchieved) }
            }

    override suspend fun getPreviousSessionCompletedAt(exerciseId: Long, excludeWorkoutId: Long): Long? =
        exercisePerformanceDao.getPreviousSessionCompletedAt(exerciseId, excludeWorkoutId)

    override suspend fun getPreviousSessionSetsBefore(exerciseId: Long, excludeWorkoutId: Long, beforeMillis: Long): List<PreviousSet> =
        exercisePerformanceDao.getPreviousSessionSetsBefore(exerciseId, excludeWorkoutId, beforeMillis).map {
            PreviousSet(it.setNumber, it.weightKg, it.reps, it.rirAchieved, rirSourceFromDb(it.rirSource))
        }

    override suspend fun replaceWorkout(workoutId: Long, exercises: List<EditedExercise>, times: WorkoutTimes?) {
        val workout = workoutLogDao.getById(workoutId) ?: return
        val base = exercisePerformanceDao.getForWorkout(workoutId).minOfOrNull { it.timestampMillis } ?: workout.startedAtMillis
        // One transaction (replaceWorkoutSets). No readiness call anywhere: the saved assessment is the one made before
        // this workout; PRs, volume, history, charts and the next readiness RIR signal read the sets live.
        exercisePerformanceDao.replaceWorkoutSets(
            workoutId, toPerformanceEntities(workoutId, exercises, base), times?.let { it.startMillis to it.endMillis }
        )
    }

    override suspend fun buildPerformanceLogForExercise(
        exerciseId: Long,
        exerciseName: String,
        targetRir: Float,
        experienceLevel: ExperienceLevel
    ): PerformanceLog? {
        // post-deload 2.2: after a deload the log starts from the last set of the reference session, not the deload.
        val afterDeload = referenceSessionAfterDeload(exerciseId, NO_WORKOUT)?.let { id ->
            exercisePerformanceDao.getForWorkout(id).filter { it.exerciseId == exerciseId }.maxByOrNull { it.timestampMillis }
        }
        val lastPerformance = afterDeload ?: exercisePerformanceDao.getLastPerformanceForExercise(exerciseId)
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

    // LOCAL UI ONLY: never used for AI payloads. The window chosen by the caller bounds the result.
    override suspend fun getCompletedSessionsSince(sinceMillis: Long): List<HistorySession> {
        val workouts = workoutLogDao.getCompletedSince(sinceMillis)
        val namesById = workouts.flatMap { it.performances.map { p -> p.exerciseId } }.distinct().associateWith { id ->
            masterExerciseDao.getById(id)?.name ?: "Unknown Exercise"
        }
        return workouts.map { it.toHistorySession(namesById) }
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

    private companion object {
        /** No workout to exclude (workout ids start at 1). */
        const val NO_WORKOUT = -1L
    }
}
