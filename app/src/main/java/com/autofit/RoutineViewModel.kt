package com.autofit.presentation.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.presentation.workout.PlannedExercise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RoutineUiState(
    val isLoading: Boolean = false,
    val routine: GeneratedRoutine? = null,
    val selectedDayIndex: Int = 0,
    val errorMessage: String? = null,
    /**
     * One-shot navigation payload: set by [RoutineViewModel.prepareWorkout]
     * once the selected day's exercises have been resolved to real
     * [com.autofit.domain.model.MasterExercise] objects. The Composable
     * observes this, navigates, then calls [RoutineViewModel.onNavigatedToWorkout]
     * to clear it — this is the StateFlow equivalent of a one-time event,
     * kept consistent with the rest of the app's "no Channel/SharedFlow"
     * StateFlow-only style.
     */
    val plannedExercisesForWorkout: List<PlannedExercise>? = null,
    val selectedDayName: String = ""
)

class RoutineViewModel(
    private val cloudAiRepository: CloudAiRepository,
    private val masterExerciseRepository: MasterExerciseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutineUiState())
    val uiState: StateFlow<RoutineUiState> = _uiState.asStateFlow()

    fun generateRoutine(profile: UserProfile) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            when (val outcome = cloudAiRepository.generateRoutine(profile)) {
                is AiOutcome.Success -> {
                    _uiState.update {
                        it.copy(isLoading = false, routine = outcome.data, selectedDayIndex = 0)
                    }
                }
                is AiOutcome.Failure -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = outcome.message) }
                }
            }
        }
    }

    fun selectDay(index: Int) {
        _uiState.update { it.copy(selectedDayIndex = index) }
    }

    /**
     * Resolves the currently selected day's exercises into [PlannedExercise]
     * (real [com.autofit.domain.model.MasterExercise] objects, not just
     * names) and stages them for the Workout screen. Every name here
     * SHOULD resolve successfully, since [CloudAiRepository.generateRoutine]
     * already rejected the whole routine if any exercise failed the
     * hallucination guardrail — the defensive check below is a second
     * safety net, not the primary guardrail.
     */
    fun prepareWorkout() {
        viewModelScope.launch {
            val state = _uiState.value
            val routine = state.routine
            val day = routine?.days?.getOrNull(state.selectedDayIndex)

            if (routine == null || day == null) {
                _uiState.update { it.copy(errorMessage = "No routine day selected.") }
                return@launch
            }

            val planned = day.exercises.mapNotNull { routineExercise ->
                val masterExercise = masterExerciseRepository.findByName(routineExercise.exerciseName)
                    ?: return@mapNotNull null
                PlannedExercise(
                    exercise = masterExercise,
                    targetSets = routineExercise.sets,
                    repRangeLow = routineExercise.repRangeLow,
                    repRangeHigh = routineExercise.repRangeHigh,
                    targetRir = routineExercise.targetRir
                )
            }

            if (planned.size != day.exercises.size) {
                _uiState.update {
                    it.copy(errorMessage = "Some exercises in this routine couldn't be resolved — try regenerating.")
                }
                return@launch
            }

            _uiState.update {
                it.copy(plannedExercisesForWorkout = planned, selectedDayName = day.dayName)
            }
        }
    }

    /** Call after navigating away, to reset the one-shot payload so it doesn't re-fire on recomposition. */
    fun onNavigatedToWorkout() {
        _uiState.update { it.copy(plannedExercisesForWorkout = null) }
    }

    class Factory(
        private val cloudAiRepository: CloudAiRepository,
        private val masterExerciseRepository: MasterExerciseRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RoutineViewModel(cloudAiRepository, masterExerciseRepository) as T
        }
    }
}
