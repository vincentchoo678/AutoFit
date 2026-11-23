package com.autofit.presentation.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.model.AiOutcome
import com.autofit.presentation.library.ExerciseDraft
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.effortFromRir
import com.autofit.domain.model.isSimplifiedMode
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.OverloadRecommendation
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.PrescriptionReason
import com.autofit.domain.model.ReasonModifier
import com.autofit.domain.overload.LoadableSettings
import com.autofit.domain.overload.SetAdjustment
import com.autofit.domain.overload.daysBetween
import com.autofit.domain.overload.suggestSetAdjustment
import com.autofit.domain.overload.weightStepFor
import com.autofit.domain.overload.StartingSuggestion
import com.autofit.domain.overload.relatedLifts
import com.autofit.domain.overload.suggestStartingWeight
import com.autofit.domain.overload.Calibration
import com.autofit.domain.overload.PrescribeOverloadUseCase
import com.autofit.domain.overload.calibrationFor
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RirSource
import com.autofit.domain.overload.CalculateProgressiveOverloadUseCase
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.swap.SwapResult
import com.autofit.domain.swap.SwapSource
import com.autofit.domain.swap.selectSwapCandidates
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.routine.defaultRoutineExercise
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.readiness.CheckInStore
import com.autofit.domain.readiness.NoCheckInStore
import com.autofit.domain.settings.AppSettings
import com.autofit.domain.settings.SettingsRepository
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.RestExercise
import com.autofit.domain.workout.RestSnapshot
import com.autofit.domain.workout.nextSetAfter
import com.autofit.presentation.workout.rest.NoRestNotifier
import com.autofit.presentation.workout.rest.RestNotifier
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.domain.workout.validateWorkoutTimes
import com.autofit.domain.workout.warmupsOpenAfterToggle
import com.autofit.domain.workout.WarmupCandidate
import com.autofit.domain.workout.WarmupStep
import com.autofit.domain.workout.planWarmups
import com.autofit.domain.workout.recomputeWarmups
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.PlannedRef
import com.autofit.domain.workout.planResume
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.SetInputResult
import com.autofit.domain.workout.FinishOutcome
import com.autofit.domain.workout.adjustRestSeconds
import com.autofit.domain.workout.finishOutcome
import com.autofit.domain.workout.adjustSetRestSeconds
import com.autofit.domain.workout.moveItem
import com.autofit.domain.workout.remapTimerExerciseIndex
import com.autofit.domain.workout.remapTimerSetNumber
import kotlinx.coroutines.flow.first
import com.autofit.domain.workout.CardioField
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.Plateau
import com.autofit.domain.history.detectExercisePlateau
import com.autofit.domain.history.isPlateauSnoozed
import com.autofit.domain.workout.NoPlateauSnoozeStore
import com.autofit.domain.workout.PlateauSnoozeStore
import com.autofit.domain.workout.NoSessionFlexStore
import com.autofit.domain.workout.SessionEntry
import com.autofit.domain.workout.SessionFlexState
import com.autofit.domain.workout.SessionFlexStore
import com.autofit.domain.workout.CardioInputResult
import com.autofit.domain.workout.defaultRestSeconds
import com.autofit.domain.workout.formatDistanceKm
import com.autofit.domain.workout.parseCardioInput
import com.autofit.domain.overload.prescribeCardio
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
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
    val targetRir: Float,
    /** Cardio items only (exercise.isCardio): the routine's minutes and effort. */
    val minutes: Int = 0,
    val effort: CardioEffort = CardioEffort.EASY
)

/** The cardio card of a cardio exercise: ONE tick logs it. Text fields stay strings so partial typing is kept. */
data class CardioUiState(
    val targetMinutes: Int,
    val targetEffort: CardioEffort,
    val minutesText: String,
    val distanceKmText: String = "",
    val effort: CardioEffort,
    val isDone: Boolean = false,
    /** "Up 2 min: 22 min easy" / "Red: 14 min easy"; null on the first time. */
    val callout: String? = null,
    val errorField: CardioField? = null
)

/**
 * One warm-up row. WARM-UP SETS NEVER COUNT: they live here, apart from [ActiveExerciseUiState.rows], and are never
 * saved as performances, so no progression, volume, PR, readiness, history or AI path can see them.
 */
data class WarmupRowUiState(val id: Long, val label: String, val step: WarmupStep, val isDone: Boolean = false)

/** A suggestion and the set whose tick caused it (unticking that set removes the suggestion). */
data class PendingSetAdjust(val setNumber: Int, val adjustment: SetAdjustment)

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
    /** Presentation-only: numbers from the existing prescription result, shown in the callout. */
    val prescription: PrescriptionInfo? = null,
    /** Presentation-only: drives the "Swapped in" / "Added" chip. */
    val origin: ExerciseOrigin = ExerciseOrigin.PLANNED,
    /** The last computed warm-up plan; compared to a fresh plan to know when a recompute actually changes anything. */
    val warmupPlan: List<WarmupStep> = emptyList(),
    /** Session-only warm-up rows (tickable, removable). Not saved, not counted. */
    val warmups: List<WarmupRowUiState> = emptyList(),
    /** Warm-up section open (default) or folded; session-only, folds itself when the last warm-up is ticked. */
    val warmupsOpen: Boolean = true,
    /** Non-null for a cardio exercise: it has no set rows, rest timer, warm-ups, plates or AI swap. */
    val cardio: CardioUiState? = null,
    /** The routine item this fills (own name if planned, the original's name if swapped in, null if added). */
    val templateName: String? = null,
    /** Simplified mode: the one-tap "How did that feel?" answer for this exercise (null = not rated). */
    val effortTap: EffortTap? = null,
    /** In-session suggestion for the not-done sets (set-adjust). Memory only: a process death may lose it, which is fine. */
    val setAdjust: PendingSetAdjust? = null,
    /** Accepted suggestions so far (max [AutoFitConstants.SET_ADJUST_MAX_STEPS] per exercise per workout). */
    val adjustSteps: Int = 0,
    /** The user tapped Dismiss: no more suggestions for this exercise in this workout. */
    val adjustDismissed: Boolean = false,
    /** Set when this exercise has stopped progressing and is not snoozed. A note only: the prescription is unchanged. */
    val plateau: Plateau? = null,
    /** First-time exercises only: an estimated first weight from related lifts. Offered, never prefilled. */
    val startingSuggestion: StartingSuggestion? = null,
    /** Why this prescription is what it is (data; [reasonText] words it). Null for cardio and first-time exercises. */
    val reason: PrescriptionReason? = null,
    /** The last session's top set, for the expanded "Based on" line. */
    val lastSession: LastSessionFacts? = null
) {
    /** True once something of this exercise is ticked (a working set, or the cardio card). */
    val anyDone: Boolean get() = cardio?.isDone ?: rows.any { it.isDone }

    /** A before-you-start decision: gone once a set is ticked, and never shown together with a set-adjust prompt. */
    val showPlateauNote: Boolean get() = plateau != null && !anyDone && setAdjust == null
}

/**
 * (ticked, total) WORKING sets of the session. Warm-up rows are deliberately not in [ActiveExerciseUiState.rows], so
 * the progress bar, the "N sets" counts and the Finish warning (all built from rows) never include them.
 */
fun countWorkingSets(exercises: List<ActiveExerciseUiState>): Pair<Int, Int> =
    // A cardio item counts as ONE item (no sets): ticked when its card is ticked.
    exercises.sumOf { ex -> ex.cardio?.let { if (it.isDone) 1 else 0 } ?: ex.rows.count { it.isDone } } to
        exercises.sumOf { ex -> if (ex.cardio != null) 1 else ex.rows.size }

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
    /** False only when no signal existed, so [readinessLevel] is just the YELLOW default (no evidence). */
    val readinessHasData: Boolean = true,
    val exercises: List<ActiveExerciseUiState> = emptyList(),
    val restTimer: RestTimerState? = null,
    /** Non-null while the Finish sheet is showing; the value is how many sets are still unticked (0 = none). */
    val finishSheetUnticked: Int? = null,
    /** True while the "How do you feel today?" sheet is waiting for a tap (the workout opens after it). */
    val showCheckInSheet: Boolean = false,
    /** Red AND a consecutive-red deload: the readiness line says "Red, deload" then. */
    val readinessIsDeload: Boolean = false,
    /** Simplified beginner on a Red that rests on how they felt only: weights are held (header wording). */
    val readinessBeginnerHold: Boolean = false,
    /** The signal that set today's flag (for the "Why this weight?" sentences) and whether it came from Demo mode. */
    val readinessCause: ReadinessCause = ReadinessCause.NoData,
    val readinessIsDemo: Boolean = false,
    /** Finish pressed with zero ticked sets: asking before the empty session is discarded. */
    val showEmptyFinishConfirm: Boolean = false,
    val swapSheet: SwapSheetState = SwapSheetState.Hidden,
    /** True once the session row has been deleted; the screen then navigates away exactly once. */
    val isDiscarded: Boolean = false,
    /** For the Add Exercises picker (whole library + the profile's equipment). */
    val allExercises: List<MasterExercise> = emptyList(),
    val availableEquipment: Set<Equipment> = Equipment.GYM_ALL,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null,
    /** Bar weight and plates for the plate calculator, read when the session starts. */
    val settings: AppSettings = AppSettings(),
    /** Simplified (no RIR) mode: NEW / SOME with "Show RIR (advanced)" off. Fixed for the session. */
    val simplified: Boolean = false,
    /** One-shot: the screen should show the system notification-permission dialog (first rest of the install). */
    val askNotificationPermission: Boolean = false,
    /** "Remove <name>? Its n logged sets will be discarded." Non-null while that dialog shows. */
    val removeConfirm: RemoveConfirm? = null,
    /** The last exercise removed WITHOUT ticked sets: "Undo" is offered for [AutoFitConstants.REMOVE_UNDO_MS]. */
    val lastRemoved: RemovedExerciseUi? = null,
    /** Edit mode (finished workout re-opened in this same screen): hides the live-only parts, shows Save. */
    val editMode: Boolean = false,
    /** "<day name>, <date>" under the "Edit workout" title. */
    val editSubtitle: String? = null,
    /** The "Date and time" row (current start-end, with any pending change). */
    val editTimesText: String? = null,
    val editStartMillis: Long = 0L,
    val editEndMillis: Long = 0L,
    /** At least one ticked working set or one cardio log. */
    val saveEnabled: Boolean = false,
    /** True when anything differs from what was loaded (drives "Discard changes?"). */
    val editHasChanges: Boolean = false,
    /** One-shot: the save finished; the screen goes back to the detail. */
    val editSaved: Boolean = false
) {
    /** Nothing to finish with no exercises (add some, or cancel the workout). */
    val canFinish: Boolean get() = !isLoading && exercises.isNotEmpty()
}

data class RemoveConfirm(val exerciseId: Long, val name: String, val loggedCount: Int, val isCardio: Boolean)

/** [token] makes each removal distinct, so a stale timer can never clear a newer Undo. */
data class RemovedExerciseUi(val token: Long, val index: Int, val exercise: ActiveExerciseUiState)

private data class Prescription(
    val weightKg: Float?,
    val reps: Int?,
    val rationale: String,
    val isFirstTime: Boolean,
    val info: PrescriptionInfo? = null,
    val reason: PrescriptionReason? = null,
    val lastSession: LastSessionFacts? = null
)

class WorkoutViewModel(
    private val routineDayName: String,
    /** The routine this workout belongs to; null for a quick (empty) workout. */
    private val routineId: Long?,
    /** Non-null = rebuild this interrupted workout instead of starting a new one. */
    private val resumeWorkoutId: Long?,
    private val plannedExercises: List<PlannedExercise>,
    private val experienceLevel: ExperienceLevel,
    private val workoutRepository: WorkoutRepository,
    private val assessReadiness: AssessReadinessUseCase,
    private val finishWorkout: FinishWorkoutUseCase,
    private val suggestSwap: SuggestExerciseSwapUseCase,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val profileRepository: ProfileRepository,
    private val customExercises: CustomExerciseManager,
    private val settingsRepository: SettingsRepository,
    private val restAlert: RestAlert,
    private val restNotifier: RestNotifier = NoRestNotifier,
    /** Persists the session's exercise list (remove / add / swap) for Resume. Default: nothing stored. */
    private val sessionStore: SessionFlexStore = NoSessionFlexStore,
    private val calculateOverload: CalculateProgressiveOverloadUseCase = CalculateProgressiveOverloadUseCase(),
    /** Source of "now", today's date and the zone for finishing a workout. Tests pass a fixed clock. */
    private val clock: java.time.Clock = java.time.Clock.systemDefaultZone(),
    /** Today's check-in answer. Default: none, so no sheet is ever shown. */
    private val checkInStore: CheckInStore = NoCheckInStore,
    /** Local history for the plateau note. Null = no note. */
    private val historyRepository: HistoryRepository? = null,
    private val plateauSnoozeStore: PlateauSnoozeStore = NoPlateauSnoozeStore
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

    private var settings: AppSettings = AppSettings()

    /** Beginners never see or type RIR (see [isSimplifiedMode]). Read after [settings] is loaded. */
    private val simplified: Boolean get() = isSimplifiedMode(experienceLevel, settings.showRirAdvanced)

    /**
     * The automatic assessment used for every prescription of this session. Computed ONCE at session start
     * (the ViewModel survives rotation, so recomposition never re-assesses) and saved only on Finish.
     */
    private var assessment: Assessment? = null

    private val prescribeOverload = PrescribeOverloadUseCase(calculateOverload)

    private var restJob: Job? = null

    /** Owned by the ViewModel, so rotating the screen never starts a second AI call. */
    private var swapJob: Job? = null

    /** Serialises log/unlog writes so a fast tick-untick can never reorder in the database. */
    private val writeMutex = Mutex()

    /** Source of stable [SetRowUiState.rowId]s. */
    private var nextRowId = 1L

    /** Set when the session is discarded: every later input is ignored so nothing is written for a deleted workout. */
    private var discarded = false

    /**
     * Set BEFORE the finish coroutine starts, so a second Finish event (double tap before the sheet leaves
     * composition) is ignored. Without it the assessment is saved twice and a Red day counts as a streak of 2,
     * which would turn the next session into a false deload (review M5).
     */
    private var finishing = false

    /** The routine day as the session started with it (rebuilt from the planned items; empty for a quick workout). */
    private var flexSnapshot: List<RoutineExercise> = emptyList()

    /** Serialises writes of the exercise list. Declared before `init`, which already persists. */
    private val flexMutex = Mutex()

    private var removalCounter = 0L

    /** Completed by [onCheckIn]; the init coroutine waits on it before assessing readiness. */
    private val checkInAnswer = kotlinx.coroutines.CompletableDeferred<com.autofit.domain.model.CheckIn?>()

    /** Skip = null. Stored for today (so it is never asked twice) and releases the waiting workout start. */
    fun onCheckIn(answer: com.autofit.domain.model.CheckIn?) {
        if (checkInAnswer.isCompleted) return
        checkInStore.set(java.time.LocalDate.now(clock), answer)
        _uiState.update { it.copy(showCheckInSheet = false) }
        checkInAnswer.complete(answer)
    }

    init {
        // +15s / Skip pressed on the notification (or the service ending the rest) come back through the shared holder.
        viewModelScope.launch { restNotifier.snapshots.collect { adoptExternalRest(it) } }
        viewModelScope.launch {
            // Ask once a day, before prescriptions exist. Never on resume, never in Demo mode.
            val today = java.time.LocalDate.now(clock)
            // Switch off = no sheet, and the day is NOT marked asked, so a later chip tap on Today still works.
            val askCheckIn = settingsRepository.current().askCheckIn
            if (askCheckIn && resumeWorkoutId == null && !assessReadiness.isDemoActive() && !checkInStore.isAsked(today)) {
                _uiState.update { it.copy(showCheckInSheet = true) }
                checkInAnswer.await()
            }
            // Fresh automatic assessment (RHR + last session's RIR). No evidence at all -> YELLOW, never GREEN.
            val assessed = assessReadiness()
            assessment = assessed
            readinessLevel = assessed.level

            // Picker data for "Add Exercises". Missing profile -> treat as everything available.
            val allExercises = masterExerciseRepository.getAll().sortedBy { it.name.lowercase() }
            val equipment = profileRepository.observeProfile().first()?.availableEquipment ?: Equipment.GYM_ALL

            // Resume: keep the original workout row and clock; otherwise start a new workout.
            val resumed = resumeWorkoutId?.let { id -> workoutRepository.getUnfinishedWorkout()?.takeIf { it.id == id } }
            val startedAt = resumed?.startedAtMillis ?: System.currentTimeMillis()
            val workoutId = resumed?.id ?: workoutRepository.startWorkout(routineDayName, routineId)
            settings = settingsRepository.current()
            val stored = if (resumed != null) sessionStore.load(workoutId) else null
            flexSnapshot = stored?.snapshot ?: plannedSnapshot()
            val builtStates = when {
                stored != null -> rebuildFromStored(workoutId, allExercises, stored)
                resumed != null -> rebuildResumed(workoutId, allExercises)
                else -> plannedExercises.map { planned -> buildExerciseState(planned, workoutId).copy(templateName = planned.exercise.name) }
            }
            // Warm-ups are recomputed fresh every time (a resumed session does not restore warm-up ticks).
            val exerciseStates = withWarmups(builtStates)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    workoutId = workoutId,
                    routineDayName = routineDayName,
                    startedAtMillis = startedAt,
                    readinessLevel = readinessLevel,
                    readinessHasData = assessed.hasData,
                    readinessIsDeload = assessed.isDeload,
                    readinessBeginnerHold = simplified && assessed.redFromSelfReportOnly,
                    readinessCause = readinessCauseOf(assessed),
                    readinessIsDemo = assessed.isDemo,
                    allExercises = allExercises,
                    availableEquipment = equipment,
                    settings = settings,
                    simplified = simplified,
                    exercises = exerciseStates
                )
            }
            persistFlex()
        }
    }

    // ---------------------------------------------------------------- session structure (flex)

    private fun plannedSnapshot(): List<RoutineExercise> =
        if (routineId == null) emptyList() else plannedExercises.map { p ->
            RoutineExercise(
                exerciseName = p.exercise.name, sets = p.targetSets, repRangeLow = p.repRangeLow, repRangeHigh = p.repRangeHigh,
                targetRir = p.targetRir, kind = p.exercise.trackingType, minutes = p.minutes, effort = p.effort
            )
        }

    /**
     * Saves the exercise list so a removal, add or swap survives process death. The state is read INSIDE the lock, so
     * the last write always reflects the latest list even if two changes happen back to back.
     */
    private fun persistFlex() {
        val workoutId = _uiState.value.workoutId ?: return
        viewModelScope.launch {
            flexMutex.withLock {
                if (discarded) return@withLock
                val exercises = _uiState.value.exercises
                sessionStore.save(
                    SessionFlexState(
                        workoutId = workoutId, routineId = routineId, dayName = routineDayName, snapshot = flexSnapshot,
                        entries = exercises.map { SessionEntry(it.exercise.id, it.exercise.name, it.templateName) }
                    )
                )
            }
        }
    }

    /** Resume with a stored exercise list: exactly those exercises, in that order (removed ones stay gone). */
    private suspend fun rebuildFromStored(
        workoutId: Long,
        allExercises: List<MasterExercise>,
        stored: SessionFlexState
    ): List<ActiveExerciseUiState> {
        val logged = workoutRepository.getLoggedSets(workoutId)
        return stored.entries.mapNotNull { e ->
            val loggedHere = logged.filter { it.exerciseId == e.exerciseId }
            val planned = plannedExercises.firstOrNull { it.exercise.id == e.exerciseId && it.exercise.name.equals(e.templateName, true) }
            val state = if (planned != null) {
                overlayLogged(buildExerciseState(planned, workoutId), loggedHere, keepOnlyLogged = false)
            } else {
                val master = allExercises.firstOrNull { it.id == e.exerciseId } ?: return@mapNotNull null
                val base = buildNewExerciseState(master, workoutId).copy(
                    origin = if (e.templateName == null) ExerciseOrigin.ADDED else ExerciseOrigin.SWAPPED
                )
                overlayLogged(base, loggedHere, keepOnlyLogged = loggedHere.isNotEmpty())
            }
            state.copy(templateName = e.templateName)
        }
    }

    /**
     * Rebuilds an interrupted session: the plan in order, every logged set shown ticked with its saved values,
     * the remaining planned sets unticked with fresh prescriptions (completed-only history), and logged
     * exercises outside the plan (swapped/added earlier) appended with only their logged sets.
     * Limitation: a swap is not remembered as a swap; the original planned exercise reappears unticked.
     */
    private suspend fun rebuildResumed(workoutId: Long, allExercises: List<MasterExercise>): List<ActiveExerciseUiState> {
        val logged = workoutRepository.getLoggedSets(workoutId)
        val plan = planResume(plannedExercises.map { PlannedRef(it.exercise.id, it.targetSets) }, logged)
        return plan.mapNotNull { r ->
            val planned = plannedExercises.firstOrNull { it.exercise.id == r.exerciseId }
            if (planned != null) {
                overlayLogged(buildExerciseState(planned, workoutId), r.logged, keepOnlyLogged = false)
            } else {
                val master = allExercises.firstOrNull { it.id == r.exerciseId } ?: return@mapNotNull null
                val base = buildNewExerciseState(master, workoutId).copy(origin = ExerciseOrigin.ADDED)
                overlayLogged(base, r.logged, keepOnlyLogged = true)
            }
        }
    }

    private fun overlayLogged(state: ActiveExerciseUiState, logged: List<LoggedSetRecord>, keepOnlyLogged: Boolean): ActiveExerciseUiState {
        state.cardio?.let { card ->
            val saved = logged.firstNotNullOfOrNull { it.cardio } ?: return state
            return state.copy(
                cardio = card.copy(
                    minutesText = saved.minutes.toString(),
                    distanceKmText = saved.distanceMeters?.let { formatDistanceKm(it) } ?: "",
                    effort = saved.effort ?: card.effort,
                    isDone = true,
                    errorField = null
                )
            )
        }
        if (logged.isEmpty()) return if (keepOnlyLogged) state.copy(rows = emptyList()) else state
        val rows = state.rows.toMutableList()
        val maxSet = logged.maxOf { it.setNumber }
        while (rows.size < maxSet) {
            // An extra set the user added is not a prescription.
            rows += rows.last().copy(
                setNumber = rows.size + 1, rowId = nextRowId++, isDone = false, errorField = null,
                prescribedKg = null, prescribedReps = null
            )
        }
        val overlaid = rows.map { row ->
            val saved = logged.firstOrNull { it.setNumber == row.setNumber }
            if (saved == null) {
                row
            } else {
                row.copy(
                    kgText = formatNumber(saved.weightKg),
                    repsText = saved.reps.toString(),
                    rirText = saved.rirAchieved?.let { formatNumber(it) } ?: formatNumber(state.targetRir),
                    isDone = true,
                    errorField = null,
                    // Only a set saved as PLANNED is still "as planned"; anything else was typed, so a re-tick stays LOGGED.
                    touched = saved.rirSource != RirSource.PLANNED,
                    savedAsPlanned = saved.rirSource == RirSource.PLANNED,
                    // The stored prescription is the truth for a ticked row (the rebuilt one may differ after an edit).
                    prescribedKg = saved.prescribedWeightKg,
                    prescribedReps = saved.prescribedReps
                )
            }
        }
        // A resumed session keeps the effort tap: it is stored as an EFFORT_TAP estimate on the logged sets.
        val tap = logged.firstNotNullOfOrNull { effortFromRir(it.rirAchieved, it.rirSource) }
        return state.copy(rows = if (keepOnlyLogged) overlaid.filter { it.isDone } else overlaid, effortTap = tap)
    }

    private suspend fun buildExerciseState(planned: PlannedExercise, workoutId: Long): ActiveExerciseUiState {
        if (planned.exercise.isCardio) return buildCardioState(planned.exercise, planned.minutes, planned.effort)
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
        val previous = workoutRepository.getPreviousSessionSets(exercise.id, workoutId)
        // post-deload: the prescription works from the last non-deload session; the Previous column keeps `previous`.
        val reference = workoutRepository.getReferenceSessionSets(exercise.id, workoutId)
        val isBodyweight = exercise.equipmentType.equals("Bodyweight", ignoreCase = true)
        // The saved streak excludes today's assessment; consecutiveReds adds it when today is Red.
        val streakAdjusted = log?.let { l -> assessment?.let { l.copy(consecutiveRedFlags = it.consecutiveReds) } ?: l }
        // Barbell lifts get a prescription the user's plates can actually make (local maths, after the overload result).
        val loadable = if (Equipment.BARBELL in exercise.requiredEquipment) {
            LoadableSettings(settings.barWeightKg, settings.availablePlatesKg)
        } else {
            null
        }
        // Long break: days since the previous completed session of THIS exercise. Skipped in Demo mode (the demo shows the
        // readiness rules alone) and when there is no previous session.
        val daysSinceLast = if (assessment?.isDemo == true) null else {
            workoutRepository.getPreviousSessionCompletedAt(exercise.id, workoutId)
                ?.let { daysBetween(it, System.currentTimeMillis(), java.time.ZoneId.systemDefault()) }
        }
        // What the last two sessions of this exercise said about the prescriptions (Green weighted path only; the Demo
        // preview reads the same input).
        val calibration = if (log == null) Calibration.NORMAL else {
            calibrationFor(workoutRepository.getRecentSessionOutcomes(exercise.id, workoutId))
        }
        val prescription = resolvePrescription(
            streakAdjusted, reference, isBodyweight, repRangeLow, repRangeHigh, targetRir, loadable, daysSinceLast,
            weightStepFor(exercise, settings), calibration
        )
        val restSeconds = defaultRestSeconds(exercise.isCompound, settings)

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
            prescription = prescription.info,
            reason = prescription.reason,
            lastSession = prescription.lastSession,
            plateau = plateauFor(exercise),
            // First-time exercises only. prescribedKg/Reps stay null (set below): it is the user's choice, not a prescription.
            startingSuggestion = if (prescription.isFirstTime && !isBodyweight) {
                startingSuggestionFor(exercise, repRangeLow, targetRir, loadable)
            } else {
                null
            },
            rows = buildInitialRows(
                targetSets = targetSets,
                recommendedWeightKg = prescription.weightKg,
                recommendedReps = prescription.reps,
                repRangeLow = repRangeLow,
                targetRir = targetRir,
                previous = previous
            ).map {
                // Rep-based exercises leave "+kg" blank: the prescription is in reps.
                // Their prescribed weight is null too: reps only.
                val row = if (prescription.info?.basis == OverloadBasis.REPS) it.copy(kgText = "", prescribedKg = null) else it
                row.copy(rowId = nextRowId++, restSeconds = restSeconds)
            },
            restSeconds = restSeconds
        )
    }

    /**
     * Plateau note for [exercise]: none for cardio, without history, or while snoozed. Shown in Demo mode too: it reads
     * real history and changes no weight. Local reads only.
     */
    private suspend fun plateauFor(exercise: MasterExercise): Plateau? {
        val history = historyRepository ?: return null
        if (exercise.isCardio) return null
        val plateau = detectExercisePlateau(history.observeExerciseHistory(exercise.id).first(), clock.instant()) ?: return null
        return if (isPlateauSnoozed(plateauSnoozeStore.snoozedOn(exercise.id), LocalDate.now(clock))) null else plateau
    }

    /** Estimate for a never-logged lift from the user's own related lifts (local reads only, nothing goes to the AI). */
    private suspend fun startingSuggestionFor(
        exercise: MasterExercise,
        repMin: Int,
        targetRir: Float,
        loadable: LoadableSettings?
    ): StartingSuggestion? {
        val history = historyRepository ?: return null
        if (exercise.isCardio) return null
        val related = relatedLifts(exercise, masterExerciseRepository.getAll(), history.observeCompletedWorkouts().first(), clock.instant())
        return suggestStartingWeight(exercise, related, repMin, targetRir, weightStepFor(exercise, settings), loadable)
    }

    /**
     * Use: every NOT-done set of this exercise gets the suggested kg and reps as real text (blank rows included, so no
     * grey ghost is involved). Nothing is saved until a set is ticked, and prescribedKg/Reps stay null.
     */
    fun onUseStartingWeight(exerciseIndex: Int) {
        if (discarded) return
        updateExercise(exerciseIndex) { ex ->
            val s = ex.startingSuggestion ?: return@updateExercise ex
            val kg = formatNumber(s.weightKg)
            val reps = s.reps.toString()
            ex.copy(rows = ex.rows.map { if (it.isDone) it else it.withField(SetField.WEIGHT, kg).withField(SetField.REPS, reps) })
        }
        refreshWarmups()
    }

    /** "Not now": hide the plateau note for this exercise for [AutoFitConstants.PLATEAU_SNOOZE_DAYS] days. */
    fun onSnoozePlateau(exerciseIndex: Int) {
        val exercise = _uiState.value.exercises.getOrNull(exerciseIndex)?.exercise ?: return
        updateExercise(exerciseIndex) { it.copy(plateau = null) }
        viewModelScope.launch { plateauSnoozeStore.snooze(exercise.id, LocalDate.now(clock)) }
    }

    /**
     * A cardio exercise: local progression from its own last log ([prescribeCardio]); no weights, sets, RIR, rest,
     * warm-ups or loadable-weight maths. The card is prefilled so one tick logs it.
     */
    private suspend fun buildCardioState(exercise: MasterExercise, minutes: Int, effort: CardioEffort): ActiveExerciseUiState {
        val item = RoutineExercise(
            exerciseName = exercise.name, sets = 1, repRangeLow = 0, repRangeHigh = 0, targetRir = 0f,
            kind = TrackingType.CARDIO, minutes = minutes, effort = effort
        )
        val last = workoutRepository.getLastCardioResult(exercise.id)
        val rx = prescribeCardio(last, item, readinessLevel, assessment?.isDeload ?: false)
        return ActiveExerciseUiState(
            exercise = exercise,
            targetSets = 1,
            repRangeLow = 0,
            repRangeHigh = 0,
            targetRir = 0f,
            recommendedWeightKg = null,
            recommendedReps = null,
            isFirstTimeExercise = false,
            overloadRationale = rx.callout ?: "",
            rows = emptyList(),
            restSeconds = AutoFitConstants.REST_NONE_SECONDS,
            cardio = CardioUiState(
                targetMinutes = rx.minutes,
                targetEffort = rx.effort,
                minutesText = rx.minutes.toString(),
                effort = rx.effort,
                callout = rx.callout
            )
        )
    }

    /**
     * A brand-new exercise (Add Exercises AND swap): defaults from [defaultRoutineExercise], prescription and
     * Previous recomputed from THIS exercise's own history. Never inherits another exercise's target weight.
     */
    private suspend fun buildNewExerciseState(master: MasterExercise, workoutId: Long): ActiveExerciseUiState {
        val defaults = defaultRoutineExercise(master)
        if (master.isCardio) return buildCardioState(master, defaults.minutes, defaults.effort)
        // Beginners keep a target RIR internally (never shown) so readiness keeps working.
        val targetRir = if (simplified) AutoFitConstants.BEGINNER_TARGET_RIR else defaults.targetRir
        return buildStateFor(master, defaults.sets, defaults.repRangeLow, defaults.repRangeHigh, targetRir, workoutId)
    }

    /** Null log (never performed before) -> no auto-computed weight, ask the user to set a starting point instead. */
    private fun resolvePrescription(
        log: PerformanceLog?,
        previous: List<PreviousSet>,
        isBodyweight: Boolean,
        repRangeLow: Int,
        repRangeHigh: Int,
        targetRir: Float,
        loadable: LoadableSettings?,
        daysSinceLast: Int?,
        stepKg: Float,
        calibration: Calibration = Calibration.NORMAL
    ): Prescription {
        val recommendation: OverloadRecommendation = prescribeOverload(
            log, previous, isBodyweight, repRangeLow, repRangeHigh, targetRir, readinessLevel, loadable,
            simplified = simplified,
            // A Yellow that only means "no data" must not freeze a beginner (no wearable, no effort tap yet).
            hasRealSignal = assessment?.hasData ?: false,
            daysSinceLast = daysSinceLast,
            stepKg = stepKg,
            calibration = calibration,
            holdOnRed = simplified && (assessment?.redFromSelfReportOnly ?: false)
        ) ?: return Prescription(null, null, "No previous data for this exercise — enter your starting weight.", true)

        if (recommendation.basis == OverloadBasis.REPS) {
            // Reps are the overload variable; weight stays blank. Numbers are shown as computed.
            val info = PrescriptionInfo(
                actionType = recommendation.actionType,
                percentChange = recommendation.percentChange,
                previousWeightKg = 0f,
                recommendedWeightKg = 0f,
                basis = OverloadBasis.REPS,
                previousReps = previous.maxOf { it.reps },
                recommendedReps = recommendation.recommendedReps,
                repMax = repRangeHigh,
                topOfRange = recommendation.topOfRange
            )
            return Prescription(
                null, recommendation.recommendedReps, recommendation.rationale, false, info,
                reasonWithDemo(recommendation.reason), lastSessionFacts(previous)
            )
        }
        // Weighted path: `log` is non-null here (the entry point only returns WEIGHT for a non-null log).
        requireNotNull(log)
        val info = PrescriptionInfo(
            actionType = recommendation.actionType,
            percentChange = recommendation.percentChange,
            previousWeightKg = recommendation.referenceKg ?: log.lastWeightKg,
            recommendedWeightKg = recommendation.recommendedWeightKg,
            computedWeightKg = recommendation.computedWeightKg,
            rebasedRange = if (recommendation.rebasedFrom != null) repRangeLow..repRangeHigh else null
        )
        return Prescription(
            recommendation.recommendedWeightKg, recommendation.recommendedReps, recommendation.rationale, false, info,
            reasonWithDemo(recommendation.reason), lastSessionFacts(previous)
        )
    }

    /** Demo-mode readiness is labelled in the sentence ("Demo: ..."); the use case never sees the Demo flag. */
    private fun reasonWithDemo(reason: PrescriptionReason): PrescriptionReason =
        if (assessment?.isDemo == true) reason.copy(modifiers = reason.modifiers + ReasonModifier.DEMO) else reason

    /** The top-weight set of the last session (fewest reps among ties, the conservative reading), for "Based on". */
    private fun lastSessionFacts(previous: List<PreviousSet>): LastSessionFacts? {
        val topKg = previous.maxOfOrNull { it.weightKg } ?: return null
        val top = previous.filter { it.weightKg == topKg }.minByOrNull { it.reps } ?: return null
        val tap = effortFromRir(top.rirAchieved, top.rirSource)
        return LastSessionFacts(
            weightKg = top.weightKg, reps = top.reps,
            // A tap's estimated RIR is not a typed RIR: the beginner line says "felt Good" instead.
            rir = top.rirAchieved.takeIf { tap == null }, effort = tap
        )
    }

    // ---------------------------------------------------------------- set rows

    fun onSetFieldChanged(exerciseIndex: Int, setNumber: Int, field: SetField, text: String) {
        if (discarded) return
        updateRow(exerciseIndex, setNumber) { row ->
            if (row.isDone) row else row.withField(field, text)
        }
        // Editing the first set's weight changes the working weight the warm-ups are built from.
        if (field == SetField.WEIGHT && setNumber == _uiState.value.exercises.getOrNull(exerciseIndex)?.rows?.firstOrNull()?.setNumber) {
            refreshWarmups()
        }
    }

    // ------------------------------------------------------------------ warm-ups

    private fun candidatesOf(exercises: List<ActiveExerciseUiState>): List<WarmupCandidate> = exercises.map { ex ->
        WarmupCandidate(
            muscleGroup = ex.exercise.primaryMuscleGroup,
            isCompound = ex.exercise.isCompound,
            // Rep-based bodyweight work has no external weight to warm up to.
            isWeighted = !ex.exercise.isCardio && !ex.exercise.equipmentType.equals("Bodyweight", ignoreCase = true) &&
                ex.prescription?.basis != OverloadBasis.REPS,
            isBarbell = Equipment.BARBELL in ex.exercise.requiredEquipment,
            workingKg = ex.rows.firstOrNull()?.kgText?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }
        )
    }

    /**
     * Plans warm-ups for the whole session and applies them where the plan changed AND no working set of that exercise
     * is ticked. An unchanged plan is left alone, which keeps the user's ticks and removed rows.
     */
    private fun withWarmups(exercises: List<ActiveExerciseUiState>): List<ActiveExerciseUiState> {
        val plans = planWarmups(candidatesOf(exercises), settings.autoWarmups, settings.barWeightKg, settings.availablePlatesKg)
        return exercises.mapIndexed { i, ex ->
            val fresh = plans[i]
            if (fresh == ex.warmupPlan) {
                ex
            } else {
                val rebuilt = ex.copy(
                    warmupPlan = fresh,
                    warmups = fresh.mapIndexed { n, step -> WarmupRowUiState(nextRowId++, "W${n + 1}", step) },
                    warmupsOpen = true
                )
                recomputeWarmups(ex, rebuilt, anyWorkingSetTicked = ex.rows.any { it.isDone })
            }
        }
    }

    private fun refreshWarmups() {
        _uiState.update { st -> st.copy(exercises = withWarmups(st.exercises)) }
    }

    /** Session-only: no rest timer, nothing is saved. */
    fun onToggleWarmup(exerciseIndex: Int, warmupId: Long) {
        if (discarded) return
        updateExercise(exerciseIndex) { ex ->
            val target = ex.warmups.firstOrNull { it.id == warmupId } ?: return@updateExercise ex
            val warmups = ex.warmups.map { if (it.id == warmupId) it.copy(isDone = !it.isDone) else it }
            ex.copy(
                warmups = warmups,
                warmupsOpen = warmupsOpenAfterToggle(ex.warmupsOpen, !target.isDone, warmups.count { it.isDone }, warmups.size)
            )
        }
    }

    /** Tap on the "Warm-up" header: fold or unfold this exercise's warm-up rows. */
    fun onToggleWarmupsOpen(exerciseIndex: Int) {
        if (discarded) return
        updateExercise(exerciseIndex) { it.copy(warmupsOpen = !it.warmupsOpen) }
    }

    /** Swipe to remove one warm-up row (this session only). */
    fun onRemoveWarmup(exerciseIndex: Int, warmupId: Long) {
        if (discarded) return
        updateExercise(exerciseIndex) { ex -> ex.copy(warmups = ex.warmups.filterNot { it.id == warmupId }) }
    }

    fun onToggleSet(exerciseIndex: Int, setNumber: Int) {
        if (discarded) return
        val state = _uiState.value
        val workoutId = state.workoutId ?: return
        val exerciseState = state.exercises.getOrNull(exerciseIndex) ?: return
        val row = exerciseState.rows.firstOrNull { it.setNumber == setNumber } ?: return
        val exerciseId = exerciseState.exercise.id

        if (row.isDone) {
            // UNTICK = undo: remove the saved set and stop its rest timer.
            updateRow(exerciseIndex, setNumber) { it.copy(isDone = false, savedAsPlanned = false) }
            // The suggestion this tick caused is gone with it.
            updateExercise(exerciseIndex) { ex -> if (ex.setAdjust?.setNumber == setNumber) ex.copy(setAdjust = null) else ex }
            if (state.restTimer?.exerciseIndex == exerciseIndex && state.restTimer.setNumber == setNumber) {
                cancelRest()
            }
            viewModelScope.launch {
                writeMutex.withLock { if (!discarded) workoutRepository.unlogSet(workoutId, exerciseId, setNumber) }
            }
            return
        }

        val allowBlankWeight = exerciseState.exercise.equipmentType.equals("Bodyweight", ignoreCase = true)
        // A blank weight with a grey ghost above it logs the ghost, exactly like a typed value. Bodyweight keeps
        // "blank = bodyweight only", so it never takes a ghost.
        val ghostKg = if (!allowBlankWeight && row.kgText.isBlank()) ghostWeightFor(exerciseState.rows, setNumber) else null
        val effectiveKgText = ghostKg ?: row.kgText
        val parsed = parseSetInput(effectiveKgText, row.repsText, row.rirText, allowBlankWeight, rirRequired = !simplified)
        if (parsed is SetInputResult.Invalid) {
            updateRow(exerciseIndex, setNumber) { it.copy(errorField = parsed.field) }
            return
        }
        parsed as SetInputResult.Valid
        // done-as-planned: an untouched prescribed row (weight, reps and the prefilled target RIR) is saved as PLANNED, an
        // assumed RIR that accuracy and readiness skip. A ghost weight is not the prescription, so it counts as an edit.
        val asPlanned = !simplified && ghostKg == null && row.isUntouchedPrescription
        restNotifier.dismissAlert() // a "Rest over" alert is done with once the next set is ticked

        // Set-adjust: the set just saved may suggest a different weight for the not-done sets. Working sets only (this path
        // is never taken by warm-ups or cardio). Simplified mode types no RIR, so only the reps rule can fire there.
        val suggestion = if (exerciseState.adjustDismissed) null else suggestSetAdjustment(
            loggedKg = parsed.weightKg,
            loggedReps = parsed.reps,
            loggedRir = if (simplified) null else parsed.rir,
            targetRir = exerciseState.targetRir,
            repMin = exerciseState.repRangeLow,
            repMax = exerciseState.repRangeHigh,
            readiness = readinessLevel,
            isDeload = assessment?.isDeload ?: false,
            remainingSets = exerciseState.rows.count { !it.isDone && it.setNumber != setNumber },
            stepsAlreadyApplied = exerciseState.adjustSteps,
            loadable = if (Equipment.BARBELL in exerciseState.exercise.requiredEquipment) {
                LoadableSettings(settings.barWeightKg, settings.availablePlatesKg)
            } else null,
            stepKg = weightStepFor(exerciseState.exercise, settings),
            // post-deload 2.6: on a deload day a set done as prescribed is not "harder than planned".
            prescribedReps = row.prescribedReps
        )

        updateExercise(exerciseIndex) { ex ->
            ex.copy(
                // A new tick replaces any pending suggestion (a null result clears it).
                setAdjust = suggestion?.let { PendingSetAdjust(setNumber, it) },
                rows = ex.rows.map { r ->
                    when {
                        r.setNumber == setNumber -> r.copy(
                            isDone = true, errorField = null, kgText = effectiveKgText,
                            touched = r.touched || ghostKg != null, savedAsPlanned = asPlanned
                        )
                        // Carry the weight forward so the user types it once per exercise. It only counts as a change when it
                        // differs from the row's plan (a blank bodyweight row carries 0 and stays "as planned").
                        r.setNumber > setNumber && !r.isDone && r.kgText.isBlank() ->
                            r.copy(
                                kgText = formatNumber(parsed.weightKg),
                                touched = r.touched || parsed.weightKg != (r.prescribedKg ?: 0f)
                            )
                        else -> r
                    }
                }
            )
        }
        // Rest 0 = no timer, and any running timer (another set's) is left alone.
        if (row.restSeconds > AutoFitConstants.REST_NONE_SECONDS) startRest(exerciseIndex, setNumber, row.restSeconds)

        // Typed RIR is LOGGED (PLANNED when untouched). In simplified mode nothing is typed: the exercise's effort tap
        // (if any) is the estimate.
        val tap = exerciseState.effortTap
        val rirToStore = if (simplified) tap?.estimatedRir else parsed.rir
        val sourceToStore = when {
            asPlanned -> RirSource.PLANNED
            !simplified -> RirSource.LOGGED
            tap != null -> RirSource.EFFORT_TAP
            else -> null
        }
        viewModelScope.launch {
            writeMutex.withLock {
                if (discarded) return@withLock
                workoutRepository.logSet(
                    workoutId = workoutId,
                    exerciseId = exerciseId,
                    setNumber = setNumber,
                    weightKg = parsed.weightKg,
                    reps = parsed.reps,
                    rirAchieved = rirToStore,
                    rirSource = sourceToStore,
                    targetRir = exerciseState.targetRir,
                    // Stamped when the row was built: not what was typed, ghosted or set-adjusted.
                    prescribedWeightKg = row.prescribedKg,
                    prescribedReps = row.prescribedReps
                )
            }
        }
    }

    /**
     * Apply: every NOT-done set of this exercise gets the suggested weight as real text (so no grey ghost from set 1 can
     * override it); reps and RIR are untouched and nothing is saved until a set is ticked, like any typed weight.
     */
    fun onApplySetAdjust(exerciseIndex: Int) {
        if (discarded) return
        updateExercise(exerciseIndex) { ex ->
            val pending = ex.setAdjust ?: return@updateExercise ex
            val text = formatNumber(pending.adjustment.newKg)
            ex.copy(
                rows = ex.rows.map { if (it.isDone) it else it.withField(SetField.WEIGHT, text) },
                setAdjust = null,
                adjustSteps = ex.adjustSteps + 1
            )
        }
        refreshWarmups() // the working weight may have changed if set 1 was not ticked yet
    }

    /** Dismiss: no more suggestions for this exercise in this workout. */
    fun onDismissSetAdjust(exerciseIndex: Int) {
        if (discarded) return
        updateExercise(exerciseIndex) { it.copy(setAdjust = null, adjustDismissed = true) }
    }

    /**
     * The beginner "How did that feel?" tap. Stored as an estimated RIR (Easy 3, Good 2, Hard 0) on EVERY working
     * set of this exercise in this session; a different tap overwrites. Allowed until Finish, once something of the
     * exercise is ticked. Later sets of the exercise pick the same estimate up in [onToggleSet].
     */
    fun onEffortTap(exerciseIndex: Int, tap: EffortTap) {
        if (discarded || !simplified) return
        val state = _uiState.value
        val workoutId = state.workoutId ?: return
        val exerciseState = state.exercises.getOrNull(exerciseIndex) ?: return
        if (exerciseState.cardio != null || !exerciseState.anyDone) return
        val exerciseId = exerciseState.exercise.id
        updateExercise(exerciseIndex) { it.copy(effortTap = tap) }
        viewModelScope.launch {
            writeMutex.withLock { if (!discarded) workoutRepository.setExerciseEffort(workoutId, exerciseId, tap) }
        }
    }

    // ------------------------------------------------------------------ cardio card

    fun onCardioMinutesChanged(exerciseIndex: Int, text: String) = updateCardio(exerciseIndex) { if (it.isDone) it else it.copy(minutesText = text, errorField = null) }

    fun onCardioDistanceChanged(exerciseIndex: Int, text: String) = updateCardio(exerciseIndex) { if (it.isDone) it else it.copy(distanceKmText = text, errorField = null) }

    fun onCardioEffortChanged(exerciseIndex: Int, effort: CardioEffort) = updateCardio(exerciseIndex) { if (it.isDone) it else it.copy(effort = effort) }

    /** One tick logs the whole cardio item (no rest timer); a second tick undoes it. */
    fun onToggleCardio(exerciseIndex: Int) {
        if (discarded) return
        val state = _uiState.value
        val workoutId = state.workoutId ?: return
        val ex = state.exercises.getOrNull(exerciseIndex) ?: return
        val card = ex.cardio ?: return
        val exerciseId = ex.exercise.id

        if (card.isDone) {
            updateCardio(exerciseIndex) { it.copy(isDone = false) }
            viewModelScope.launch {
                writeMutex.withLock { if (!discarded) workoutRepository.unlogSet(workoutId, exerciseId, 1) }
            }
            return
        }
        val parsed = parseCardioInput(card.minutesText, card.distanceKmText, card.effort)
        if (parsed is CardioInputResult.Invalid) {
            updateCardio(exerciseIndex) { it.copy(errorField = parsed.field) }
            return
        }
        parsed as CardioInputResult.Valid
        updateCardio(exerciseIndex) { it.copy(isDone = true, errorField = null) }
        viewModelScope.launch {
            writeMutex.withLock { if (!discarded) workoutRepository.logCardio(workoutId, exerciseId, parsed.result) }
        }
    }

    private fun updateCardio(exerciseIndex: Int, transform: (CardioUiState) -> CardioUiState) {
        updateExercise(exerciseIndex) { ex ->
            val card = ex.cardio
            if (card == null) ex else ex.copy(cardio = transform(card))
        }
    }

    fun onAddSet(exerciseIndex: Int) {
        if (discarded) return
        updateExercise(exerciseIndex) { ex -> ex.withAddedSet(nextRowId++) }
    }

    /**
     * Swipe-delete a set. Later rows shift down by one (ticks, text and rest kept) and the saved
     * rows are renumbered the same way, whether or not this set was ever ticked.
     */
    fun onDeleteSet(exerciseIndex: Int, setNumber: Int) {
        if (discarded) return
        val state = _uiState.value
        val workoutId = state.workoutId ?: return
        val ex = state.exercises.getOrNull(exerciseIndex) ?: return
        if (ex.rows.size <= 1 || ex.rows.none { it.setNumber == setNumber }) return
        val exerciseId = ex.exercise.id

        updateExercise(exerciseIndex) { e -> e.withoutSet(setNumber) }
        val timer = state.restTimer
        if (timer != null && timer.exerciseIndex == exerciseIndex) {
            val newSet = remapTimerSetNumber(timer.setNumber, setNumber)
            if (newSet == null) cancelRest()
            else _uiState.update { it.copy(restTimer = it.restTimer?.copy(setNumber = newSet)) }
        }
        viewModelScope.launch {
            writeMutex.withLock {
                if (!discarded) workoutRepository.deleteSetAndRenumber(workoutId, exerciseId, setNumber)
            }
        }
    }

    /** Reorders exercises; ticked sets travel with their exercise and the running timer follows it. */
    fun onMoveExercise(from: Int, to: Int) {
        if (discarded) return
        val state = _uiState.value
        // A swap in flight updates by index, so don't shuffle underneath it.
        if (state.exercises.any { it.isSwapping }) return
        val moved = moveItem(state.exercises, from, to)
        if (moved === state.exercises) return
        _uiState.update { st ->
            st.copy(
                exercises = moved,
                restTimer = st.restTimer?.copy(exerciseIndex = remapTimerExerciseIndex(st.restTimer.exerciseIndex, from, to))
            )
        }
        refreshWarmups() // "first compound for the muscle" depends on the order
        persistFlex()
    }

    // ------------------------------------------------------------ remove exercise

    /** Header menu "Remove exercise": immediate with Undo when nothing is ticked, otherwise ask first. */
    fun onRemoveExercise(exerciseIndex: Int) {
        if (discarded) return
        val ex = _uiState.value.exercises.getOrNull(exerciseIndex) ?: return
        if (ex.isSwapping) return
        if (!ex.anyDone) {
            removeNow(ex.exercise.id, undoable = true)
            return
        }
        val count = if (ex.cardio != null) 1 else ex.rows.count { it.isDone }
        _uiState.update { it.copy(removeConfirm = RemoveConfirm(ex.exercise.id, ex.exercise.name, count, ex.cardio != null)) }
    }

    fun onConfirmRemove() {
        val confirm = _uiState.value.removeConfirm ?: return
        _uiState.update { it.copy(removeConfirm = null) }
        removeNow(confirm.exerciseId, undoable = false)
    }

    fun onDismissRemove() {
        _uiState.update { it.copy(removeConfirm = null) }
    }

    private fun removeNow(exerciseId: Long, undoable: Boolean) {
        val state = _uiState.value
        val workoutId = state.workoutId ?: return
        val index = state.exercises.indexOfFirst { it.exercise.id == exerciseId }
        val removed = state.exercises.getOrNull(index) ?: return

        // A swap sheet for this exercise would act on something that is gone.
        val sheet = state.swapSheet
        val sheetIsForIt = when (sheet) {
            is SwapSheetState.Loading -> sheet.exerciseId == exerciseId
            is SwapSheetState.Suggestion -> sheet.exerciseId == exerciseId
            is SwapSheetState.CandidateList -> sheet.exerciseId == exerciseId
            is SwapSheetState.Failed -> sheet.exerciseId == exerciseId
            else -> false
        }
        if (sheetIsForIt) onSwapDismiss()

        // A rest timer started by this exercise is cancelled (notification cleared); a later exercise's timer shifts down.
        val timer = state.restTimer
        if (timer != null && timer.exerciseIndex == index) cancelRest()

        val token = ++removalCounter
        _uiState.update { st ->
            val remaining = st.exercises.filterIndexed { i, _ -> i != index }
            val shifted = st.restTimer?.takeIf { it.exerciseIndex > index }?.let { it.copy(exerciseIndex = it.exerciseIndex - 1) } ?: st.restTimer
            st.copy(
                exercises = remaining,
                restTimer = shifted,
                lastRemoved = if (undoable) RemovedExerciseUi(token, index, removed) else null
            )
        }
        refreshWarmups() // "first compound for the muscle" may now be another exercise
        persistFlex()

        if (undoable) {
            // Nothing was ticked, so nothing was saved: only the Undo window to keep.
            viewModelScope.launch {
                delay(AutoFitConstants.REMOVE_UNDO_MS)
                _uiState.update { if (it.lastRemoved?.token == token) it.copy(lastRemoved = null) else it }
            }
        } else {
            // Ticked sets are discarded for good: no undo after confirming.
            viewModelScope.launch {
                writeMutex.withLock { workoutRepository.removeExerciseFromWorkout(workoutId, exerciseId) }
            }
        }
    }

    fun onUndoRemove() {
        if (discarded) return
        val removed = _uiState.value.lastRemoved ?: return
        _uiState.update { st ->
            val at = removed.index.coerceIn(0, st.exercises.size)
            val list = st.exercises.toMutableList().also { it.add(at, removed.exercise) }
            val shifted = st.restTimer?.takeIf { it.exerciseIndex >= at }?.let { it.copy(exerciseIndex = it.exerciseIndex + 1) } ?: st.restTimer
            st.copy(exercises = list, restTimer = shifted, lastRemoved = null)
        }
        refreshWarmups()
        persistFlex()
    }

    /** Creates a custom exercise from the picker; on success it joins this session's picker list at once. */
    suspend fun createCustomExercise(draft: ExerciseDraft): CustomExerciseResult =
        customExercises.create(draft.name, draft.muscleGroup, draft.required, draft.isCompound, draft.trackingType).also { result ->
            if (result is CustomExerciseResult.Saved) {
                _uiState.update { it.copy(allExercises = (it.allExercises + result.exercise).sortedBy { e -> e.name.lowercase() }) }
            }
        }

    /** Appends picked exercises for THIS session only (the saved routine is untouched). */
    fun addExercises(masters: List<MasterExercise>) {
        if (discarded) return
        val workoutId = _uiState.value.workoutId ?: return
        viewModelScope.launch {
            for (master in masters) {
                if (_uiState.value.exercises.any { it.exercise.id == master.id }) continue
                val fresh = buildNewExerciseState(master, workoutId)
                if (discarded) return@launch
                _uiState.update { it.copy(exercises = it.exercises + fresh.copy(origin = ExerciseOrigin.ADDED, templateName = null)) }
                refreshWarmups()
                persistFlex()
            }
        }
    }

    // -------------------------------------------------------------- rest timer

    private fun startRest(exerciseIndex: Int, setNumber: Int, totalSeconds: Int) {
        val endsAt = System.currentTimeMillis() + totalSeconds * 1000L
        val timer = RestTimerState(exerciseIndex, setNumber, endsAt, totalSeconds)
        _uiState.update { it.copy(restTimer = timer) }
        scheduleRestEnd(endsAt)
        mirrorToNotification(timer)
    }

    /**
     * The ViewModel's [RestTimerState] stays the source of truth; the notification service only mirrors it. Skipped when
     * the setting is off or the system blocks notifications (then everything stays in-app). The permission dialog is
     * requested lazily here, on the first rest of the install, never at app start.
     */
    private fun mirrorToNotification(timer: RestTimerState) {
        viewModelScope.launch {
            val current = settingsRepository.current()
            if (!current.restNotifications) return@launch
            if (!restNotifier.canNotify()) {
                if (restNotifier.needsPermissionRequest() && !current.notificationPermissionAsked) {
                    settingsRepository.markNotificationPermissionAsked()
                    _uiState.update { it.copy(askNotificationPermission = true) }
                }
                return@launch
            }
            // The timer may have ended or been replaced while the settings were read.
            if (_uiState.value.restTimer?.endsAtMillis == timer.endsAtMillis) restNotifier.publish(snapshotOf(timer))
        }
    }

    private fun snapshotOf(timer: RestTimerState): RestSnapshot {
        val exercises = _uiState.value.exercises.map { RestExercise(it.exercise.name, it.rows.size) }
        val next = nextSetAfter(exercises, timer.exerciseIndex, timer.setNumber)
        return RestSnapshot(timer.endsAtMillis, timer.totalSeconds, next?.first, next?.second)
    }

    /** The screen showed the permission dialog (or the user answered it). */
    fun onNotificationPermissionResult() {
        _uiState.update { it.copy(askNotificationPermission = false) }
        // If it was granted, start mirroring the rest that is running right now.
        _uiState.value.restTimer?.let { if (restNotifier.canNotify()) mirrorToNotification(it) }
    }

    /** Applies a change made on the notification: Skip ends our timer, +15s moves its end. */
    private fun adoptExternalRest(external: RestSnapshot?) {
        val timer = _uiState.value.restTimer ?: return
        if (external == null) {
            // Natural end also nulls the holder (after our own job fired); only an EARLY null is a Skip.
            if (System.currentTimeMillis() < timer.endsAtMillis - 1_000L) cancelRestLocally()
            return
        }
        if (external.endsAtMillis != timer.endsAtMillis) {
            val updated = timer.copy(endsAtMillis = external.endsAtMillis, totalSeconds = external.totalSeconds)
            _uiState.update { it.copy(restTimer = updated) }
            scheduleRestEnd(updated.endsAtMillis)
        }
    }

    private fun scheduleRestEnd(endsAtMillis: Long) {
        restJob?.cancel()
        restJob = viewModelScope.launch {
            delay((endsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L))
            // In the background the notification alert vibrates instead; in the foreground it is this vibration only.
            if (!restNotifier.willAlertInBackground()) restAlert.onRestFinished()
            _uiState.update { it.copy(restTimer = null) }
            // The service owns the end of a mirrored rest (alert, then stop); nothing to clear here.
        }
    }

    private fun cancelRest() {
        cancelRestLocally()
        restNotifier.clear()
    }

    private fun cancelRestLocally() {
        restJob?.cancel()
        restJob = null
        _uiState.update { it.copy(restTimer = null) }
    }

    fun onSkipRest() = cancelRest()

    /** Adjusts the RUNNING timer only (±[com.autofit.domain.common.AutoFitConstants.REST_ADJUST_STEP_SEC] from the UI). */
    fun onAdjustRest(deltaSeconds: Int) {
        val timer = _uiState.value.restTimer ?: return
        val newTotal = adjustRestSeconds(timer.totalSeconds, deltaSeconds)
        val appliedDelta = newTotal - timer.totalSeconds
        val updated = timer.copy(totalSeconds = newTotal, endsAtMillis = timer.endsAtMillis + appliedDelta * 1000L)
        _uiState.update { it.copy(restTimer = updated) }
        scheduleRestEnd(updated.endsAtMillis)
        if (restNotifier.isActive()) restNotifier.publish(snapshotOf(updated))
    }

    /** Removes rest after one set (never deletes the set). Cancels that set's timer if it is running. */
    fun onRemoveRest(exerciseIndex: Int, setNumber: Int) {
        if (discarded) return
        updateRow(exerciseIndex, setNumber) { it.copy(restSeconds = AutoFitConstants.REST_NONE_SECONDS) }
        val timer = _uiState.value.restTimer
        if (timer != null && timer.exerciseIndex == exerciseIndex && timer.setNumber == setNumber) cancelRest()
    }

    /** Sets ONE set's rest to an exact value ("Add 2:00 rest" / "Reset to 2:00" in the rest dialog). */
    fun onSetRest(exerciseIndex: Int, setNumber: Int, seconds: Int) {
        if (discarded) return
        updateRow(exerciseIndex, setNumber) { it.copy(restSeconds = seconds.coerceIn(AutoFitConstants.REST_NONE_SECONDS, AutoFitConstants.REST_MAX_SECONDS)) }
    }

    /** Rest dialog stepper for ONE set. */
    fun onAdjustSetRest(exerciseIndex: Int, setNumber: Int, deltaSeconds: Int) {
        if (discarded) return
        updateRow(exerciseIndex, setNumber) { it.copy(restSeconds = adjustSetRestSeconds(it.restSeconds, deltaSeconds)) }
    }

    /** Copies this set's rest to every not-done set and makes it the exercise default for new sets. */
    fun onApplyRestToAll(exerciseIndex: Int, setNumber: Int) {
        if (discarded) return
        val seconds = _uiState.value.exercises.getOrNull(exerciseIndex)
            ?.rows?.firstOrNull { it.setNumber == setNumber }?.restSeconds ?: return
        updateExercise(exerciseIndex) { ex ->
            ex.copy(
                restSeconds = seconds,
                rows = ex.rows.map { if (it.isDone) it else it.copy(restSeconds = seconds) }
            )
        }
    }

    // -------------------------------------------------------------------- swap

    /** Opens the swap sheet. Refused while any set of this exercise is ticked (logged sets must not move to another exercise). */
    fun onSwapRequested(exerciseIndex: Int) {
        if (discarded || swapJob?.isActive == true) return
        val state = _uiState.value
        val current = state.exercises.getOrNull(exerciseIndex) ?: return
        if (current.anyDone || current.isSwapping) return

        val inWorkout = state.exercises.map { it.exercise.name }.toSet()
        val candidates = selectSwapCandidates(current.exercise, state.allExercises, state.availableEquipment, inWorkout)
        if (candidates.isEmpty()) {
            _uiState.update { it.copy(swapSheet = SwapSheetState.NoCandidates(current.exercise.name)) }
            return
        }
        val id = current.exercise.id
        _uiState.update { it.copy(swapSheet = SwapSheetState.Loading(id, current.exercise.name, candidates)) }

        swapJob = viewModelScope.launch {
            val result = suggestSwap(current.exercise, state.allExercises, state.availableEquipment, inWorkout)
            val sheet = _uiState.value.swapSheet
            if (sheet !is SwapSheetState.Loading || sheet.exerciseId != id) return@launch // cancelled or switched to the list
            val name = current.exercise.name
            val next = when (result) {
                is SwapResult.Suggested ->
                    SwapSheetState.Suggestion(id, name, result.exercise, result.reason, result.source == SwapSource.CACHE, result.candidates)
                SwapResult.NoCandidates -> SwapSheetState.NoCandidates(name)
                is SwapResult.LocalOnly -> SwapSheetState.CandidateList(id, name, result.candidates)
                is SwapResult.Failed -> SwapSheetState.Failed(id, name, result.reason, result.candidates)
            }
            _uiState.update { it.copy(swapSheet = next) }
        }
    }

    fun onSwapDismiss() {
        swapJob?.cancel()
        swapJob = null
        _uiState.update { it.copy(swapSheet = SwapSheetState.Hidden) }
    }

    fun onSwapPickFromList() {
        swapJob?.cancel()
        swapJob = null
        _uiState.update { st ->
            val next = when (val sheet = st.swapSheet) {
                is SwapSheetState.Loading -> SwapSheetState.CandidateList(sheet.exerciseId, sheet.currentName, sheet.candidates)
                is SwapSheetState.Suggestion -> SwapSheetState.CandidateList(sheet.exerciseId, sheet.currentName, sheet.candidates)
                else -> sheet
            }
            st.copy(swapSheet = next)
        }
    }

    fun onSwapSelect(master: MasterExercise) {
        _uiState.update { st ->
            val next = when (val sheet = st.swapSheet) {
                is SwapSheetState.CandidateList -> sheet.copy(selected = master)
                is SwapSheetState.Failed -> sheet.copy(selected = master)
                else -> sheet
            }
            st.copy(swapSheet = next)
        }
    }

    /** Replaces the exercise for THIS session only; manual picks are never written to the swap cache. */
    fun onSwapConfirm() {
        val (exerciseId, chosen) = when (val sheet = _uiState.value.swapSheet) {
            is SwapSheetState.Suggestion -> sheet.exerciseId to sheet.suggestion
            is SwapSheetState.CandidateList -> sheet.exerciseId to (sheet.selected ?: return)
            is SwapSheetState.Failed -> sheet.exerciseId to (sheet.selected ?: return)
            else -> return
        }
        onSwapDismiss()
        if (discarded) return
        val workoutId = _uiState.value.workoutId ?: return
        val state = _uiState.value
        val index = state.exercises.indexOfFirst { it.exercise.id == exerciseId }
        val current = state.exercises.getOrNull(index) ?: return
        // Re-checked: a set may have been ticked, or the pick added elsewhere, while the sheet was open.
        if (current.anyDone || state.exercises.any { it.exercise.id == chosen.id }) return

        updateExercise(index) { it.copy(isSwapping = true) }
        viewModelScope.launch {
            val fresh = buildNewExerciseState(chosen, workoutId)
            if (discarded) return@launch
            val at = _uiState.value.exercises.indexOfFirst { it.exercise.id == exerciseId }
            // The new exercise fills the SAME routine item: it is "swapped" for the template (null stays "added").
            if (at >= 0) updateExercise(at) { old -> fresh.copy(origin = ExerciseOrigin.SWAPPED, templateName = old.templateName) }
            refreshWarmups()
            persistFlex()
        }
    }

    // ------------------------------------------------------------------ finish

    fun onFinishClicked() {
        if (_uiState.value.exercises.isEmpty()) return // nothing to finish: add exercises or cancel
        val (done, total) = countWorkingSets(_uiState.value.exercises)
        when (val outcome = finishOutcome(done, total)) {
            FinishOutcome.DiscardEmpty -> _uiState.update { it.copy(showEmptyFinishConfirm = true) }
            // Both open the same Finish sheet (it carries the unticked warning and the time choice).
            is FinishOutcome.ConfirmUnticked -> _uiState.update { it.copy(finishSheetUnticked = outcome.count) }
            FinishOutcome.FinishNow -> _uiState.update { it.copy(finishSheetUnticked = 0) }
        }
    }

    fun onConfirmDiscardEmpty() {
        _uiState.update { it.copy(showEmptyFinishConfirm = false) }
        discardWorkout()
    }

    fun onDismissEmptyFinish() {
        _uiState.update { it.copy(showEmptyFinishConfirm = false) }
    }

    /** [times] null = automatic (started when the session did, ended now). */
    fun onConfirmFinish(times: WorkoutTimes?) {
        if (finishing || _uiState.value.isCompleted) return
        if (times != null && validateWorkoutTimes(times.startMillis, times.endMillis, clock.millis()) != null) return
        _uiState.update { it.copy(finishSheetUnticked = null) }
        completeWorkout(times)
    }

    fun onDismissFinishSheet() {
        _uiState.update { it.copy(finishSheetUnticked = null) }
    }

    /**
     * Deletes the whole session. [discarded] is set FIRST so late taps are ignored; queued writes that
     * still run (the Mutex is FIFO) see the flag and skip, then the delete itself runs last.
     */
    fun discardWorkout() {
        if (discarded) return
        discarded = true
        cancelRest()
        val workoutId = _uiState.value.workoutId
        viewModelScope.launch {
            if (workoutId != null) writeMutex.withLock { workoutRepository.discardWorkout(workoutId) }
            _uiState.update { it.copy(isDiscarded = true) }
        }
    }

    private fun completeWorkout(times: WorkoutTimes?) {
        if (discarded || finishing || _uiState.value.isCompleted) return
        val workoutId = _uiState.value.workoutId ?: return
        finishing = true
        viewModelScope.launch {
            // Wait for any in-flight tick/untick writes so they are not lost.
            // Completes the workout and saves the assessment used for it (one row per finished workout).
            writeMutex.withLock { finishWorkout(workoutId, assessment, java.time.LocalDate.now(clock), times, clock.zone) }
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
        private val routineId: Long?,
        private val resumeWorkoutId: Long?,
        private val plannedExercises: List<PlannedExercise>,
        private val experienceLevel: ExperienceLevel,
        private val workoutRepository: WorkoutRepository,
        private val assessReadiness: AssessReadinessUseCase,
        private val finishWorkout: FinishWorkoutUseCase,
        private val suggestSwap: SuggestExerciseSwapUseCase,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val profileRepository: ProfileRepository,
        private val customExercises: CustomExerciseManager,
        private val settingsRepository: SettingsRepository,
        private val restAlert: RestAlert,
        private val restNotifier: RestNotifier,
        private val sessionStore: SessionFlexStore = NoSessionFlexStore,
        private val checkInStore: CheckInStore = NoCheckInStore,
        private val historyRepository: HistoryRepository? = null,
        private val plateauSnoozeStore: PlateauSnoozeStore = NoPlateauSnoozeStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkoutViewModel(
                routineDayName = routineDayName,
                routineId = routineId,
                resumeWorkoutId = resumeWorkoutId,
                plannedExercises = plannedExercises,
                experienceLevel = experienceLevel,
                workoutRepository = workoutRepository,
                assessReadiness = assessReadiness,
                finishWorkout = finishWorkout,
                suggestSwap = suggestSwap,
                masterExerciseRepository = masterExerciseRepository,
                profileRepository = profileRepository,
                customExercises = customExercises,
                settingsRepository = settingsRepository,
                restAlert = restAlert,
                restNotifier = restNotifier,
                sessionStore = sessionStore,
                checkInStore = checkInStore,
                historyRepository = historyRepository,
                plateauSnoozeStore = plateauSnoozeStore
            ) as T
        }
    }
}
