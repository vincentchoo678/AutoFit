package com.autofit.presentation.workout

import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.MasterExercise

/** State of the swap bottom sheet. Lives in [WorkoutUiState] so rotation never restarts the AI call. */
sealed interface SwapSheetState {
    data object Hidden : SwapSheetState

    /** [candidates] are known locally before the AI answers, so "Pick from a list" works immediately. */
    data class Loading(val exerciseId: Long, val currentName: String, val candidates: List<MasterExercise>) : SwapSheetState

    data class NoCandidates(val currentName: String) : SwapSheetState

    data class Suggestion(
        val exerciseId: Long,
        val currentName: String,
        val suggestion: MasterExercise,
        val reason: String?,
        val fromCache: Boolean,
        val candidates: List<MasterExercise>
    ) : SwapSheetState

    data class Failed(
        val exerciseId: Long,
        val currentName: String,
        val failure: AiFailureReason,
        val candidates: List<MasterExercise>,
        val selected: MasterExercise? = null
    ) : SwapSheetState

    data class CandidateList(
        val exerciseId: Long,
        val currentName: String,
        val candidates: List<MasterExercise>,
        val selected: MasterExercise? = null
    ) : SwapSheetState
}
