package com.autofit.presentation.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.routine.RoutineIssue
import com.autofit.domain.routine.addDay
import com.autofit.domain.routine.addExercises
import com.autofit.domain.routine.defaultRoutineExercise
import com.autofit.domain.routine.insertExerciseAt
import com.autofit.domain.routine.moveExerciseTo
import com.autofit.domain.routine.removeDay
import com.autofit.domain.routine.removeExercise
import com.autofit.domain.routine.renameDay
import com.autofit.domain.routine.updateExercise
import com.autofit.domain.routine.validateRoutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The last swipe-deleted exercise, kept so the Snackbar can offer Undo. [token] makes each deletion distinct. */
data class RemovedExercise(val token: Long, val dayIndex: Int, val index: Int, val exercise: RoutineExercise)

data class RoutineEditorUiState(
    val isLoading: Boolean = true,
    val draft: GeneratedRoutine = blankRoutine(),
    val selectedDayIndex: Int = 0,
    val isDirty: Boolean = false,
    val issues: List<RoutineIssue> = emptyList(),
    val isSaving: Boolean = false,
    /** One-shot: true after a successful save, the screen then navigates back. */
    val saved: Boolean = false,
    /** Whole library, for the picker; filtering by equipment happens in [availableEquipment] terms there. */
    val allExercises: List<MasterExercise> = emptyList(),
    val availableEquipment: Set<Equipment> = Equipment.entries.toSet(),
    val errorMessage: String? = null,
    val lastRemoved: RemovedExercise? = null
)

private fun blankRoutine() = GeneratedRoutine(
    routineName = "My Routine",
    days = listOf(RoutineDay(dayName = "Day 1", exercises = emptyList()))
)

/**
 * Holds the routine being built as an immutable [GeneratedRoutine]. No AI is involved: exercises are
 * picked from the master library, so every name is valid by construction.
 */
class RoutineEditorViewModel(
    private val editExisting: Boolean,
    private val routineRepository: RoutineRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutineEditorUiState())
    val uiState: StateFlow<RoutineEditorUiState> = _uiState.asStateFlow()

    private var original: GeneratedRoutine = blankRoutine()

    init {
        viewModelScope.launch {
            // Edit mode: read the active routine ONCE; a blank draft if there is none.
            val loaded = if (editExisting) routineRepository.observeActiveRoutine().first() else null
            original = loaded ?: blankRoutine()

            val profile = profileRepository.observeProfile().first()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    draft = original,
                    allExercises = masterExerciseRepository.getAll().sortedBy { m -> m.name.lowercase() },
                    // No profile -> treat as GYM (everything available).
                    availableEquipment = profile?.availableEquipment ?: Equipment.entries.toSet()
                )
            }
        }
    }

    // ---------------------------------------------------------------- draft edits

    fun onRoutineNameChanged(name: String) = edit { it.copy(routineName = name) }

    fun selectDay(index: Int) {
        _uiState.update { it.copy(selectedDayIndex = index.coerceIn(0, (it.draft.days.size - 1).coerceAtLeast(0))) }
    }

    fun addDay() {
        val state = _uiState.value
        if (state.draft.days.size >= AutoFitConstants.BUILDER_MAX_DAYS) return
        editSelecting({ it.addDay("Day ${state.draft.days.size + 1}") }) { updated, _ -> updated.days.lastIndex }
    }

    fun renameSelectedDay(name: String) = edit { it.renameDay(_uiState.value.selectedDayIndex, name) }

    fun deleteSelectedDay() {
        editSelecting({ it.removeDay(_uiState.value.selectedDayIndex) }) { updated, current ->
            current.coerceIn(0, (updated.days.size - 1).coerceAtLeast(0))
        }
    }

    fun addExercises(masters: List<MasterExercise>) {
        val day = _uiState.value.selectedDayIndex
        edit { it.addExercises(day, masters.map(::defaultRoutineExercise)) }
    }

    private var removalCounter = 0L

    /** Swipe-delete. Draft only; the removed exercise is remembered for [undoRemove]. */
    fun removeExercise(exerciseIndex: Int) {
        val dayIndex = _uiState.value.selectedDayIndex
        val exercise = _uiState.value.draft.days.getOrNull(dayIndex)?.exercises?.getOrNull(exerciseIndex) ?: return
        edit { it.removeExercise(dayIndex, exerciseIndex) }
        _uiState.update { it.copy(lastRemoved = RemovedExercise(++removalCounter, dayIndex, exerciseIndex, exercise)) }
    }

    /** Restores the last swipe-deleted exercise at its old index. */
    fun undoRemove() {
        val removed = _uiState.value.lastRemoved ?: return
        edit { it.insertExerciseAt(removed.dayIndex, removed.index, removed.exercise) }
        _uiState.update { it.copy(lastRemoved = null) }
    }

    fun moveExerciseTo(fromIndex: Int, toIndex: Int) =
        edit { it.moveExerciseTo(_uiState.value.selectedDayIndex, fromIndex, toIndex) }

    fun setSets(exerciseIndex: Int, sets: Int) = changeExercise(exerciseIndex) {
        it.copy(sets = sets.coerceIn(AutoFitConstants.BUILDER_MIN_SETS, AutoFitConstants.BUILDER_MAX_SETS))
    }

    /** Keeps low <= high: raising low past high drags high up with it. */
    fun setRepLow(exerciseIndex: Int, low: Int) = changeExercise(exerciseIndex) {
        val newLow = low.coerceIn(AutoFitConstants.BUILDER_MIN_REPS, AutoFitConstants.BUILDER_MAX_REPS)
        it.copy(repRangeLow = newLow, repRangeHigh = maxOf(it.repRangeHigh, newLow))
    }

    /** Keeps low <= high: lowering high past low drags low down with it. */
    fun setRepHigh(exerciseIndex: Int, high: Int) = changeExercise(exerciseIndex) {
        val newHigh = high.coerceIn(AutoFitConstants.BUILDER_MIN_REPS, AutoFitConstants.BUILDER_MAX_REPS)
        it.copy(repRangeHigh = newHigh, repRangeLow = minOf(it.repRangeLow, newHigh))
    }

    fun setTargetRir(exerciseIndex: Int, rir: Float) = changeExercise(exerciseIndex) {
        it.copy(targetRir = rir.coerceIn(0f, AutoFitConstants.BUILDER_MAX_TARGET_RIR))
    }

    private fun changeExercise(exerciseIndex: Int, transform: (RoutineExercise) -> RoutineExercise) {
        val dayIndex = _uiState.value.selectedDayIndex
        val current = _uiState.value.draft.days.getOrNull(dayIndex)?.exercises?.getOrNull(exerciseIndex) ?: return
        edit { it.updateExercise(dayIndex, exerciseIndex, transform(current)) }
    }

    // ----------------------------------------------------------------------- save

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return

        // Names are trimmed before validating so " Day 1 " and "day 1" collide as the user would expect.
        val candidate = state.draft.copy(
            routineName = state.draft.routineName.trim(),
            days = state.draft.days.map { it.copy(dayName = it.dayName.trim()) }
        )
        val issues = validateRoutine(candidate)
        if (issues.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    issues = issues,
                    selectedDayIndex = issues.firstNotNullOfOrNull { issue -> issue.dayIndex } ?: it.selectedDayIndex
                )
            }
            return
        }

        _uiState.update { it.copy(isSaving = true, issues = emptyList(), errorMessage = null) }
        viewModelScope.launch {
            try {
                // Same call AI generation uses: replaces the active routine.
                routineRepository.saveAsActive(candidate)
                _uiState.update { it.copy(isSaving = false, saved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = e.message ?: "Could not save the routine") }
            }
        }
    }

    // -------------------------------------------------------------------- helpers

    private fun edit(transform: (GeneratedRoutine) -> GeneratedRoutine) = editSelecting(transform) { _, current -> current }

    /** Applies [transform] and lets [newSelectedDay] (updated draft, current index) pick the selected tab. */
    private fun editSelecting(
        transform: (GeneratedRoutine) -> GeneratedRoutine,
        newSelectedDay: (GeneratedRoutine, Int) -> Int
    ) {
        _uiState.update { state ->
            val updated = transform(state.draft)
            state.copy(
                draft = updated,
                selectedDayIndex = newSelectedDay(updated, state.selectedDayIndex),
                isDirty = updated != original,
                issues = emptyList() // stale after any change; Save recomputes them
            )
        }
    }

    class Factory(
        private val editExisting: Boolean,
        private val routineRepository: RoutineRepository,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val profileRepository: ProfileRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RoutineEditorViewModel(editExisting, routineRepository, masterExerciseRepository, profileRepository) as T
    }
}
