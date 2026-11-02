package com.autofit.data.ai

import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.local.dao.ExerciseSwapCacheDao
import com.autofit.data.local.entity.ExerciseSwapCacheEntity
import com.autofit.data.local.entity.SwapSource
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository

/**
 * Implements the spec's Dynamic Exercise Substitution flow end to end:
 *
 *   1. CACHE-FIRST — [ExerciseSwapCacheDao.getTopCachedSwap] is checked
 *      before anything else. On a hit, [ExerciseSwapCacheDao.incrementTimesUsed]
 *      is called and the cached substitute is returned immediately —
 *      ZERO network calls, zero tokens spent.
 *
 *   2. NETWORK ON MISS ONLY — [AiClient.substituteExercise] is only
 *      reached when step 1 finds nothing.
 *
 *   3. GUARDRAIL — the AI's suggested name is validated against
 *      [MasterExerciseRepository] before it's trusted for anything.
 *      An unrecognized name returns [AiFailureReason.HALLUCINATED_EXERCISE]
 *      rather than being persisted or shown to the user.
 *
 *   4. PERSIST — only a validated swap is written to the cache, so a
 *      hallucinated suggestion can never poison future cache-first lookups.
 */
class ExerciseSwapEngine(
    private val swapCacheDao: ExerciseSwapCacheDao,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val aiClient: AiClient
) {

    suspend fun getSwap(originalExercise: MasterExercise): AiOutcome<MasterExercise> {
        val cachedResult = tryFromCache(originalExercise)
        if (cachedResult != null) return cachedResult

        return fetchFromCloudAndCache(originalExercise)
    }

    /** Step 1: cache-first lookup. Returns null (not a Failure) on a clean miss so the caller falls through to network. */
    private suspend fun tryFromCache(originalExercise: MasterExercise): AiOutcome<MasterExercise>? {
        val cached = swapCacheDao.getTopCachedSwap(originalExercise.id) ?: return null

        val cachedSubstitute = masterExerciseRepository.getById(cached.substituteExerciseId)
        if (cachedSubstitute == null) {
            // Defensive: the FK is CASCADE so this shouldn't happen in
            // practice, but if the cached row somehow points at a
            // since-removed exercise, don't trust it — fall through to network.
            return null
        }

        swapCacheDao.incrementTimesUsed(cached.id)
        return AiOutcome.Success(cachedSubstitute)
    }

    /** Steps 2-4: network call, guardrail validation, cache persistence. */
    private suspend fun fetchFromCloudAndCache(originalExercise: MasterExercise): AiOutcome<MasterExercise> {
        val payload = ExerciseSwapRequestPayload(
            originalExerciseName = originalExercise.name,
            muscleGroup = originalExercise.primaryMuscleGroup
        )

        val networkOutcome = aiClient.substituteExercise(payload)
        if (networkOutcome is AiOutcome.Failure) return networkOutcome

        val suggestedName = (networkOutcome as AiOutcome.Success).data.substituteExerciseName

        val validated = masterExerciseRepository.findByName(suggestedName)
            ?: return AiOutcome.Failure(
                AiFailureReason.HALLUCINATED_EXERCISE,
                "Cloud AI suggested an unrecognized exercise: \"$suggestedName\""
            )

        swapCacheDao.insert(
            ExerciseSwapCacheEntity(
                originalExerciseId = originalExercise.id,
                substituteExerciseId = validated.id,
                source = SwapSource.CLOUD_AI,
                timesUsed = 1,
                cachedAtMillis = System.currentTimeMillis()
            )
        )

        return AiOutcome.Success(validated)
    }
}
