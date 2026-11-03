package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.autofit.data.local.entity.ExercisePerformanceEntity

@Dao
interface ExercisePerformanceDao {

    @Insert
    suspend fun insert(performance: ExercisePerformanceEntity): Long

    @Insert
    suspend fun insertAll(performances: List<ExercisePerformanceEntity>)

    @Query("SELECT * FROM exercise_performances WHERE workoutLogId = :workoutLogId ORDER BY setNumber ASC")
    suspend fun getForWorkout(workoutLogId: Long): List<ExercisePerformanceEntity>

    /**
     * The single most recent logged set for this exercise, across all
     * workouts. This is the direct data source for building
     * [com.autofit.domain.model.PerformanceLog] (lastWeightKg, lastReps,
     * lastRirAchieved) before calling the progressive overload use case.
     */
    @Query(
        """
        SELECT * FROM exercise_performances
        WHERE exerciseId = :exerciseId
        ORDER BY timestampMillis DESC
        LIMIT 1
        """
    )
    suspend fun getLastPerformanceForExercise(exerciseId: Long): ExercisePerformanceEntity?

    @Query("DELETE FROM exercise_performances WHERE workoutLogId = :workoutLogId AND exerciseId = :exerciseId AND setNumber = :setNumber")
    suspend fun deleteSet(workoutLogId: Long, exerciseId: Long, setNumber: Int)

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
    suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<ExercisePerformanceEntity>

    @Query(
        """
        SELECT * FROM exercise_performances
        WHERE exerciseId = :exerciseId
        ORDER BY timestampMillis DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentPerformancesForExercise(exerciseId: Long, limit: Int): List<ExercisePerformanceEntity>
}
