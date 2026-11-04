package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.autofit.data.local.entity.ExercisePerformanceEntity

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
