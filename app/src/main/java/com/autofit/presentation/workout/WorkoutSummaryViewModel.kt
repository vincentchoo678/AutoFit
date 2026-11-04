package com.autofit.presentation.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface WorkoutSummaryUiState {
    data object Loading : WorkoutSummaryUiState
    /** [prCount] = exercises where this workout set a new personal record (0 hides the chip). */
    data class Loaded(val summary: WorkoutSessionSummary, val prCount: Int = 0) : WorkoutSummaryUiState
    data object NotFound : WorkoutSummaryUiState
}

class WorkoutSummaryViewModel(
    private val workoutId: Long,
    private val workoutRepository: WorkoutRepository,
    private val historyRepository: HistoryRepository,
    /** Survives process death, unlike a plain field. */
    private val savedState: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    /**
     * Set when the completion animation starts. Kept in the [SavedStateHandle], so it survives rotation, the back
     * stack and process death: the animation plays once per finished workout and never again.
     */
    val completionPlayed: Boolean get() = savedState.get<Boolean>(KEY_COMPLETION_PLAYED) ?: false

    fun markCompletionPlayed() {
        savedState[KEY_COMPLETION_PLAYED] = true
    }

    private val _uiState = MutableStateFlow<WorkoutSummaryUiState>(WorkoutSummaryUiState.Loading)
    val uiState: StateFlow<WorkoutSummaryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val summary = workoutRepository.getWorkoutSessionSummary(workoutId)
            _uiState.value = if (summary != null) {
                WorkoutSummaryUiState.Loaded(summary, prCountFor(workoutId))
            } else {
                WorkoutSummaryUiState.NotFound
            }
        }
    }

    /** Local history only (never an AI path). Any failure just hides the chip. */
    private suspend fun prCountFor(id: Long): Int = try {
        val all = historyRepository.observeCompletedWorkouts().first()
        detectPersonalRecords(all.sortedBy { it.finishedAt }).count { it.workoutId == id }
    } catch (e: Exception) {
        0
    }

    class Factory(
        private val workoutId: Long,
        private val workoutRepository: WorkoutRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            WorkoutSummaryViewModel(workoutId, workoutRepository, historyRepository, extras.createSavedStateHandle()) as T
    }

    private companion object {
        const val KEY_COMPLETION_PLAYED = "completionPlayed"
    }
}
