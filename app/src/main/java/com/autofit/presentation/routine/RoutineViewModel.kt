package com.autofit.presentation.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.presentation.common.userMessage
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.presentation.workout.PlannedExercise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RoutineUiState(
    val isLoading: Boolean = false,
    /** False until Room has answered once, so we show a spinner instead of flashing the Generate button. */
    val hasLoadedSavedRoutine: Boolean = false,
    val routine: GeneratedRoutine? = null,
    val selectedDayIndex: Int = 0,
    val errorMessage: String? = null,
    /** One-shot navigation payload; see prepareWorkout / onNavigatedToWorkout. */
    val plannedExercisesForWorkout: List<PlannedExercise>? = null,
    val selectedDayName: String = "",
    /** routineDayName -> latest completed-workout millis; absent means never done. */
    val lastDoneByDay: Map<String, Long> = emptyMap()
)

class RoutineViewModel(
    private val cloudAiRepository: CloudAiRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val routineRepository: RoutineRepository,
    private val workoutRepository: WorkoutRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutineUiState())
    val uiState: StateFlow<RoutineUiState> = _uiState.asStateFlow()

    init {
        // The saved routine in Room is the single source of truth for what the screen shows.
        viewModelScope.launch {
            // Flow, so cards refresh after a workout finishes and we navigate back.
            workoutRepository.observeLastDoneByDay().collect { map ->
                _uiState.update { it.copy(lastDoneByDay = map) }
            }
        }
        viewModelScope.launch {
            routineRepository.observeActiveRoutine().collect { saved ->
                _uiState.update { state ->
                    val lastIndex = ((saved?.days?.size ?: 1) - 1).coerceAtLeast(0)
                    state.copy(
                        routine = saved,
                        hasLoadedSavedRoutine = true,
                        selectedDayIndex = state.selectedDayIndex.coerceIn(0, lastIndex)
                    )
                }
            }
        }
    }

    fun generateRoutine(profile: UserProfile) {
        // Guards against double taps: every call here costs an API request.
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            when (val outcome = cloudAiRepository.generateRoutine(profile)) {
                is AiOutcome.Success -> {
                    // Already guardrail-validated. Replaces the old routine only on success,
                    // so a failed regenerate never wipes the user's current plan.
                    routineRepository.saveAsActive(outcome.data)
                    _uiState.update { it.copy(isLoading = false, selectedDayIndex = 0) }
                }
                is AiOutcome.Failure -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = outcome.reason.userMessage()) }
                }
            }
        }
    }

    fun selectDay(index: Int) {
        _uiState.update { it.copy(selectedDayIndex = index) }
    }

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

    fun onNavigatedToWorkout() {
        _uiState.update { it.copy(plannedExercisesForWorkout = null) }
    }

    class Factory(
        private val cloudAiRepository: CloudAiRepository,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val routineRepository: RoutineRepository,
        private val workoutRepository: WorkoutRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RoutineViewModel(cloudAiRepository, masterExerciseRepository, routineRepository, workoutRepository) as T
        }
    }
}
