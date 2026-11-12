package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.WorkoutLogEntity

data class ImportBatchRow(val importBatchId: String, val workoutCount: Int, val firstStart: Long, val lastStart: Long)

/** Strong import: one transaction per batch of workouts, and removal of a whole batch. Local only. */
@Dao
abstract class ImportDao {

    @Insert
    abstract suspend fun insertWorkout(workout: WorkoutLogEntity): Long

    @Insert
    abstract suspend fun insertPerformances(performances: List<ExercisePerformanceEntity>)

    /** One entry per workout: the entity plus its set rows (workoutLogId is filled in here). */
    @Transaction
    open suspend fun insertBatch(workouts: List<Pair<WorkoutLogEntity, List<ExercisePerformanceEntity>>>) {
        for ((workout, rows) in workouts) {
            val id = insertWorkout(workout)
            if (rows.isNotEmpty()) insertPerformances(rows.map { it.copy(workoutLogId = id) })
        }
    }

    @Query("SELECT startedAtMillis FROM workout_logs")
    abstract suspend fun allStartMillis(): List<Long>

    @Query(
        """SELECT importBatchId AS importBatchId, COUNT(*) AS workoutCount, MIN(startedAtMillis) AS firstStart, MAX(startedAtMillis) AS lastStart
           FROM workout_logs WHERE importBatchId IS NOT NULL GROUP BY importBatchId ORDER BY MIN(startedAtMillis) DESC"""
    )
    abstract suspend fun batches(): List<ImportBatchRow>

    /** Sets cascade (FK ON DELETE CASCADE). */
    @Query("DELETE FROM workout_logs WHERE importBatchId = :batchId")
    abstract suspend fun deleteBatch(batchId: String): Int
}
