package com.autofit.domain.repository

import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.UserProfile

/**
 * Routine generation, one of the two cloud AI operations that exist. The other, exercise substitution, goes through
 * [com.autofit.domain.swap.SwapAiService] behind the cache-first [com.autofit.domain.swap.SuggestExerciseSwapUseCase].
 * No load, readiness or autoregulation maths ever goes through either. (Adherence revision is planned, not built.)
 */
interface CloudAiRepository {

    /**
     * Generates a new routine from profile metadata + recent training
     * history. Returns [AiFailureReason.HALLUCINATED_EXERCISE][com.autofit.domain.model.AiFailureReason]
     * if any exercise in the response fails master-list validation — the
     * caller should treat that as "regenerate", not "partially accept".
     */
    suspend fun generateRoutine(profile: UserProfile): AiOutcome<GeneratedRoutine>
}
