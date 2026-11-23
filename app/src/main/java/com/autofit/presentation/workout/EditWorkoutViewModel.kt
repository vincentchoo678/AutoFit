package com.autofit.presentation.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RirSource
import com.autofit.domain.model.effortFromRir
import com.autofit.domain.model.isSimplifiedMode
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.routine.defaultRoutineExercise
import com.autofit.domain.settings.SettingsRepository
import com.autofit.domain.swap.selectSwapCandidates
import com.autofit.domain.workout.CardioInputResult
import com.autofit.domain.workout.EDIT_NEEDS_A_SET
import com.autofit.domain.workout.EditedExercise
import com.autofit.domain.workout.EditedSet
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.SetInputResult
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.domain.workout.canSaveEdit
import com.autofit.domain.workout.formatDistanceKm
import com.autofit.domain.workout.moveItem
import com.autofit.domain.workout.parseCardioInput
import com.autofit.domain.workout.parseSetInput
import com.autofit.presentation.library.ExerciseDraft
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Edit workout: a FINISHED workout re-opened in the same Workout screen. It exposes the same [WorkoutUiState] and uses
 * the same row transformations ([WorkoutRowOps]) as the live session, but is much smaller on purpose: no readiness, no
 * rest timers, no warm-ups, no prescription, no AI. Nothing is written until [onSave], which replaces the workout's
 * sets (and, if edited, its times) in ONE repository call. Readiness rows are never touched: the saved assessment is
 * the one made before that workout, and PRs, volume, history, charts and the next readiness RIR signal read the sets
 * live, so they update by themselves.
 */
class EditWorkoutViewModel(
    private val workoutId: Long,
    private val workoutRepository: WorkoutRepository,
    private val historyRepository: HistoryRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val profileRepository: ProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val customExercises: CustomExerciseManager,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val nowMillis: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutUiState(isLoading = true, editMode = true))
    val uiState: StateFlow<WorkoutUiState> = _uiState.asStateFlow()

    private var nextRowId = 1L
    private var simplified = false
    private var startedAtMillis = 0L
    private var finishedAtMillis = 0L
    private var pendingTimes: WorkoutTimes? = null
    private var loadedSnapshot = ""
    private var saving = false
    private var removalCounter = 0L

    /** What each loaded row looked like, so an untouched RIR value keeps its source (typed / imported). */
    private val sourceByRow = mutableMapOf<Long, RirSource?>()
    /** Target RIR the routine had for each loaded exercise (null for imported and quick workouts). */
    private val targetByExercise = mutableMapOf<Long, Float?>()
    /** The cardio result as loaded: kept as it is unless the user changed a field (no silent rounding of seconds). */
    private val loadedCardio = mutableMapOf<Long, Pair<CardioUiState, CardioResult>>()

    init {
        viewModelScope.launch { load() }
    }

    // ------------------------------------------------------------------ load

    private suspend fun load() {
        val workout = historyRepository.observeCompletedWorkout(workoutId).first()
        if (workout == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "This workout no longer exists.") }
            return
        }
        startedAtMillis = workout.startedAt.toEpochMilli()
        finishedAtMillis = workout.finishedAt.toEpochMilli()
        val all = masterExerciseRepository.getAll().sortedBy { it.name.lowercase() }
        val byId = all.associateBy { it.id }
        val profile = profileRepository.observeProfile().first()
        val settings = settingsRepository.current()
        simplified = profile != null && isSimplifiedMode(profile.experienceLevel, settings.showRirAdvanced)

        val logged = workoutRepository.getLoggedSets(workoutId)
        // Exercises in the order first logged, sets by number: the same order the workout detail shows.
        val groups = logged.groupBy { it.exerciseId }.entries.sortedBy { (_, sets) -> sets.minOf { it.timestampMillis } }
        val exercises = groups.mapNotNull { (exerciseId, sets) ->
            val master = byId[exerciseId] ?: return@mapNotNull null
            val cardioRecord = sets.firstNotNullOfOrNull { it.cardio }
            if (cardioRecord != null) {
                val card = CardioUiState(
                    targetMinutes = cardioRecord.minutes, targetEffort = cardioRecord.effort ?: CardioEffort.EASY,
                    minutesText = cardioRecord.minutes.toString(),
                    distanceKmText = cardioRecord.distanceMeters?.let { formatDistanceKm(it) } ?: "",
                    effort = cardioRecord.effort ?: CardioEffort.EASY, isDone = true
                )
                loadedCardio[exerciseId] = card to cardioRecord
                return@mapNotNull exerciseState(master, rows = emptyList(), cardio = card, effortTap = null)
            }
            val ordered = sets.sortedBy { it.setNumber }
            targetByExercise[exerciseId] = ordered.firstNotNullOfOrNull { it.targetRir }
            val previous = previousFor(exerciseId)
            val rows = ordered.mapIndexed { i, s ->
                val rowId = nextRowId++
                sourceByRow[rowId] = s.rirSource
                SetRowUiState(
                    rowId = rowId, setNumber = i + 1, kgText = formatNumber(s.weightKg), repsText = s.reps.toString(),
                    rirText = s.rirAchieved?.let { formatNumber(it) } ?: "", isDone = true,
                    previous = previous.firstOrNull { it.setNumber == i + 1 },
                    // Edit mode keeps what was recorded; it never rewrites a prescription.
                    prescribedKg = s.prescribedWeightKg, prescribedReps = s.prescribedReps
                )
            }
            exerciseState(master, rows, cardio = null, effortTap = ordered.firstNotNullOfOrNull { effortFromRir(it.rirAchieved, it.rirSource) })
        }
        val equipment = profile?.availableEquipment ?: Equipment.GYM_ALL
        _uiState.update {
            it.copy(
                isLoading = false, workoutId = workoutId, routineDayName = workout.dayName, simplified = simplified,
                exercises = exercises, allExercises = all, availableEquipment = equipment,
                editSubtitle = "${workout.dayName.ifBlank { "Workout" }}, ${workout.startedAt.atZone(zone).toLocalDate().format(DateFormat)}"
            )
        }
        publish { it }
        loadedSnapshot = snapshot(_uiState.value)
        publish { it }
    }

    private suspend fun previousFor(exerciseId: Long): List<PreviousSet> =
        workoutRepository.getPreviousSessionSetsBefore(exerciseId, workoutId, startedAtMillis)

    private fun exerciseState(master: MasterExercise, rows: List<SetRowUiState>, cardio: CardioUiState?, effortTap: EffortTap?) =
        ActiveExerciseUiState(
            exercise = master, targetSets = rows.size, repRangeLow = 0, repRangeHigh = 0,
            targetRir = targetByExercise[master.id] ?: AutoFitConstants.BEGINNER_TARGET_RIR,
            recommendedWeightKg = null, recommendedReps = null, isFirstTimeExercise = false, overloadRationale = "",
            rows = rows, restSeconds = AutoFitConstants.REST_NONE_SECONDS, cardio = cardio, effortTap = effortTap
        )

    // ------------------------------------------------------------------ set rows (same edits as a live session)

    /** Fields stay editable on ticked rows in edit mode (a live session locks them until unticked). */
    fun onSetFieldChanged(exerciseIndex: Int, setNumber: Int, field: SetField, text: String) =
        publish { st -> st.mapExercise(exerciseIndex) { it.withRow(setNumber) { row -> row.withField(field, text) } } }

    /** Untick = the set is removed on Save. Tick validates the row again. */
    fun onToggleSet(exerciseIndex: Int, setNumber: Int) {
        val ex = _uiState.value.exercises.getOrNull(exerciseIndex) ?: return
        val row = ex.rows.firstOrNull { it.setNumber == setNumber } ?: return
        if (row.isDone) {
            publish { st -> st.mapExercise(exerciseIndex) { it.withRow(setNumber) { r -> r.copy(isDone = false) } } }
            return
        }
        val bad = invalidField(ex, row)
        publish { st ->
            st.mapExercise(exerciseIndex) {
                it.withRow(setNumber) { r -> if (bad != null) r.copy(errorField = bad) else r.copy(isDone = true, errorField = null) }
            }
        }
    }

    fun onAddSet(exerciseIndex: Int) = publish { st -> st.mapExercise(exerciseIndex) { it.withAddedSet(nextRowId++) } }

    fun onDeleteSet(exerciseIndex: Int, setNumber: Int) = publish { st -> st.mapExercise(exerciseIndex) { it.withoutSet(setNumber) } }

    /** Reorders exercises; their ticked sets travel with them. */
    fun onMoveExercise(from: Int, to: Int) = publish { st ->
        val moved = moveItem(st.exercises, from, to)
        if (moved === st.exercises) st else st.copy(exercises = moved)
    }

    /** Beginner layout: the Easy / Good / Hard tap is editable here too. */
    fun onEffortTap(exerciseIndex: Int, tap: EffortTap) {
        if (!simplified) return
        val ex = _uiState.value.exercises.getOrNull(exerciseIndex) ?: return
        if (ex.cardio != null || !ex.anyDone) return
        publish { st -> st.mapExercise(exerciseIndex) { it.copy(effortTap = tap) } }
    }

    // ------------------------------------------------------------------ cardio card

    fun onCardioMinutesChanged(exerciseIndex: Int, text: String) =
        publish { st -> st.mapExercise(exerciseIndex) { it.withCardio { c -> c.copy(minutesText = text, errorField = null) } } }

    fun onCardioDistanceChanged(exerciseIndex: Int, text: String) =
        publish { st -> st.mapExercise(exerciseIndex) { it.withCardio { c -> c.copy(distanceKmText = text, errorField = null) } } }

    fun onCardioEffortChanged(exerciseIndex: Int, effort: CardioEffort) =
        publish { st -> st.mapExercise(exerciseIndex) { it.withCardio { c -> c.copy(effort = effort) } } }

    /** Untick = the cardio log is removed on Save; tick validates it again. */
    fun onToggleCardio(exerciseIndex: Int) {
        val card = _uiState.value.exercises.getOrNull(exerciseIndex)?.cardio ?: return
        if (card.isDone) {
            publish { st -> st.mapExercise(exerciseIndex) { it.withCardio { c -> c.copy(isDone = false) } } }
            return
        }
        val parsed = parseCardioInput(card.minutesText, card.distanceKmText, card.effort)
        publish { st ->
            st.mapExercise(exerciseIndex) {
                it.withCardio { c ->
                    if (parsed is CardioInputResult.Invalid) c.copy(errorField = parsed.field) else c.copy(isDone = true, errorField = null)
                }
            }
        }
    }

    // ------------------------------------------------------------------ exercises: add, remove, swap

    suspend fun createCustomExercise(draft: ExerciseDraft): CustomExerciseResult =
        customExercises.create(draft.name, draft.muscleGroup, draft.required, draft.isCompound, draft.trackingType).also { result ->
            if (result is CustomExerciseResult.Saved) {
                _uiState.update { it.copy(allExercises = (it.allExercises + result.exercise).sortedBy { e -> e.name.lowercase() }) }
            }
        }

    /** Appends picked exercises: one empty, unticked row (or cardio card) each, no prescription. */
    fun addExercises(masters: List<MasterExercise>) {
        viewModelScope.launch {
            for (master in masters) {
                if (_uiState.value.exercises.any { it.exercise.id == master.id }) continue
                val fresh = newExerciseState(master)
                publish { it.copy(exercises = it.exercises + fresh) }
            }
        }
    }

    private suspend fun newExerciseState(master: MasterExercise): ActiveExerciseUiState {
        val defaults = defaultRoutineExercise(master)
        if (master.isCardio) {
            val card = CardioUiState(
                targetMinutes = defaults.minutes, targetEffort = defaults.effort,
                minutesText = defaults.minutes.toString(), distanceKmText = "", effort = defaults.effort
            )
            return exerciseState(master, emptyList(), card, null)
        }
        val previous = previousFor(master.id)
        val row = SetRowUiState(
            rowId = nextRowId++, setNumber = 1, kgText = previous.firstOrNull()?.weightKg?.let { formatNumber(it) } ?: "",
            repsText = defaults.repRangeLow.toString(), rirText = "", previous = previous.firstOrNull()
        )
        return exerciseState(master, listOf(row), null, null).copy(repRangeLow = defaults.repRangeLow, repRangeHigh = defaults.repRangeHigh)
    }

    /** Nothing is saved until Save, so removing an exercise just hides it for [AutoFitConstants.REMOVE_UNDO_MS] with Undo. */
    fun onRemoveExercise(exerciseIndex: Int) {
        val removed = _uiState.value.exercises.getOrNull(exerciseIndex) ?: return
        val token = ++removalCounter
        publish { st ->
            st.copy(exercises = st.exercises.filterIndexed { i, _ -> i != exerciseIndex }, lastRemoved = RemovedExerciseUi(token, exerciseIndex, removed))
        }
        viewModelScope.launch {
            delay(AutoFitConstants.REMOVE_UNDO_MS)
            _uiState.update { if (it.lastRemoved?.token == token) it.copy(lastRemoved = null) else it }
        }
    }

    fun onUndoRemove() {
        val removed = _uiState.value.lastRemoved ?: return
        publish { st ->
            val at = removed.index.coerceIn(0, st.exercises.size)
            st.copy(exercises = st.exercises.toMutableList().also { it.add(at, removed.exercise) }, lastRemoved = null)
        }
    }

    private var swapJob: Job? = null

    /**
     * LOCAL list only: the candidates come from [selectSwapCandidates] (same muscle group, available equipment, not
     * already in the workout). The AI and the swap cache are never involved in edit mode.
     */
    fun onSwapRequested(exerciseIndex: Int) {
        val st = _uiState.value
        val ex = st.exercises.getOrNull(exerciseIndex) ?: return
        val candidates = selectSwapCandidates(ex.exercise, st.allExercises, st.availableEquipment, st.exercises.map { it.exercise.name }.toSet())
        _uiState.update {
            it.copy(
                swapSheet = if (candidates.isEmpty()) SwapSheetState.NoCandidates(ex.exercise.name)
                else SwapSheetState.CandidateList(ex.exercise.id, ex.exercise.name, candidates)
            )
        }
    }

    fun onSwapDismiss() = _uiState.update { it.copy(swapSheet = SwapSheetState.Hidden) }

    /** The edit sheet opens straight on the list, so there is nothing to switch to. */
    fun onSwapPickFromList() = Unit

    fun onSwapSelect(master: MasterExercise) = _uiState.update { st ->
        val sheet = st.swapSheet
        st.copy(swapSheet = if (sheet is SwapSheetState.CandidateList) sheet.copy(selected = master) else sheet)
    }

    /** The logged sets move to the chosen exercise; "Previous" is read again for it. */
    fun onSwapConfirm() {
        val sheet = _uiState.value.swapSheet as? SwapSheetState.CandidateList ?: return
        val chosen = sheet.selected ?: return
        onSwapDismiss()
        swapJob?.cancel()
        swapJob = viewModelScope.launch {
            val state = _uiState.value
            val index = state.exercises.indexOfFirst { it.exercise.id == sheet.exerciseId }
            val current = state.exercises.getOrNull(index) ?: return@launch
            if (state.exercises.any { it.exercise.id == chosen.id }) return@launch
            val previous = if (chosen.isCardio) emptyList() else previousFor(chosen.id)
            publish { st ->
                st.mapExercise(index) {
                    it.copy(
                        exercise = chosen,
                        rows = it.rows.map { r -> r.copy(previous = previous.firstOrNull { p -> p.setNumber == r.setNumber }) },
                        targetRir = targetByExercise[chosen.id] ?: current.targetRir
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------ times

    /** From the existing edit-times sheet (it validated already); applied on Save. */
    fun onTimesChanged(times: WorkoutTimes) {
        pendingTimes = times.takeIf { it.startMillis != startedAtMillis || it.endMillis != finishedAtMillis }
        publish { it }
    }

    // ------------------------------------------------------------------ save

    /**
     * Validates every ticked row, then replaces the workout's sets (and the times, if edited) in one repository call.
     * Disabled (see [WorkoutUiState.saveEnabled]) without at least one ticked working set or cardio log.
     */
    fun onSave() {
        if (saving) return
        val st = _uiState.value
        val edited = buildEdited(st.exercises) ?: return // invalid rows are marked
        if (!canSaveEdit(edited)) return
        saving = true
        viewModelScope.launch {
            workoutRepository.replaceWorkout(workoutId, edited, pendingTimes)
            _uiState.update { it.copy(editSaved = true) }
        }
    }

    fun onSavedHandled() = _uiState.update { it.copy(editSaved = false) }

    /** The rows' validity as the user sees it; marks the first bad field of each bad row and returns null when any. */
    private fun buildEdited(exercises: List<ActiveExerciseUiState>): List<EditedExercise>? {
        var ok = true
        val marked = exercises.map { ex ->
            if (ex.cardio != null) {
                val c = ex.cardio
                if (!c.isDone) return@map ex
                val bad = (parseCardioInput(c.minutesText, c.distanceKmText, c.effort) as? CardioInputResult.Invalid)?.field
                if (bad != null) { ok = false; ex.copy(cardio = c.copy(errorField = bad)) } else ex
            } else {
                ex.copy(rows = ex.rows.map { r ->
                    val bad = if (r.isDone) invalidField(ex, r) else null
                    if (bad != null) { ok = false; r.copy(errorField = bad) } else r
                })
            }
        }
        if (!ok) {
            _uiState.update { it.copy(exercises = marked, errorMessage = "Check the highlighted fields.") }
            return null
        }
        return exercises.map { ex ->
            val card = ex.cardio
            if (card != null) {
                EditedExercise(ex.exercise.id, cardio = if (card.isDone) cardioResultOf(ex.exercise.id, card) else null)
            } else {
                EditedExercise(ex.exercise.id, sets = ex.rows.filter { it.isDone }.map { editedSet(ex, it) })
            }
        }
    }

    private fun cardioResultOf(exerciseId: Long, card: CardioUiState): CardioResult {
        val loaded = loadedCardio[exerciseId]
        // Untouched cardio keeps its exact stored values (seconds are not rounded to whole minutes).
        if (loaded != null && loaded.first.minutesText == card.minutesText && loaded.first.distanceKmText == card.distanceKmText &&
            loaded.first.effort == card.effort
        ) return loaded.second
        return (parseCardioInput(card.minutesText, card.distanceKmText, card.effort) as CardioInputResult.Valid).result
    }

    /** kg may be 0 for a bodyweight exercise or a stored 0; reps and RIR follow the live rules (RIR stays optional here). */
    private fun invalidField(ex: ActiveExerciseUiState, row: SetRowUiState): SetField? {
        val bodyweight = ex.exercise.equipmentType.equals("Bodyweight", ignoreCase = true)
        val allowZero = bodyweight || row.kgText.trim().replace(',', '.').toFloatOrNull() == 0f
        val parsed = parseSetInput(row.kgText, row.repsText, row.rirText, allowZero, rirRequired = false)
        if (parsed is SetInputResult.Invalid) return parsed.field
        val rirText = row.rirText.trim()
        if (!simplified && rirText.isNotEmpty() && typedRir(rirText) == null) return SetField.RIR
        return null
    }

    private fun typedRir(text: String): Float? = text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..10f }

    private fun editedSet(ex: ActiveExerciseUiState, row: SetRowUiState): EditedSet {
        val kg = row.kgText.trim().replace(',', '.').toFloatOrNull() ?: 0f
        val reps = row.repsText.trim().toInt()
        val tap = ex.effortTap
        val loadedSource = sourceByRow[row.rowId]
        val (rir, source) = when {
            simplified && tap != null -> tap.estimatedRir to RirSource.EFFORT_TAP
            // A new row in simplified mode never typed an RIR (the field is hidden): no value, no source.
            simplified && row.rowId !in sourceByRow -> null to null
            // An edited PLANNED set is no longer "as planned": its RIR is now the user's (done-as-planned).
            else -> typedRir(row.rirText)?.let {
                it to if (loadedSource == null || (loadedSource == RirSource.PLANNED && row.touched)) RirSource.LOGGED else loadedSource
            } ?: (null to null)
        }
        return EditedSet(kg, reps, rir, source, targetByExercise[ex.exercise.id], row.prescribedKg, row.prescribedReps)
    }

    // ------------------------------------------------------------------ derived state

    /** Applies [change], then recomputes Save, the caption data, the times text and "has changes". */
    private fun publish(change: (WorkoutUiState) -> WorkoutUiState) {
        _uiState.update { st ->
            val next = change(st).copy(errorMessage = null)
            val edited = next.exercises.map { ex ->
                if (ex.cardio != null) EditedExercise(ex.exercise.id, cardio = ex.cardio.takeIf { it.isDone }?.let { CardioResult(1) })
                else EditedExercise(ex.exercise.id, sets = ex.rows.filter { it.isDone }.map { EditedSet(0f, 1, null, null, null) })
            }
            val start = pendingTimes?.startMillis ?: startedAtMillis
            val end = pendingTimes?.endMillis ?: finishedAtMillis
            next.copy(
                saveEnabled = canSaveEdit(edited),
                editStartMillis = start, editEndMillis = end,
                editTimesText = if (startedAtMillis == 0L) null else
                    "${Instant.ofEpochMilli(start).atZone(zone).toLocalDate().format(DateFormat)}, ${formatTimeRange(start, end, zone)}",
                editHasChanges = loadedSnapshot.isNotEmpty() && snapshot(next) != loadedSnapshot
            )
        }
    }

    /** Everything the user can change, as one string, to tell "edited" from "just opened". */
    private fun snapshot(st: WorkoutUiState): String = buildString {
        st.exercises.forEach { ex ->
            append(ex.exercise.id).append('|').append(ex.effortTap).append('|')
            ex.cardio?.let { append(it.isDone).append(it.minutesText).append(it.distanceKmText).append(it.effort).append('|') }
            ex.rows.forEach { append(it.isDone).append(',').append(it.kgText).append(',').append(it.repsText).append(',').append(it.rirText).append(';') }
            append('\n')
        }
        append(pendingTimes?.startMillis).append(pendingTimes?.endMillis)
    }

    private fun WorkoutUiState.mapExercise(index: Int, transform: (ActiveExerciseUiState) -> ActiveExerciseUiState): WorkoutUiState {
        val list = exercises.toMutableList()
        list.getOrNull(index)?.let { list[index] = transform(it) }
        return copy(exercises = list)
    }

    class Factory(
        private val workoutId: Long,
        private val workoutRepository: WorkoutRepository,
        private val historyRepository: HistoryRepository,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val profileRepository: ProfileRepository,
        private val settingsRepository: SettingsRepository,
        private val customExercises: CustomExerciseManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = EditWorkoutViewModel(
            workoutId, workoutRepository, historyRepository, masterExerciseRepository, profileRepository, settingsRepository, customExercises
        ) as T
    }

    private companion object {
        val DateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    }
}
