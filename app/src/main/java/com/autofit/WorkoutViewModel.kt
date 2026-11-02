package com.autofit.presentation.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.overload.CalculateProgressiveOverloadUseCase
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One exercise as prescribed by the active routine day, before any performance history is applied. */
data class PlannedExercise(
    val exercise: MasterExercise,
    val targetSets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float
)

data class LoggedSetUiModel(
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    val rirAchieved: Float
)

data class ActiveExerciseUiState(
    val exercise: MasterExercise,
    val targetSets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float,
    /** Null when this exercise has no logged history — see [isFirstTimeExercise]. */
    val recommendedWeightKg: Float?,
    val isFirstTimeExercise: Boolean,
    val overloadRationale: String,
    val loggedSets: List<LoggedSetUiModel> = emptyList(),
    val isSwapping: Boolean = false,
    val swapError: String? = null
)

data class WorkoutUiState(
    val isLoading: Boolean = true,
    val workoutId: Long? = null,
    val routineDayName: String = "",
    val exercises: List<ActiveExerciseUiState> = emptyList(),
    val isCompleted: Boolean = false,
    val errorMessage: String? = null
)

class WorkoutViewModel(
    private val routineDayName: String,
    private val plannedExercises: List<PlannedExercise>,
    private val experienceLevel: ExperienceLevel,
    private val workoutRepository: WorkoutRepository,
    private val readinessRepository: ReadinessRepository,
    private val cloudAiRepository: CloudAiRepository,
    private val calculateOverload: CalculateProgressiveOverloadUseCase = CalculateProgressiveOverloadUseCase()
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutUiState())
    val uiState: StateFlow<WorkoutUiState> = _uiState.asStateFlow()

    /**
     * Read once at session start from [ReadinessRepository]. Defaults to
     * YELLOW (maintain, don't progress) — NOT green — if readiness hasn't
     * been evaluated yet today, since assuming full recovery with no data
     * would be the unsafe direction to fail in.
     */
    private var readinessLevel: ReadinessLevel = ReadinessLevel.YELLOW

    init {
        viewModelScope.launch {
            readinessLevel = readinessRepository.getLatestAssessment()?.assessment?.level ?: ReadinessLevel.YELLOW

            val workoutId = workoutRepository.startWorkout(routineDayName)
            val exerciseStates = plannedExercises.map { planned -> buildExerciseState(planned) }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    workoutId = workoutId,
                    routineDayName = routineDayName,
                    exercises = exerciseStates
                )
            }
        }
    }

    private suspend fun buildExerciseState(planned: PlannedExercise): ActiveExerciseUiState {
        val log = workoutRepository.buildPerformanceLogForExercise(
            exerciseId = planned.exercise.id,
            exerciseName = planned.exercise.name,
            targetRir = planned.targetRir,
            experienceLevel = experienceLevel
        )
        val (weight, rationale, isFirstTime) = resolvePrescription(log)

        return ActiveExerciseUiState(
            exercise = planned.exercise,
            targetSets = planned.targetSets,
            repRangeLow = planned.repRangeLow,
            repRangeHigh = planned.repRangeHigh,
            targetRir = planned.targetRir,
            recommendedWeightKg = weight,
            isFirstTimeExercise = isFirstTime,
            overloadRationale = rationale
        )
    }

    /** Null log (never performed before) -> no auto-computed weight, ask the user to set a starting point instead. */
    private fun resolvePrescription(log: PerformanceLog?): Triple<Float?, String, Boolean> {
        if (log == null) {
            return Triple(null, "No previous data for this exercise — enter your starting weight.", true)
        }
        val recommendation = calculateOverload(log, readinessLevel)
        return Triple(recommendation.recommendedWeightKg, recommendation.rationale, false)
    }

    fun logSet(exerciseIndex: Int, weightKg: Float, reps: Int, rirAchieved: Float) {
        val workoutId = _uiState.value.workoutId ?: return
        val exerciseState = _uiState.value.exercises.getOrNull(exerciseIndex) ?: return

        viewModelScope.launch {
            val nextSetNumber = exerciseState.loggedSets.size + 1
            workoutRepository.logSet(
                workoutId = workoutId,
                exerciseId = exerciseState.exercise.id,
                setNumber = nextSetNumber,
                weightKg = weightKg,
                reps = reps,
                rirAchieved = rirAchieved
            )
            updateExercise(exerciseIndex) { state ->
                state.copy(loggedSets = state.loggedSets + LoggedSetUiModel(nextSetNumber, weightKg, reps, rirAchieved))
            }
        }
    }

    /**
     * Invokes the cache-first Cloud AI swap engine. The UI never knows or
     * cares whether the result came from Room cache or a live network
     * call — [CloudAiRepository.getExerciseSwap] hides that entirely.
     * On success, the new exercise's OWN history is re-fetched and a
     * fresh overload prescription computed for it — a swapped exercise
     * should never inherit the old exercise's target weight.
     */
    fun swapExercise(exerciseIndex: Int) {
        val current = _uiState.value.exercises.getOrNull(exerciseIndex) ?: return

        viewModelScope.launch {
            updateExercise(exerciseIndex) { it.copy(isSwapping = true, swapError = null) }

            when (val outcome = cloudAiRepository.getExerciseSwap(current.exercise)) {
                is AiOutcome.Success -> {
                    val newExercise = outcome.data
                    val newLog = workoutRepository.buildPerformanceLogForExercise(
                        exerciseId = newExercise.id,
                        exerciseName = newExercise.name,
                        targetRir = current.targetRir,
                        experienceLevel = experienceLevel
                    )
                    val (weight, rationale, isFirstTime) = resolvePrescription(newLog)

                    updateExercise(exerciseIndex) {
                        it.copy(
                            exercise = newExercise,
                            recommendedWeightKg = weight,
                            overloadRationale = rationale,
                            isFirstTimeExercise = isFirstTime,
                            isSwapping = false,
                            loggedSets = emptyList() // fresh exercise this session, nothing logged for it yet
                        )
                    }
                }
                is AiOutcome.Failure -> {
                    updateExercise(exerciseIndex) { it.copy(isSwapping = false, swapError = outcome.message) }
                }
            }
        }
    }

    fun completeWorkout() {
        val workoutId = _uiState.value.workoutId ?: return
        viewModelScope.launch {
            workoutRepository.completeWorkout(workoutId)
            _uiState.update { it.copy(isCompleted = true) }
        }
    }

    private fun updateExercise(index: Int, transform: (ActiveExerciseUiState) -> ActiveExerciseUiState) {
        _uiState.update { state ->
            val updated = state.exercises.toMutableList()
            updated.getOrNull(index)?.let { updated[index] = transform(it) }
            state.copy(exercises = updated)
        }
    }

    class Factory(
        private val routineDayName: String,
        private val plannedExercises: List<PlannedExercise>,
        private val experienceLevel: ExperienceLevel,
        private val workoutRepository: WorkoutRepository,
        private val readinessRepository: ReadinessRepository,
        private val cloudAiRepository: CloudAiRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkoutViewModel(
                routineDayName = routineDayName,
                plannedExercises = plannedExercises,
                experienceLevel = experienceLevel,
                workoutRepository = workoutRepository,
                readinessRepository = readinessRepository,
                cloudAiRepository = cloudAiRepository
            ) as T
        }
    }
}
