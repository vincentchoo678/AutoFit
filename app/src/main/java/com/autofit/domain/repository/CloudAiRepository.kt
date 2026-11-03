package com.autofit.domain.repository

import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.UserProfile

/**
 * The single entry point ViewModels use for anything Cloud-AI-related.
 * Per the architecture spec, Cloud AI is used ONLY for these two
 * operations — no autoregulation math, no readiness logic ever flows
 * through here.
 */
interface CloudAiRepository {

    /**
     * Generates a new routine from profile metadata + recent training
     * history. Returns [AiFailureReason.HALLUCINATED_EXERCISE][com.autofit.domain.model.AiFailureReason]
     * if any exercise in the response fails master-list validation — the
     * caller should treat that as "regenerate", not "partially accept".
     */
    suspend fun generateRoutine(profile: UserProfile): AiOutcome<GeneratedRoutine>

    /**
     * Gets a biomechanically-equivalent substitute for [originalExercise].
     * Cache-first: only reaches the network on a cache miss. See
     * [com.autofit.data.ai.ExerciseSwapEngine] for the full contract.
     */
    suspend fun getExerciseSwap(originalExercise: MasterExercise): AiOutcome<MasterExercise>
}
