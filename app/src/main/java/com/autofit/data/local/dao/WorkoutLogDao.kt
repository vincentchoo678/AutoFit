package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.autofit.data.local.entity.WorkoutLogEntity
import com.autofit.data.local.entity.WorkoutWithPerformances
import kotlinx.coroutines.flow.Flow

data class LastDoneRow(val routineDayName: String, val lastDoneMillis: Long)

@Dao
interface WorkoutLogDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(workout: WorkoutLogEntity): Long

    @Update
    suspend fun update(workout: WorkoutLogEntity)

    @Query("SELECT * FROM workout_logs WHERE id = :id")
    suspend fun getById(id: Long): WorkoutLogEntity?

    @Query("SELECT * FROM workout_logs ORDER BY startedAtMillis DESC")
    fun observeAll(): Flow<List<WorkoutLogEntity>>

    /**
     * TOKEN PRUNING ENFORCEMENT POINT.
     *
     * The Cloud AI payload builder must call this — and ONLY this — when
     * assembling workout history context. It intentionally cannot return
     * more than [limit] workouts; there is no "get everything" equivalent
     * in this DAO by design, so the full-history payload mistake described
     * in the spec's Cost & Latency Optimization section is structurally
     * harder to make.
     *
     * Only COMPLETED workouts are eligible (completedAtMillis IS NOT NULL) —
     * an in-progress session has nothing useful to send the AI yet.
     */
    @Transaction
    @Query(
        """
        SELECT * FROM workout_logs
        WHERE completedAtMillis IS NOT NULL
        ORDER BY completedAtMillis DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentCompletedWorkoutsWithPerformances(limit: Int = 2): List<WorkoutWithPerformances>

    /** LOCAL UI ONLY ("From my history"): completed workouts since [sinceMillis], newest first. Never use for AI payloads. */
    @Transaction
    @Query(
        """
        SELECT * FROM workout_logs
        WHERE completedAtMillis IS NOT NULL AND completedAtMillis >= :sinceMillis
        ORDER BY completedAtMillis DESC
        """
    )
    suspend fun getCompletedSince(sinceMillis: Long): List<WorkoutWithPerformances>

    @Transaction
    @Query("SELECT * FROM workout_logs WHERE id = :id")
    suspend fun getWithPerformances(id: Long): WorkoutWithPerformances?

    /** Latest completion time per routine day name, completed workouts only. */
    @Query(
        """
        SELECT routineDayName AS routineDayName, MAX(completedAtMillis) AS lastDoneMillis
        FROM workout_logs
        WHERE completedAtMillis IS NOT NULL AND importSource IS NULL
        GROUP BY routineDayName
        """
    )
    fun observeLastDoneByDay(): Flow<List<LastDoneRow>>

    /** Local history UI only (all completed workouts, newest first). Never use for AI payloads. */
    @Transaction
    @Query("SELECT * FROM workout_logs WHERE completedAtMillis IS NOT NULL ORDER BY completedAtMillis DESC")
    fun observeCompletedWithPerformances(): Flow<List<WorkoutWithPerformances>>

    @Transaction
    @Query("SELECT * FROM workout_logs WHERE id = :id AND completedAtMillis IS NOT NULL")
    fun observeWithPerformances(id: Long): Flow<WorkoutWithPerformances?>

    /** The newest workout that was started but never completed or discarded. */
    @Query("SELECT * FROM workout_logs WHERE completedAtMillis IS NULL ORDER BY startedAtMillis DESC LIMIT 1")
    suspend fun getNewestUnfinished(): WorkoutLogEntity?

    @Query("DELETE FROM workout_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
