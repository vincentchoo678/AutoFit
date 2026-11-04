package com.autofit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.autofit.data.local.entity.ExerciseSwapCacheEntity

@Dao
interface ExerciseSwapCacheDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(cache: ExerciseSwapCacheEntity): Long

    /**
     * CACHE-FIRST ENFORCEMENT POINT. The repository MUST call this before
     * making any Cloud AI network request for a swap. Only proceed to the
     * network on an empty result. Ordered by [ExerciseSwapCacheEntity.timesUsed]
     * so the most reliable/reused substitute is offered first.
     */
    @Query(
        """
        SELECT * FROM exercise_swap_cache
        WHERE originalExerciseId = :originalExerciseId
        ORDER BY timesUsed DESC, cachedAtMillis DESC
        """
    )
    suspend fun getCachedSwaps(originalExerciseId: Long): List<ExerciseSwapCacheEntity>

    @Query(
        """
        SELECT * FROM exercise_swap_cache
        WHERE originalExerciseId = :originalExerciseId
        ORDER BY timesUsed DESC, cachedAtMillis DESC
        LIMIT 1
        """
    )
    suspend fun getTopCachedSwap(originalExerciseId: Long): ExerciseSwapCacheEntity?

    @Query("UPDATE exercise_swap_cache SET timesUsed = timesUsed + 1 WHERE id = :id")
    suspend fun incrementTimesUsed(id: Long)

    @Query("UPDATE exercise_swap_cache SET timesUsed = timesUsed + 1 WHERE originalExerciseId = :originalExerciseId AND substituteExerciseId = :substituteExerciseId")
    suspend fun incrementTimesUsedForPair(originalExerciseId: Long, substituteExerciseId: Long)

    @Query("DELETE FROM exercise_swap_cache")
    suspend fun clearAll()
}
