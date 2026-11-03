package com.autofit.presentation.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface WorkoutSummaryUiState {
    data object Loading : WorkoutSummaryUiState
    data class Loaded(val summary: WorkoutSessionSummary) : WorkoutSummaryUiState
    data object NotFound : WorkoutSummaryUiState
}

class WorkoutSummaryViewModel(
    private val workoutId: Long,
    private val workoutRepository: WorkoutRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<WorkoutSummaryUiState>(WorkoutSummaryUiState.Loading)
    val uiState: StateFlow<WorkoutSummaryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val summary = workoutRepository.getWorkoutSessionSummary(workoutId)
            _uiState.value = if (summary != null) WorkoutSummaryUiState.Loaded(summary) else WorkoutSummaryUiState.NotFound
        }
    }

    class Factory(
        private val workoutId: Long,
        private val workoutRepository: WorkoutRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            WorkoutSummaryViewModel(workoutId, workoutRepository) as T
    }
}
