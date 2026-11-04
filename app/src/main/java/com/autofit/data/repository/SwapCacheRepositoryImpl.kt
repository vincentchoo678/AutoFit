package com.autofit.data.repository

import com.autofit.data.local.dao.ExerciseSwapCacheDao
import com.autofit.data.local.entity.ExerciseSwapCacheEntity
import com.autofit.data.local.entity.SwapSource as CachedSwapSource
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.swap.SwapCacheRepository

class SwapCacheRepositoryImpl(
    private val swapCacheDao: ExerciseSwapCacheDao,
    private val masterExerciseRepository: MasterExerciseRepository
) : SwapCacheRepository {

    override suspend fun getCachedSubstitutes(originalExerciseId: Long): List<MasterExercise> =
        swapCacheDao.getCachedSwaps(originalExerciseId).mapNotNull { masterExerciseRepository.getById(it.substituteExerciseId) }

    override suspend fun recordCacheHit(originalExerciseId: Long, substituteExerciseId: Long) {
        swapCacheDao.incrementTimesUsedForPair(originalExerciseId, substituteExerciseId)
    }

    override suspend fun saveSuggestion(originalExerciseId: Long, substituteExerciseId: Long) {
        swapCacheDao.insert(
            ExerciseSwapCacheEntity(
                originalExerciseId = originalExerciseId,
                substituteExerciseId = substituteExerciseId,
                source = CachedSwapSource.CLOUD_AI,
                timesUsed = 1,
                cachedAtMillis = System.currentTimeMillis()
            )
        )
    }
}
