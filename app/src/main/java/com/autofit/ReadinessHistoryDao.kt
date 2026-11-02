package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.autofit.data.local.entity.ReadinessHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadinessHistoryDao {

    /** REPLACE so re-evaluating readiness later in the same day overwrites, not duplicates, that day's row. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ReadinessHistoryEntity): Long

    @Query("SELECT * FROM readiness_history WHERE dateEpochDay = :epochDay")
    suspend fun getByDate(epochDay: Long): ReadinessHistoryEntity?

    @Query("SELECT * FROM readiness_history ORDER BY dateEpochDay DESC LIMIT 1")
    suspend fun getLatest(): ReadinessHistoryEntity?

    @Query("SELECT * FROM readiness_history ORDER BY dateEpochDay DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int): List<ReadinessHistoryEntity>

    @Query("SELECT * FROM readiness_history ORDER BY dateEpochDay DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int): Flow<List<ReadinessHistoryEntity>>

    /**
     * Convenience read: fetch just the streak count from the latest row,
     * used to populate [com.autofit.domain.model.PerformanceLog.consecutiveRedFlags]
     * before invoking the overload calculator. Returns null if no readiness
     * has ever been evaluated (caller should treat that as 0).
     */
    @Query("SELECT consecutiveRedFlags FROM readiness_history ORDER BY dateEpochDay DESC LIMIT 1")
    suspend fun getLatestConsecutiveRedFlagsStreak(): Int?
}
