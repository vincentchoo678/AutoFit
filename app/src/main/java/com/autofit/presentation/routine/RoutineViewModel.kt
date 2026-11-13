package com.autofit.presentation.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.routine.DropAction
import com.autofit.domain.routine.RoutineFolder
import com.autofit.domain.routine.RoutineLibrary
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import com.autofit.domain.routine.dropAction
import com.autofit.domain.routine.historyWindowStartMillis
import com.autofit.domain.routine.lastDoneByDay
import com.autofit.domain.routine.lastDoneByRoutine
import com.autofit.domain.settings.SettingsRepository
import com.autofit.presentation.common.routineGenerationMessage
import com.autofit.presentation.workout.PlannedExercise
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A routine just moved by dragging it: the snackbar says "Moved <name> to <targetName>" and offers Undo, which moves it
 * back to [previousFolderId]. [token] makes each move distinct so the snackbar restarts.
 */
data class MovedRoutine(
    val token: Long,
    val routineId: Long,
    val name: String,
    val targetName: String,
    val previousFolderId: Long?
)

/** "Make <name> your active routine?" after a new routine was saved without becoming active. */
data class ActivationPrompt(val routineId: Long, val name: String)

data class RoutineUiState(
    val isLoading: Boolean = false,
    /** False until Room has answered once, so we show a spinner instead of flashing the empty state. */
    val hasLoadedSavedRoutine: Boolean = false,
    /** Every saved routine: the active one first, then newest first. */
    val routines: List<SavedRoutine> = emptyList(),
    /** The routine whose day grid is open (an "Other routine"); null = the active routine. */
    val viewingRoutineId: Long? = null,
    val selectedDayIndex: Int = 0,
    val errorMessage: String? = null,
    /** One-shot navigation payload; see prepareWorkout / onNavigatedToWorkout. */
    val plannedExercisesForWorkout: List<PlannedExercise>? = null,
    val selectedDayName: String = "",
    /** The routine the pending workout belongs to (stored on the workout so "Last done" is per routine). */
    val startRoutineId: Long? = null,
    /** routineDayName -> latest completed-workout millis for the SHOWN routine; absent means never done. */
    val lastDoneByDay: Map<String, Long> = emptyMap(),
    /** Last routine-generation failure, shown on the Generate screen. Cleared when a new attempt starts. */
    val generationFailure: GenerationFailure? = null,
    /** One-shot: set when a generation saved a routine; the Generate screen navigates away and clears it. */
    val generationSucceeded: Boolean = false,
    val activationPrompt: ActivationPrompt? = null,
    /** After deleting the active routine while others exist: ask which one becomes active. */
    val choosingActive: Boolean = false,
    /** Lower-cased exercise name -> library entry, so the preview sheet can show muscle group and equipment. */
    val exerciseInfo: Map<String, MasterExercise> = emptyMap(),
    /** At least one completed workout finished inside the "From my history" window; shows that option. */
    val hasRecentHistory: Boolean = false,
    /** The folders in position order (routine-folders). */
    val folders: List<RoutineFolder> = emptyList(),
    /** routineId -> latest completed-workout millis; absent means never done (the "Last done" line on a card). */
    val lastDoneByRoutine: Map<Long, Long> = emptyMap(),
    /** The "My routines" block (routines in no folder) is collapsed; stored in settings. */
    val myRoutinesCollapsed: Boolean = false,
    /** The last routine moved by drag and drop, offered for Undo for [AutoFitConstants.REMOVE_UNDO_MS]. */
    val lastMove: MovedRoutine? = null
) {
    val active: SavedRoutine? get() = routines.firstOrNull { it.isActive }

    /** Routines filed in no folder: the "My routines" block. */
    val unfiledRoutines: List<SavedRoutine> get() = routines.filter { r -> folders.none { it.id == r.folderId } }

    fun routinesIn(folderId: Long): List<SavedRoutine> = routines.filter { it.folderId == folderId }

    /** The routine on screen: the opened "other" routine, else the active one. */
    val shown: SavedRoutine? get() = routines.firstOrNull { it.id == viewingRoutineId } ?: active

    val routine: GeneratedRoutine? get() = shown?.routine

    val otherRoutines: List<SavedRoutine> get() = routines.filter { it.id != active?.id }
}

data class GenerationFailure(val message: String, val rejectedName: String?)

class RoutineViewModel(
    private val cloudAiRepository: CloudAiRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val routineRepository: RoutineRepository,
    private val historyRepository: HistoryRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val library = RoutineLibrary(routineRepository)
    private val _uiState = MutableStateFlow(RoutineUiState())
    val uiState: StateFlow<RoutineUiState> = _uiState.asStateFlow()

    /** Completed workouts, kept to derive "Last done" for whichever routine is shown (local UI only). */
    private var workouts: List<CompletedWorkout> = emptyList()

    init {
        viewModelScope.launch {
            val info = masterExerciseRepository.getAll().associateBy { it.name.lowercase() }
            _uiState.update { it.copy(exerciseInfo = info) }
        }
        viewModelScope.launch {
            // Flow, so cards refresh after a workout finishes and we navigate back.
            historyRepository.observeCompletedWorkouts().collect { list ->
                workouts = list
                val windowStart = historyWindowStartMillis(System.currentTimeMillis())
                val recent = list.any { it.finishedAt.toEpochMilli() >= windowStart }
                _uiState.update { withLastDone(it.copy(hasRecentHistory = recent)) }
            }
        }
        viewModelScope.launch {
            routineRepository.observeFolders().collect { folders -> _uiState.update { it.copy(folders = folders) } }
        }
        viewModelScope.launch {
            settingsRepository.observe().collect { s -> _uiState.update { it.copy(myRoutinesCollapsed = s.myRoutinesCollapsed) } }
        }
        // The saved routines in Room are the single source of truth for what the screen shows.
        viewModelScope.launch {
            routineRepository.observeRoutines().collect { saved ->
                _uiState.update { state ->
                    val next = state.copy(
                        routines = saved,
                        hasLoadedSavedRoutine = true,
                        // An opened routine that was deleted/renamed away falls back to the active one.
                        viewingRoutineId = state.viewingRoutineId?.takeIf { id -> saved.any { it.id == id } }
                    )
                    val lastIndex = ((next.shown?.routine?.days?.size ?: 1) - 1).coerceAtLeast(0)
                    withLastDone(next.copy(selectedDayIndex = next.selectedDayIndex.coerceIn(0, lastIndex)))
                }
            }
        }
    }

    private fun withLastDone(state: RoutineUiState): RoutineUiState =
        state.copy(
            lastDoneByDay = state.shown?.let { lastDoneByDay(workouts, it.id) } ?: emptyMap(),
            lastDoneByRoutine = lastDoneByRoutine(workouts)
        )

    // ---------------------------------------------------------------- folders

    fun createFolder(validName: String) {
        viewModelScope.launch { routineRepository.createFolder(validName) }
    }

    fun renameFolder(id: Long, validName: String) {
        viewModelScope.launch { routineRepository.renameFolder(id, validName) }
    }

    /** The routines inside go back to "My routines"; nothing is deleted but the folder. */
    fun deleteFolder(id: Long) {
        viewModelScope.launch { routineRepository.deleteFolder(id) }
    }

    fun toggleFolder(id: Long) {
        val folder = _uiState.value.folders.firstOrNull { it.id == id } ?: return
        viewModelScope.launch { routineRepository.setFolderCollapsed(id, !folder.collapsed) }
    }

    fun toggleMyRoutines() {
        val collapsed = _uiState.value.myRoutinesCollapsed
        viewModelScope.launch { settingsRepository.setMyRoutinesCollapsed(!collapsed) }
    }

    /** [folderId] null = "No folder". */
    fun moveRoutine(routineId: Long, folderId: Long?) {
        viewModelScope.launch { routineRepository.moveRoutine(routineId, folderId) }
    }

    private var moveCounter = 0L

    /**
     * A card was dropped on a folder ([targetFolderId]) or on "My routines" (null). Returns true only when the routine
     * really moved (not for its own folder, nor an unknown id); then [RoutineUiState.lastMove] offers Undo.
     */
    fun dropRoutine(routineId: Long, targetFolderId: Long?): Boolean {
        val state = _uiState.value
        val routine = state.routines.firstOrNull { it.id == routineId } ?: return false
        if (dropAction(routine.folderId, targetFolderId) is DropAction.NoOp) return false

        val token = ++moveCounter
        val targetName = targetFolderId?.let { id -> state.folders.firstOrNull { it.id == id }?.name } ?: MY_ROUTINES
        viewModelScope.launch { routineRepository.moveRoutine(routineId, targetFolderId) }
        _uiState.update { it.copy(lastMove = MovedRoutine(token, routineId, routine.name, targetName, routine.folderId)) }
        viewModelScope.launch {
            delay(AutoFitConstants.REMOVE_UNDO_MS) // the snackbar goes with it
            _uiState.update { if (it.lastMove?.token == token) it.copy(lastMove = null) else it }
        }
        return true
    }

    /** Moves the last dragged routine back to the folder it came from. */
    fun undoMove() {
        val move = _uiState.value.lastMove ?: return
        _uiState.update { it.copy(lastMove = null) }
        viewModelScope.launch { routineRepository.moveRoutine(move.routineId, move.previousFolderId) }
    }

    private companion object {
        const val MY_ROUTINES = "My routines"
    }

    private var generationJob: Job? = null

    /**
     * [activate] true = the new routine becomes active at once (Regenerate); false = it is only kept, and the user
     * is asked ("New routine" -> Generate). With no active routine it always becomes active. Never overwrites.
     */
    fun generateRoutine(profile: UserProfile, activate: Boolean = false) {
        // Guards against double taps: every call here costs an API request.
        if (_uiState.value.isLoading) return

        generationJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, generationFailure = null) }

            when (val outcome = cloudAiRepository.generateRoutine(profile)) {
                is AiOutcome.Success -> {
                    // Already guardrail-validated (fail-closed). Saved as a NEW row, so a failed or unwanted
                    // generation can never wipe an existing routine.
                    val result = library.saveNew(outcome.data, RoutineSource.AI, activate)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            selectedDayIndex = 0,
                            generationSucceeded = true,
                            viewingRoutineId = null,
                            activationPrompt = if (result.madeActive) null else ActivationPrompt(result.id, outcome.data.routineName)
                        )
                    }
                }
                is AiOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            generationFailure = GenerationFailure(outcome.reason.routineGenerationMessage(), outcome.rejectedName)
                        )
                    }
                }
            }
        }
    }

    /** Back pressed while generating: stop waiting. Nothing is saved because saveNew comes after the cancelled call. */
    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isLoading = false) }
    }

    fun onGenerationHandled() {
        _uiState.update { it.copy(generationSucceeded = false) }
    }

    /** Leaving the Generate screen: forget a stale failure so it is not shown on the next visit. */
    fun clearGenerationFailure() {
        _uiState.update { it.copy(generationFailure = null) }
    }

    /** The editor saved a new routine (it already activated it when none was active). */
    fun onRoutineCreated(id: Long, name: String, madeActive: Boolean) {
        if (!madeActive) _uiState.update { it.copy(activationPrompt = ActivationPrompt(id, name)) }
    }

    // ---------------------------------------------------------------- managing routines

    fun viewRoutine(id: Long?) {
        _uiState.update { withLastDone(it.copy(viewingRoutineId = id, selectedDayIndex = 0)) }
    }

    fun confirmActivation() {
        val prompt = _uiState.value.activationPrompt ?: return
        _uiState.update { it.copy(activationPrompt = null) }
        setActive(prompt.routineId)
    }

    fun dismissActivation() {
        _uiState.update { it.copy(activationPrompt = null) }
    }

    fun setActive(id: Long) {
        viewModelScope.launch {
            routineRepository.setActive(id)
            _uiState.update { withLastDone(it.copy(viewingRoutineId = null, choosingActive = false, selectedDayIndex = 0)) }
        }
    }

    fun rename(id: Long, validName: String) {
        viewModelScope.launch { routineRepository.rename(id, validName) }
    }

    fun duplicate(id: Long) {
        viewModelScope.launch { routineRepository.duplicate(id) }
    }

    /** Workout history is never touched. Deleting the active routine leaves none active until one is chosen. */
    fun deleteRoutine(id: Long) {
        viewModelScope.launch {
            val wasActive = library.delete(id)
            _uiState.update { state ->
                val othersLeft = state.routines.any { it.id != id }
                state.copy(
                    viewingRoutineId = state.viewingRoutineId.takeIf { it != id },
                    choosingActive = wasActive && othersLeft
                )
            }
        }
    }

    fun dismissChoosingActive() {
        _uiState.update { it.copy(choosingActive = false) }
    }

    // -------------------------------------------------------------------- starting a workout

    fun selectDay(index: Int) {
        _uiState.update { it.copy(selectedDayIndex = index) }
    }

    fun prepareWorkout() {
        viewModelScope.launch {
            val state = _uiState.value
            val shown = state.shown
            val day = shown?.routine?.days?.getOrNull(state.selectedDayIndex)

            if (shown == null || day == null) {
                _uiState.update { it.copy(errorMessage = "No routine day selected.") }
                return@launch
            }

            val planned = resolvePlannedExercises(day, masterExerciseRepository)
            if (planned == null) {
                _uiState.update {
                    it.copy(errorMessage = "Some exercises in this routine couldn't be resolved — try regenerating.")
                }
                return@launch
            }

            _uiState.update {
                it.copy(plannedExercisesForWorkout = planned, selectedDayName = day.dayName, startRoutineId = shown.id)
            }
        }
    }

    fun onNavigatedToWorkout() {
        _uiState.update { it.copy(plannedExercisesForWorkout = null, startRoutineId = null) }
    }

    class Factory(
        private val cloudAiRepository: CloudAiRepository,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val routineRepository: RoutineRepository,
        private val historyRepository: HistoryRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RoutineViewModel(cloudAiRepository, masterExerciseRepository, routineRepository, historyRepository, settingsRepository) as T
        }
    }
}
