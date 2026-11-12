package com.autofit.presentation.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.AddedInfo
import com.autofit.domain.workout.FlexCardDecision
import com.autofit.domain.workout.NoSessionFlexStore
import com.autofit.domain.workout.SessionFlexState
import com.autofit.domain.workout.SessionFlexStore
import com.autofit.domain.workout.TemplateChange
import com.autofit.domain.workout.TemplateUpdate
import com.autofit.domain.workout.decideFlexCard
import com.autofit.domain.workout.templateDiff
import com.autofit.domain.workout.WorkoutSessionSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface WorkoutSummaryUiState {
    data object Loading : WorkoutSummaryUiState
    /** [prCount] = exercises where this workout set a new personal record (0 hides the chip). */
    data class Loaded(
        val summary: WorkoutSessionSummary,
        val prCount: Int = 0,
        /** "You changed today's workout": null when there is nothing to offer (or after a choice was made). */
        val flexCard: FlexCardUiState? = null,
        /** One-shot: the screen shows the "Routine updated" snackbar and clears it. */
        val routineUpdated: Boolean = false
    ) : WorkoutSummaryUiState
    data object NotFound : WorkoutSummaryUiState
}

/** The card under the stats. [update] decides whether "Update routine" is enabled (Ready) or only "Keep original" (Blocked). */
data class FlexCardUiState(val changes: List<TemplateChange>, val update: TemplateUpdate)

class WorkoutSummaryViewModel(
    private val workoutId: Long,
    private val workoutRepository: WorkoutRepository,
    private val historyRepository: HistoryRepository,
    /** Survives process death, unlike a plain field. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
    private val sessionStore: SessionFlexStore = NoSessionFlexStore,
    private val routineRepository: RoutineRepository? = null,
    private val masterExerciseRepository: MasterExerciseRepository? = null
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
                WorkoutSummaryUiState.Loaded(summary, prCountFor(workoutId), flexCard = flexCardFor(summary))
            } else {
                WorkoutSummaryUiState.NotFound
            }
        }
    }

    private var flexState: SessionFlexState? = null
    private var applying = false

    /**
     * Local only. Shown only for a workout that came from a routine, with exercise-level changes, whose routine day is
     * unchanged since the session started. Any failure just hides the card (logging never depends on it).
     */
    private suspend fun flexCardFor(summary: WorkoutSessionSummary): FlexCardUiState? = try {
        val state = sessionStore.load(workoutId)
        flexState = state
        val routine = state?.routineId?.let { routineRepository?.getRoutine(it) }?.routine
        val addedNames = state?.let { templateDiff(it.snapshot, it.entries) }.orEmpty().filterIsInstance<TemplateChange.Added>()
        val added = addedNames.mapNotNull { change ->
            val master = masterExerciseRepository?.findByName(change.name) ?: return@mapNotNull null
            val logged = summary.exercises.firstOrNull { it.exerciseName.equals(change.name, ignoreCase = true) }
            change.name.lowercase() to AddedInfo(master, tickedSets = if (master.isCardio) 0 else logged?.setCount ?: 0, cardio = logged?.cardio)
        }.toMap()
        when (val decision = decideFlexCard(state, routine, added)) {
            FlexCardDecision.Hidden -> null
            is FlexCardDecision.Show -> FlexCardUiState(decision.changes, decision.update)
        }
    } catch (e: Exception) {
        null
    }

    /** Rewrites ONLY this routine day, in the same routine (same id). Saved exactly once; the card then goes away. */
    fun onUpdateRoutine() {
        val loaded = _uiState.value as? WorkoutSummaryUiState.Loaded ?: return
        val ready = loaded.flexCard?.update as? TemplateUpdate.Ready ?: return
        val routineId = flexState?.routineId ?: return
        if (applying) return
        applying = true
        viewModelScope.launch {
            routineRepository?.update(routineId, ready.routine)
            sessionStore.clear(workoutId)
            _uiState.update { s -> (s as? WorkoutSummaryUiState.Loaded)?.copy(flexCard = null, routineUpdated = true) ?: s }
        }
    }

    /** Nothing in the routine changes; the saved workout keeps what was done. */
    fun onKeepOriginal() {
        if (applying) return
        applying = true
        viewModelScope.launch {
            sessionStore.clear(workoutId)
            _uiState.update { s -> (s as? WorkoutSummaryUiState.Loaded)?.copy(flexCard = null) ?: s }
        }
    }

    fun onRoutineUpdatedShown() {
        _uiState.update { s -> (s as? WorkoutSummaryUiState.Loaded)?.copy(routineUpdated = false) ?: s }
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
        private val historyRepository: HistoryRepository,
        private val sessionStore: SessionFlexStore = NoSessionFlexStore,
        private val routineRepository: RoutineRepository? = null,
        private val masterExerciseRepository: MasterExerciseRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            WorkoutSummaryViewModel(
                workoutId, workoutRepository, historyRepository, extras.createSavedStateHandle(),
                sessionStore, routineRepository, masterExerciseRepository
            ) as T
    }

    private companion object {
        const val KEY_COMPLETION_PLAYED = "completionPlayed"
    }
}
