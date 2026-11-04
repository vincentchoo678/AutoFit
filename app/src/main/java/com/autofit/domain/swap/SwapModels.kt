package com.autofit.domain.swap

import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.MasterExercise

enum class SwapSource { CACHE, AI }

sealed interface SwapResult {
    data class Suggested(
        val exercise: MasterExercise,
        val reason: String?,
        val source: SwapSource,
        /** For "Pick from a list instead". */
        val candidates: List<MasterExercise>
    ) : SwapResult

    /** Nothing in the library qualifies; no cache read and no AI call happened. */
    data object NoCandidates : SwapResult

    /**
     * There are local candidates but none the AI may see (only custom exercises, or the exercise being replaced is
     * custom). No AI call happened; the user picks from the list.
     */
    data class LocalOnly(val candidates: List<MasterExercise>) : SwapResult

    data class Failed(
        val reason: AiFailureReason,
        /** Never empty: the fallback list. */
        val candidates: List<MasterExercise>
    ) : SwapResult
}

/** The AI's raw pick, before validation. */
data class SwapChoice(val exerciseName: String, val reason: String?)

interface SwapCacheRepository {
    /** Cached substitutes for [originalExerciseId], best first. Unvalidated against today's equipment. */
    suspend fun getCachedSubstitutes(originalExerciseId: Long): List<MasterExercise>

    suspend fun recordCacheHit(originalExerciseId: Long, substituteExerciseId: Long)

    /** Upserts a swap that already passed validation. */
    suspend fun saveSuggestion(originalExerciseId: Long, substituteExerciseId: Long)
}

/** Cloud AI boundary for swaps: it only CHOOSES one of [candidates]. No numbers, no load. */
interface SwapAiService {
    suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice>
}
