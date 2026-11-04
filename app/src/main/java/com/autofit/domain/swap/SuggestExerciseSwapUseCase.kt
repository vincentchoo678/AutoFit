package com.autofit.domain.swap

import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise

class SuggestExerciseSwapUseCase(
    private val cache: SwapCacheRepository,
    private val ai: SwapAiService
) {
    suspend operator fun invoke(
        current: MasterExercise,
        library: List<MasterExercise>,
        availableEquipment: Set<Equipment>,
        exercisesInWorkout: Set<String>
    ): SwapResult {
        val candidates = selectSwapCandidates(current, library, availableEquipment, exercisesInWorkout)
        if (candidates.isEmpty()) return SwapResult.NoCandidates

        // CACHE FIRST, but re-checked against TODAY's candidates: a cached row may need equipment
        // the user no longer has, or already be in this workout. Stale rows are left alone and
        // simply skipped; a fresh AI answer is saved next to them and ranks in time.
        val byName = candidates.associateBy { it.name.lowercase() }
        val cachedHit = cache.getCachedSubstitutes(current.id).firstNotNullOfOrNull { byName[it.name.lowercase()] }
        if (cachedHit != null) {
            cache.recordCacheHit(current.id, cachedHit.id)
            return SwapResult.Suggested(cachedHit, reason = null, source = SwapSource.CACHE, candidates = candidates)
        }

        val choice = when (val outcome = ai.chooseSubstitute(current, candidates)) {
            is AiOutcome.Failure -> return SwapResult.Failed(outcome.reason, candidates)
            is AiOutcome.Success -> outcome.data
        }

        // HALLUCINATION GUARDRAIL (fail-closed): the answer must be one of the candidates, which all come
        // from the master list. No fuzzy matching, no auto-correct. Canonical name comes from the list.
        val validated = byName[choice.exerciseName.trim().lowercase()]
            ?: return SwapResult.Failed(AiFailureReason.HALLUCINATED_EXERCISE, candidates)

        // Persist only AFTER validation, so a rejected answer can never poison the cache.
        cache.saveSuggestion(current.id, validated.id)
        return SwapResult.Suggested(validated, choice.reason?.takeIf { it.isNotBlank() }, SwapSource.AI, candidates)
    }
}
