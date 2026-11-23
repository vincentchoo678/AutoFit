package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.autofit.data.local.entity.ExercisePerformanceEntity

/** One completed session of an exercise (query result, not a table). */
data class ExerciseSessionRow(val workoutLogId: Long, val completedAtMillis: Long)

@Dao
abstract class ExercisePerformanceDao {

    @Insert
    abstract suspend fun insert(performance: ExercisePerformanceEntity): Long

    @Insert
    abstract suspend fun insertAll(performances: List<ExercisePerformanceEntity>)

    @Query("SELECT * FROM exercise_performances WHERE workoutLogId = :workoutLogId ORDER BY setNumber ASC")
    abstract suspend fun getForWorkout(workoutLogId: Long): List<ExercisePerformanceEntity>

    /**
     * The single most recent logged set for this exercise, across all
     * workouts. This is the direct data source for building
     * [com.autofit.domain.model.PerformanceLog] (lastWeightKg, lastReps,
     * lastRirAchieved) before calling the progressive overload use case.
     */
    // Completed workouts only: an unfinished or abandoned session must never drive progression.
    @Query(
        """
        SELECT p.* FROM exercise_performances p
        JOIN workout_logs w ON w.id = p.workoutLogId
        WHERE p.exerciseId = :exerciseId AND w.completedAtMillis IS NOT NULL
        ORDER BY p.timestampMillis DESC
        LIMIT 1
        """
    )
    abstract suspend fun getLastPerformanceForExercise(exerciseId: Long): ExercisePerformanceEntity?

    /** All logged sets of an exercise, any workout (used only to decide whether a custom exercise can be deleted). */
    @Query("SELECT COUNT(*) FROM exercise_performances WHERE exerciseId = :exerciseId")
    abstract suspend fun countSetsForExercise(exerciseId: Long): Int

    @Query("SELECT COUNT(DISTINCT workoutLogId) FROM exercise_performances WHERE exerciseId = :exerciseId")
    abstract suspend fun countWorkoutsForExercise(exerciseId: Long): Int

    @Query("DELETE FROM exercise_performances WHERE workoutLogId = :workoutLogId AND exerciseId = :exerciseId AND setNumber = :setNumber")
    abstract suspend fun deleteSet(workoutLogId: Long, exerciseId: Long, setNumber: Int)

    /**
     * Beginner effort tap: sets the estimated RIR (and its source) on every WORKING row of one exercise in one workout.
     * Cardio rows (durationSec set) are never touched. Passing null for both clears the tap.
     */
    @Query("UPDATE exercise_performances SET rirAchieved = :rir, rirSource = :source WHERE workoutLogId = :workoutLogId AND exerciseId = :exerciseId AND durationSec IS NULL")
    abstract suspend fun setEffortForExercise(workoutLogId: Long, exerciseId: Long, rir: Float?, source: String?)

    /** Every saved row of one exercise in one workout (removing the exercise from the session). */
    @Query("DELETE FROM exercise_performances WHERE workoutLogId = :workoutLogId AND exerciseId = :exerciseId")
    abstract suspend fun deleteForExercise(workoutLogId: Long, exerciseId: Long)

    /** Sets of the most recent COMPLETED workout (other than the current one) that contained this exercise. */
    @Query(
        """
        SELECT p.* FROM exercise_performances p
        WHERE p.exerciseId = :exerciseId
          AND p.workoutLogId = (
              SELECT q.workoutLogId FROM exercise_performances q
              JOIN workout_logs w ON w.id = q.workoutLogId
              WHERE q.exerciseId = :exerciseId
                AND q.workoutLogId != :excludeWorkoutId
                AND w.completedAtMillis IS NOT NULL
              ORDER BY w.completedAtMillis DESC
              LIMIT 1
          )
        ORDER BY p.setNumber ASC
        """
    )
    abstract suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<ExercisePerformanceEntity>

    /**
     * Calibration: every set of the last TWO completed sessions of [exerciseId] (not [excludeWorkoutId]), newest session
     * first, sets by number. Read only, bounded to two sessions.
     */
    @Query(
        """
        SELECT p.* FROM exercise_performances p
        JOIN workout_logs w ON w.id = p.workoutLogId
        WHERE p.exerciseId = :exerciseId
          AND p.workoutLogId IN (
              SELECT q.workoutLogId FROM exercise_performances q
              JOIN workout_logs w2 ON w2.id = q.workoutLogId
              WHERE q.exerciseId = :exerciseId
                AND q.workoutLogId != :excludeWorkoutId
                AND w2.completedAtMillis IS NOT NULL
              GROUP BY q.workoutLogId
              ORDER BY w2.completedAtMillis DESC
              LIMIT 2
          )
        ORDER BY w.completedAtMillis DESC, p.workoutLogId DESC, p.setNumber ASC
        """
    )
    abstract suspend fun getLastTwoSessionsSets(exerciseId: Long, excludeWorkoutId: Long): List<ExercisePerformanceEntity>

    /**
     * post-deload: every COMPLETED session of [exerciseId] (not [excludeWorkoutId]), newest first (same order as
     * [getPreviousSessionSets]), with its finish time: FinishWorkoutUseCase files the readiness row under the finish day. Read only.
     */
    @Query(
        """
        SELECT q.workoutLogId AS workoutLogId, w.completedAtMillis AS completedAtMillis
        FROM exercise_performances q
        JOIN workout_logs w ON w.id = q.workoutLogId
        WHERE q.exerciseId = :exerciseId
          AND q.workoutLogId != :excludeWorkoutId
          AND w.completedAtMillis IS NOT NULL
        GROUP BY q.workoutLogId
        ORDER BY w.completedAtMillis DESC
        """
    )
    abstract suspend fun getCompletedSessionsForExercise(exerciseId: Long, excludeWorkoutId: Long): List<ExerciseSessionRow>

    /** When the session [getPreviousSessionSets] selects was completed (same subquery); null = no previous session. Read only. */
    @Query(
        """
        SELECT w.completedAtMillis FROM exercise_performances q
        JOIN workout_logs w ON w.id = q.workoutLogId
        WHERE q.exerciseId = :exerciseId
          AND q.workoutLogId != :excludeWorkoutId
          AND w.completedAtMillis IS NOT NULL
        ORDER BY w.completedAtMillis DESC
        LIMIT 1
        """
    )
    abstract suspend fun getPreviousSessionCompletedAt(exerciseId: Long, excludeWorkoutId: Long): Long?

    /**
     * Edit mode: the session BEFORE the workout being edited. Same as [getPreviousSessionSets] but only workouts that
     * finished before [beforeMillis] (the edited workout's start), so a newer workout never shows up as "Previous".
     */
    @Query(
        """
        SELECT p.* FROM exercise_performances p
        WHERE p.exerciseId = :exerciseId
          AND p.workoutLogId = (
              SELECT q.workoutLogId FROM exercise_performances q
              JOIN workout_logs w ON w.id = q.workoutLogId
              WHERE q.exerciseId = :exerciseId
                AND q.workoutLogId != :excludeWorkoutId
                AND w.completedAtMillis IS NOT NULL
                AND w.completedAtMillis < :beforeMillis
              ORDER BY w.completedAtMillis DESC
              LIMIT 1
          )
        ORDER BY p.setNumber ASC
        """
    )
    abstract suspend fun getPreviousSessionSetsBefore(exerciseId: Long, excludeWorkoutId: Long, beforeMillis: Long): List<ExercisePerformanceEntity>

    /** Every saved row of one workout (edit mode replaces them all). */
    @Query("DELETE FROM exercise_performances WHERE workoutLogId = :workoutLogId")
    abstract suspend fun deleteForWorkout(workoutLogId: Long)

    /** Only the two time columns: routineId, importSource, importBatchId and the day name are never touched. */
    @Query("UPDATE workout_logs SET startedAtMillis = :startedAtMillis, completedAtMillis = :completedAtMillis WHERE id = :workoutLogId")
    abstract suspend fun updateWorkoutTimes(workoutLogId: Long, startedAtMillis: Long, completedAtMillis: Long)

    /**
     * Edit workout: replaces the workout's rows with [rows] and (when [times] is given) updates its times, in ONE
     * transaction. If any insert fails the old rows and times are still there. Readiness is not touched (it is not
     * stored per workout here; the saved assessment stays the one made before that workout).
     */
    @Transaction
    open suspend fun replaceWorkoutSets(workoutLogId: Long, rows: List<ExercisePerformanceEntity>, times: Pair<Long, Long>?) {
        deleteForWorkout(workoutLogId)
        insertAll(rows.map { it.copy(id = 0, workoutLogId = workoutLogId) })
        if (times != null) updateWorkoutTimes(workoutLogId, times.first, times.second)
    }

    // Completed workouts only: an unfinished or abandoned session must never drive progression.
    @Query(
        """
        SELECT p.* FROM exercise_performances p
        JOIN workout_logs w ON w.id = p.workoutLogId
        WHERE p.exerciseId = :exerciseId AND w.completedAtMillis IS NOT NULL
        ORDER BY p.timestampMillis DESC
        LIMIT :limit
        """
    )
    abstract suspend fun getRecentPerformancesForExercise(exerciseId: Long, limit: Int): List<ExercisePerformanceEntity>

    @Query("UPDATE exercise_performances SET setNumber = setNumber - 1 WHERE workoutLogId = :workoutLogId AND exerciseId = :exerciseId AND setNumber > :setNumber")
    abstract suspend fun shiftSetNumbersDown(workoutLogId: Long, exerciseId: Long, setNumber: Int)

    /**
     * Delete + renumber atomically. No UNIQUE index covers (workoutLogId, exerciseId, setNumber)
     * (only plain indices), so the bulk UPDATE cannot hit a mid-statement collision.
     */
    @Transaction
    open suspend fun deleteSetAndRenumber(workoutLogId: Long, exerciseId: Long, setNumber: Int) {
        deleteSet(workoutLogId, exerciseId, setNumber)
        shiftSetNumbersDown(workoutLogId, exerciseId, setNumber)
    }
}
