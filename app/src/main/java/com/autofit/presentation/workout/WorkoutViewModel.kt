package com.autofit.presentation.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.overload.CalculateProgressiveOverloadUseCase
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.SetInputResult
import com.autofit.domain.workout.adjustRestSeconds
import com.autofit.domain.workout.defaultRestSeconds
import com.autofit.domain.workout.parseSetInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** One exercise as prescribed by the active routine day, before any performance history is applied. */
data class PlannedExercise(
    val exercise: MasterExercise,
    val targetSets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float
)

data class ActiveExerciseUiState(
    val exercise: MasterExercise,
    val targetSets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float,
    /** Null when this exercise has no logged history — see [isFirstTimeExercise]. */
    val recommendedWeightKg: Float?,
    val recommendedReps: Int?,
    val isFirstTimeExercise: Boolean,
    val overloadRationale: String,
    val rows: List<SetRowUiState>,
    val restSeconds: Int,
    val isSwapping: Boolean = false,
    val swapError: String? = null
)

/** Timestamp-based so it stays correct across screen-off; never a decrementing counter. */
data class RestTimerState(
    val exerciseIndex: Int,
    val setNumber: Int,
    val endsAtMillis: Long,
    val totalSeconds: Int
)

data class WorkoutUiState(
    val isLoading: Boolean = true,
    val workoutId: Long? = null,
    val routineDayName: String = "",
    val startedAtMillis: Long = 0L,
    /** The level that drove this session's load prescriptions. */
    val readinessLevel: ReadinessLevel = ReadinessLevel.YELLOW,
    /** False when readiness wasn't checked today and [readinessLevel] is just the YELLOW default. */
    val readinessEvaluatedToday: Boolean = false,
    val exercises: List<ActiveExerciseUiState> = emptyList(),
    val restTimer: RestTimerState? = null,
    /** Non-null while the "N sets aren't ticked" dialog is showing. */
    val untickedConfirmCount: Int? = null,
    /** Finish pressed with zero ticked sets: leave without completing the workout. */
    val leaveWithoutSaving: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null
)

private data class Prescription(
    val weightKg: Float?,
    val reps: Int?,
    val rationale: String,
    val isFirstTime: Boolean
)

class WorkoutViewModel(
    private val routineDayName: String,
    private val plannedExercises: List<PlannedExercise>,
    private val experienceLevel: ExperienceLevel,
    private val workoutRepository: WorkoutRepository,
    private val readinessRepository: ReadinessRepository,
    private val cloudAiRepository: CloudAiRepository,
    private val restAlert: RestAlert,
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

    private var restJob: Job? = null

    /** Serialises log/unlog writes so a fast tick-untick can never reorder in the database. */
    private val writeMutex = Mutex()

    init {
        viewModelScope.launch {
            // TODAY only: an older day's GREEN must never drive load increases. No assessment today -> YELLOW.
            val today = readinessRepository.getAssessmentForDate(LocalDate.now())
            readinessLevel = today?.assessment?.level ?: ReadinessLevel.YELLOW
            val evaluatedToday = today != null

            val startedAt = System.currentTimeMillis()
            val workoutId = workoutRepository.startWorkout(routineDayName)
            val exerciseStates = plannedExercises.map { planned -> buildExerciseState(planned, workoutId) }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    workoutId = workoutId,
                    routineDayName = routineDayName,
                    startedAtMillis = startedAt,
                    readinessLevel = readinessLevel,
                    readinessEvaluatedToday = evaluatedToday,
                    exercises = exerciseStates
                )
            }
        }
    }

    private suspend fun buildExerciseState(planned: PlannedExercise, workoutId: Long): ActiveExerciseUiState {
        return buildStateFor(
            exercise = planned.exercise,
            targetSets = planned.targetSets,
            repRangeLow = planned.repRangeLow,
            repRangeHigh = planned.repRangeHigh,
            targetRir = planned.targetRir,
            workoutId = workoutId
        )
    }

    /** Prescription + previous-session sets + fresh rows for [exercise]. Used at start and after a swap. */
    private suspend fun buildStateFor(
        exercise: MasterExercise,
        targetSets: Int,
        repRangeLow: Int,
        repRangeHigh: Int,
        targetRir: Float,
        workoutId: Long
    ): ActiveExerciseUiState {
        val log = workoutRepository.buildPerformanceLogForExercise(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            targetRir = targetRir,
            experienceLevel = experienceLevel
        )
        val prescription = resolvePrescription(log)
        val previous = workoutRepository.getPreviousSessionSets(exercise.id, workoutId)

        return ActiveExerciseUiState(
            exercise = exercise,
            targetSets = targetSets,
            repRangeLow = repRangeLow,
            repRangeHigh = repRangeHigh,
            targetRir = targetRir,
            recommendedWeightKg = prescription.weightKg,
            recommendedReps = prescription.reps,
            isFirstTimeExercise = prescription.isFirstTime,
            overloadRationale = prescription.rationale,
            rows = buildInitialRows(
                targetSets = targetSets,
                recommendedWeightKg = prescription.weightKg,
                recommendedReps = prescription.reps,
                repRangeLow = repRangeLow,
                targetRir = targetRir,
                previous = previous
            ),
            restSeconds = defaultRestSeconds(exercise.isCompound)
        )
    }

    /** Null log (never performed before) -> no auto-computed weight, ask the user to set a starting point instead. */
    private fun resolvePrescription(log: PerformanceLog?): Prescription {
        if (log == null) {
            return Prescription(null, null, "No previous data for this exercise — enter your starting weight.", true)
        }
        val recommendation: OverloadRecommendation = calculateOverload(log, readinessLevel)
        return Prescription(recommendation.recommendedWeightKg, recommendation.recommendedReps, recommendation.rationale, false)
    }

    // ---------------------------------------------------------------- set rows

    fun onSetFieldChanged(exerciseIndex: Int, setNumber: Int, field: SetField, text: String) {
        updateRow(exerciseIndex, setNumber) { row ->
            if (row.isDone) {
                row
            } else {
                val edited = when (field) {
                    SetField.WEIGHT -> row.copy(kgText = text)
                    SetField.REPS -> row.copy(repsText = text)
                    SetField.RIR -> row.copy(rirText = text)
                }
                edited.copy(errorField = null)
            }
        }
    }

    fun onToggleSet(exerciseIndex: Int, setNumber: Int) {
        val state = _uiState.value
        val workoutId = state.workoutId ?: return
        val exerciseState = state.exercises.getOrNull(exerciseIndex) ?: return
        val row = exerciseState.rows.firstOrNull { it.setNumber == setNumber } ?: return
        val exerciseId = exerciseState.exercise.id

        if (row.isDone) {
            // UNTICK = undo: remove the saved set and stop its rest timer.
            updateRow(exerciseIndex, setNumber) { it.copy(isDone = false) }
            if (state.restTimer?.exerciseIndex == exerciseIndex && state.restTimer.setNumber == setNumber) {
                cancelRest()
            }
            viewModelScope.launch {
                writeMutex.withLock { workoutRepository.unlogSet(workoutId, exerciseId, setNumber) }
            }
            return
        }

        val allowBlankWeight = exerciseState.exercise.equipmentType.equals("Bodyweight", ignoreCase = true)
        val parsed = parseSetInput(row.kgText, row.repsText, row.rirText, allowBlankWeight)
        if (parsed is SetInputResult.Invalid) {
            updateRow(exerciseIndex, setNumber) { it.copy(errorField = parsed.field) }
            return
        }
        parsed as SetInputResult.Valid

        updateExercise(exerciseIndex) { ex ->
            ex.copy(
                rows = ex.rows.map { r ->
                    when {
                        r.setNumber == setNumber -> r.copy(isDone = true, errorField = null)
                        // Carry the weight forward so the user types it once per exercise.
                        r.setNumber > setNumber && !r.isDone && r.kgText.isBlank() ->
                            r.copy(kgText = formatNumber(parsed.weightKg))
                        else -> r
                    }
                }
            )
        }
        startRest(exerciseIndex, setNumber, exerciseState.restSeconds)

        viewModelScope.launch {
            writeMutex.withLock {
                workoutRepository.logSet(
                    workoutId = workoutId,
                    exerciseId = exerciseId,
                    setNumber = setNumber,
                    weightKg = parsed.weightKg,
                    reps = parsed.reps,
                    rirAchieved = parsed.rir,
                    targetRir = exerciseState.targetRir
                )
            }
        }
    }

    fun onAddSet(exerciseIndex: Int) {
        updateExercise(exerciseIndex) { ex ->
            val last = ex.rows.lastOrNull()
            val newRow = SetRowUiState(
                setNumber = ex.rows.size + 1,
                kgText = last?.kgText ?: "",
                repsText = last?.repsText ?: ex.repRangeLow.toString(),
                rirText = last?.rirText ?: formatNumber(ex.targetRir)
            )
            ex.copy(rows = ex.rows + newRow)
        }
    }

    fun onRemoveLastSet(exerciseIndex: Int) {
        updateExercise(exerciseIndex) { ex ->
            if (ex.rows.size > 1 && ex.rows.last().isDone.not()) ex.copy(rows = ex.rows.dropLast(1)) else ex
        }
    }

    // -------------------------------------------------------------- rest timer

    private fun startRest(exerciseIndex: Int, setNumber: Int, totalSeconds: Int) {
        val endsAt = System.currentTimeMillis() + totalSeconds * 1000L
        _uiState.update { it.copy(restTimer = RestTimerState(exerciseIndex, setNumber, endsAt, totalSeconds)) }
        scheduleRestEnd(endsAt)
    }

    private fun scheduleRestEnd(endsAtMillis: Long) {
        restJob?.cancel()
        restJob = viewModelScope.launch {
            delay((endsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L))
            restAlert.onRestFinished()
            _uiState.update { it.copy(restTimer = null) }
        }
    }

    private fun cancelRest() {
        restJob?.cancel()
        restJob = null
        _uiState.update { it.copy(restTimer = null) }
    }

    fun onSkipRest() = cancelRest()

    /** Adjusts the RUNNING timer only (±[com.autofit.domain.common.AutoFitConstants.REST_STEP_SECONDS] from the UI). */
    fun onAdjustRest(deltaSeconds: Int) {
        val timer = _uiState.value.restTimer ?: return
        val newTotal = adjustRestSeconds(timer.totalSeconds, deltaSeconds)
        val appliedDelta = newTotal - timer.totalSeconds
        val updated = timer.copy(totalSeconds = newTotal, endsAtMillis = timer.endsAtMillis + appliedDelta * 1000L)
        _uiState.update { it.copy(restTimer = updated) }
        scheduleRestEnd(updated.endsAtMillis)
    }

    /** Changes this exercise's rest time (all its dividers and future added sets), clamped to the allowed range. */
    fun onSetRestSeconds(exerciseIndex: Int, seconds: Int) {
        updateExercise(exerciseIndex) { it.copy(restSeconds = adjustRestSeconds(seconds, 0)) }
    }

    // -------------------------------------------------------------------- swap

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
        val workoutId = _uiState.value.workoutId ?: return
        // Logged sets belong to the old exercise, so swapping is only allowed before anything is ticked.
        if (current.rows.any { it.isDone }) return

        viewModelScope.launch {
            updateExercise(exerciseIndex) { it.copy(isSwapping = true, swapError = null) }

            when (val outcome = cloudAiRepository.getExerciseSwap(current.exercise)) {
                is AiOutcome.Success -> {
                    val fresh = buildStateFor(
                        exercise = outcome.data,
                        targetSets = current.targetSets,
                        repRangeLow = current.repRangeLow,
                        repRangeHigh = current.repRangeHigh,
                        targetRir = current.targetRir,
                        workoutId = workoutId
                    )
                    updateExercise(exerciseIndex) { fresh }
                }
                is AiOutcome.Failure -> {
                    updateExercise(exerciseIndex) { it.copy(isSwapping = false, swapError = outcome.message) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ finish

    fun onFinishClicked() {
        val rows = _uiState.value.exercises.flatMap { it.rows }
        val done = rows.count { it.isDone }
        val notDone = rows.size - done
        when {
            done == 0 -> _uiState.update { it.copy(leaveWithoutSaving = true) } // nothing trained, nothing to complete
            notDone > 0 -> _uiState.update { it.copy(untickedConfirmCount = notDone) }
            else -> completeWorkout()
        }
    }

    fun onConfirmFinish() {
        _uiState.update { it.copy(untickedConfirmCount = null) }
        completeWorkout()
    }

    fun onDismissFinishConfirm() {
        _uiState.update { it.copy(untickedConfirmCount = null) }
    }

    private fun completeWorkout() {
        val workoutId = _uiState.value.workoutId ?: return
        viewModelScope.launch {
            // Wait for any in-flight tick/untick writes so they are not lost.
            writeMutex.withLock { workoutRepository.completeWorkout(workoutId) }
            cancelRest()
            _uiState.update { it.copy(isCompleted = true) }
        }
    }

    // ----------------------------------------------------------------- helpers

    private fun updateRow(exerciseIndex: Int, setNumber: Int, transform: (SetRowUiState) -> SetRowUiState) {
        updateExercise(exerciseIndex) { ex ->
            ex.copy(rows = ex.rows.map { if (it.setNumber == setNumber) transform(it) else it })
        }
    }

    private fun updateExercise(index: Int, transform: (ActiveExerciseUiState) -> ActiveExerciseUiState) {
        _uiState.update { state ->
            val updated = state.exercises.toMutableList()
            updated.getOrNull(index)?.let { updated[index] = transform(it) }
            state.copy(exercises = updated)
        }
    }

    override fun onCleared() {
        restJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val routineDayName: String,
        private val plannedExercises: List<PlannedExercise>,
        private val experienceLevel: ExperienceLevel,
        private val workoutRepository: WorkoutRepository,
        private val readinessRepository: ReadinessRepository,
        private val cloudAiRepository: CloudAiRepository,
        private val restAlert: RestAlert
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkoutViewModel(
                routineDayName = routineDayName,
                plannedExercises = plannedExercises,
                experienceLevel = experienceLevel,
                workoutRepository = workoutRepository,
                readinessRepository = readinessRepository,
                cloudAiRepository = cloudAiRepository,
                restAlert = restAlert
            ) as T
        }
    }
}
