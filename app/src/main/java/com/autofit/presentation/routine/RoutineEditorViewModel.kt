package com.autofit.presentation.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.presentation.library.ExerciseDraft
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.UserProfile
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.routine.RoutineIssue
import com.autofit.domain.routine.RoutineLibrary
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SaveResult
import com.autofit.domain.routine.addDay
import com.autofit.domain.routine.moveDay
import com.autofit.domain.routine.addExercises
import com.autofit.domain.routine.defaultRoutineExercise
import com.autofit.domain.routine.insertExerciseAt
import com.autofit.domain.routine.moveExerciseTo
import com.autofit.domain.routine.removeDay
import com.autofit.domain.routine.removeExercise
import com.autofit.domain.routine.renameDay
import com.autofit.domain.routine.updateExercise
import com.autofit.domain.routine.validateRoutineStructure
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
    val availableEquipment: Set<Equipment> = Equipment.GYM_ALL,
    /** For the gentle reminders (experience, goal, daily activity); null when there is no profile yet. */
    val profile: UserProfile? = null,
    val errorMessage: String? = null,
    val lastRemoved: RemovedExercise? = null,
    /** Set after saving a NEW routine, so the Routine tab can ask "Make it active?". */
    val created: SaveResult? = null,
    val createdName: String = "",
    /** NEW = blank builder, EDIT = a saved routine, HISTORY = an unsaved draft built from the user's history. */
    val mode: EditorMode = EditorMode.NEW
) {
    /** The draft was built from the user's history and is not saved yet. */
    val isFromHistory: Boolean get() = mode == EditorMode.HISTORY
}

enum class EditorMode { NEW, EDIT, HISTORY }

/** "New routine" / "Edit routine" / "Review your routine". */
fun editorTitle(mode: EditorMode): String = when (mode) {
    EditorMode.NEW -> "New routine"
    EditorMode.EDIT -> "Edit routine"
    EditorMode.HISTORY -> "Review your routine"
}

/**
 * Gentle reminders need something to judge: never in NEW mode, and not for an empty draft (it only produced
 * "Chest (0, aim for 12-18)" for every group).
 */
fun showGentleReminders(mode: EditorMode, draft: GeneratedRoutine): Boolean =
    mode != EditorMode.NEW && draft.days.any { it.exercises.isNotEmpty() }

/** The selected day after moving [from] to [to]: it follows the moved day; an out-of-range move changes nothing. */
fun selectionAfterDayMove(from: Int, to: Int, dayCount: Int, current: Int): Int =
    if (from in 0 until dayCount && to in 0 until dayCount) {
        when {
            current == from -> to
            from < to && current in (from + 1)..to -> current - 1
            from > to && current in to until from -> current + 1
            else -> current
        }
    } else current

private fun blankRoutine() = GeneratedRoutine(
    routineName = "My routine",
    days = listOf(RoutineDay(dayName = "Day 1", exercises = emptyList()))
)

/**
 * Holds the routine being built as an immutable [GeneratedRoutine]. No AI is involved: exercises are
 * picked from the master library, so every name is valid by construction.
 */
class RoutineEditorViewModel(
    /** The routine being edited, or null to build a new one. */
    private val routineId: Long?,
    private val routineRepository: RoutineRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val profileRepository: ProfileRepository,
    private val customExercises: CustomExerciseManager,
    /** An unsaved draft to review (from "From my history"); only used for a NEW routine. */
    private val initialDraft: GeneratedRoutine? = null
) : ViewModel() {

    private val library = RoutineLibrary(routineRepository)
    private val _uiState = MutableStateFlow(RoutineEditorUiState())
    val uiState: StateFlow<RoutineEditorUiState> = _uiState.asStateFlow()

    private var original: GeneratedRoutine = blankRoutine()

    init {
        viewModelScope.launch {
            // Edit mode: read that routine ONCE; a blank draft for a new one.
            val loaded = routineId?.let { routineRepository.getRoutine(it) }?.routine
            original = loaded ?: blankRoutine()
            // A history draft is shown as the starting point but compared with a BLANK routine, so it counts as unsaved
            // work: Back asks "Discard changes?" and nothing is saved until the user taps Save.
            val fromHistory = loaded == null && initialDraft != null
            val start = if (fromHistory) requireNotNull(initialDraft) else original

            val profile = profileRepository.observeProfile().first()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    draft = start,
                    isDirty = start != original,
                    mode = when {
                        loaded != null -> EditorMode.EDIT
                        fromHistory -> EditorMode.HISTORY
                        else -> EditorMode.NEW
                    },
                    allExercises = masterExerciseRepository.getAll().sortedBy { m -> m.name.lowercase() },
                    // No profile -> treat as GYM (everything available).
                    availableEquipment = profile?.availableEquipment ?: Equipment.GYM_ALL,
                    profile = profile
                )
            }
        }
    }

    /** Creates a custom exercise from the picker; on success it joins the picker list at once. */
    suspend fun createCustomExercise(draft: ExerciseDraft): CustomExerciseResult =
        customExercises.create(draft.name, draft.muscleGroup, draft.required, draft.isCompound, draft.trackingType).also { result ->
            if (result is CustomExerciseResult.Saved) {
                _uiState.update { it.copy(allExercises = (it.allExercises + result.exercise).sortedBy { e -> e.name.lowercase() }) }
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

    /** Moves the selected day one place earlier (-1) or later (+1); the selection follows it. */
    fun moveSelectedDay(delta: Int) {
        val from = _uiState.value.selectedDayIndex
        moveDay(from, from + delta)
    }

    /** Drag-drop and the menu both land here. Exercises travel with their day. */
    fun moveDay(from: Int, to: Int) {
        editSelecting({ it.moveDay(from, to) }) { updated, current ->
            selectionAfterDayMove(from, to, updated.days.size, current)
        }
    }

    fun deleteSelectedDay() {
        editSelecting({ it.removeDay(_uiState.value.selectedDayIndex) }) { updated, current ->
            current.coerceIn(0, (updated.days.size - 1).coerceAtLeast(0))
        }
    }

    fun addExercises(masters: List<MasterExercise>) {
        val day = _uiState.value.selectedDayIndex
        // At most one cardio item per day: say so instead of silently skipping the extra one.
        val cardioRoom = (AutoFitConstants.CARDIO_MAX_PER_DAY -
            (_uiState.value.draft.days.getOrNull(day)?.exercises?.count { it.isCardio } ?: 0)).coerceAtLeast(0)
        val blocked = masters.count { it.isCardio } > cardioRoom
        edit { it.addExercises(day, masters.map(::defaultRoutineExercise)) }
        if (blocked) _uiState.update { it.copy(errorMessage = "Only one cardio exercise per day.") }
    }

    fun setMinutes(exerciseIndex: Int, minutes: Int) = changeExercise(exerciseIndex) {
        it.copy(minutes = minutes.coerceIn(AutoFitConstants.CARDIO_MIN_MINUTES, AutoFitConstants.CARDIO_MAX_ITEM_MINUTES))
    }

    fun setEffort(exerciseIndex: Int, effort: CardioEffort) = changeExercise(exerciseIndex) { it.copy(effort = effort) }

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
        // The same hard rules as an AI routine, except the day count: a custom routine may have any number of days.
        val issues = validateRoutineStructure(candidate, expectedDays = null)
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
                if (routineId != null) {
                    routineRepository.update(routineId, candidate)
                    _uiState.update { it.copy(isSaving = false, saved = true) }
                } else {
                    // A NEW routine: nothing is overwritten. It becomes active only if none is (else the Routine tab asks).
                    val result = library.saveNew(candidate, RoutineSource.CUSTOM, activate = false)
                    _uiState.update { it.copy(isSaving = false, saved = true, created = result, createdName = candidate.routineName) }
                }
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
        private val routineId: Long?,
        private val routineRepository: RoutineRepository,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val profileRepository: ProfileRepository,
        private val customExercises: CustomExerciseManager,
        private val initialDraft: GeneratedRoutine? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RoutineEditorViewModel(routineId, routineRepository, masterExerciseRepository, profileRepository, customExercises, initialDraft) as T
    }
}
