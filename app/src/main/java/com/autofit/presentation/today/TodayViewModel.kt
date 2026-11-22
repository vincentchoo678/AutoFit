package com.autofit.presentation.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.dashboard.cardioMinutesThisWeek
import com.autofit.domain.dashboard.plannedWeeklyCardioMinutes
import com.autofit.domain.dashboard.Insight
import com.autofit.domain.dashboard.RecentPr
import com.autofit.domain.dashboard.WeekProgress
import com.autofit.domain.dashboard.bestImprover
import com.autofit.domain.dashboard.buildInsights
import com.autofit.domain.dashboard.stalledExercise
import com.autofit.domain.dashboard.goalStreakWeeks
import com.autofit.domain.dashboard.nextRoutineDay
import com.autofit.domain.dashboard.recentPersonalBests
import com.autofit.domain.dashboard.weekProgress
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.WeekCount
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.history.workoutsPerWeek
import com.autofit.domain.measurements.Measurement
import com.autofit.domain.measurements.MeasurementRepository
import com.autofit.domain.measurements.MeasurementTrend
import com.autofit.domain.measurements.MeasurementType
import com.autofit.domain.measurements.measurementTrend
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.readiness.CheckInStore
import com.autofit.domain.readiness.canEditCheckInToday
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.UserProfile
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.routine.SavedRoutine
import com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.UnfinishedStatus
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.presentation.workout.resumePlannedExercises
import com.autofit.domain.routine.lastCompletedDayName
import com.autofit.domain.routine.summarizeExercises
import com.autofit.presentation.routine.resolvePlannedExercises
import com.autofit.presentation.workout.PlannedExercise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The day suggested as "Up next", with the summary lines the card shows. */
data class UpNext(
    val day: RoutineDay,
    val exerciseSummary: String,
    val exerciseCount: Int,
    val setCount: Int
)

data class StartPayload(
    val routineId: Long?,
    val dayName: String,
    val exercises: List<PlannedExercise>,
    /** Non-null = resume this interrupted workout. */
    val resumeWorkoutId: Long? = null
)

data class TodayUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val assessment: Assessment? = null,
    val healthConnect: HealthConnectAvailability = HealthConnectAvailability.PermissionsNotGranted,
    val hasRoutine: Boolean = false,
    val upNext: UpNext? = null,
    val week: WeekProgress? = null,
    /** "Cardio this week": minutes done / planned by the active routine (planned 0 = hidden). */
    val cardioDoneMin: Int = 0,
    val cardioPlannedMin: Int = 0,
    val streakWeeks: Int = 0,
    val insights: List<Insight> = emptyList(),
    val weeklyBars: List<WeekCount> = emptyList(),
    val goalPerWeek: Int = 3,
    val weight: MeasurementTrend = MeasurementTrend(null, null, emptyList()),
    val latestBodyFat: Double? = null,
    val latestWaist: Double? = null,
    val recentPrs: List<RecentPr> = emptyList(),
    val nowMillis: Long = System.currentTimeMillis(),
    /** One-shot: set when "Start workout" resolved its exercises; the screen navigates and clears it. */
    val startPayload: StartPayload? = null,
    val errorMessage: String? = null,
    /** A workout that was started but never finished or discarded (None when there is nothing to offer). */
    val unfinished: UnfinishedStatus = UnfinishedStatus.None,
    /** profile-v2: an existing profile saved before age and daily activity existed. Today asks once, inline. */
    val missingAge: Boolean = false,
    val missingActivity: Boolean = false,
    /** Same rule as the Readiness screen (see canEditCheckInToday): the chips on the readiness card are shown. */
    val canEditCheckIn: Boolean = false
) {
    val profileNeedsInfo: Boolean get() = missingAge || missingActivity
}

/**
 * Today dashboard. Everything is computed LOCALLY from Room and the pure domain helpers; nothing here calls
 * or feeds the AI, and insights are template sentences, not generated text.
 */
class TodayViewModel(
    private val assessReadiness: AssessReadinessUseCase,
    private val rhrDataSource: RhrDataSource,
    private val historyRepository: HistoryRepository,
    private val routineRepository: RoutineRepository,
    private val profileRepository: ProfileRepository,
    private val measurementRepository: MeasurementRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val workoutRepository: WorkoutRepository,
    private val resolveUnfinished: ResolveUnfinishedWorkoutUseCase,
    private val saveUnfinished: SaveUnfinishedWorkoutUseCase,
    /** Null = no check-in chips (older call sites and tests). */
    private val checkInStore: CheckInStore? = null,
    /** Only used to see whether today's row already exists (the chips then lock). */
    private val readinessRepository: ReadinessRepository? = null,
    /** "Not now" snoozes of the plateau note; the stalled insight respects them. */
    private val plateauSnoozeStore: com.autofit.domain.workout.PlateauSnoozeStore = com.autofit.domain.workout.NoPlateauSnoozeStore,
    /** Only used to know whether the user is in simplified mode (Show RIR off). Null = advanced switch off. */
    private val settingsRepository: com.autofit.domain.settings.SettingsRepository? = null
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()
    private val _state = MutableStateFlow(TodayUiState())
    val state: StateFlow<TodayUiState> = _state.asStateFlow()

    private var upNextDay: RoutineDay? = null
    private var upNextRoutineId: Long? = null

    /** Same rule as LocalSimplifiedMode (NEW / SOME, "Show RIR (advanced)" off), kept here for the deload insight. */
    @Volatile private var simplified = false

    init {
        viewModelScope.launch {
            combine(
                profileRepository.observeProfile(),
                settingsRepository?.observe() ?: kotlinx.coroutines.flow.flowOf(null)
            ) { profile, s ->
                profile != null && com.autofit.domain.model.isSimplifiedMode(profile.experienceLevel, s?.showRirAdvanced ?: false)
            }.collect { value ->
                simplified = value
                _state.update { old -> old.copy(insights = insightsFor(old.assessment)) }
            }
        }
        viewModelScope.launch {
            combine(
                historyRepository.observeCompletedWorkouts(),
                routineRepository.observeActiveRoutine(),
                profileRepository.observeProfile(),
                measurementRepository.observe(MeasurementType.WEIGHT),
                measurementRepository.observeLatestAll()
            ) { workouts, savedRoutine, profile, weights, latest ->
                build(workouts, savedRoutine, profile, weights, latest)
            }.collect { computed ->
                // Keep the async parts (assessment, HC status, one-shots) that the flows do not own.
                _state.update { old ->
                    computed.copy(
                        assessment = old.assessment,
                        canEditCheckIn = old.canEditCheckIn,
                        healthConnect = old.healthConnect,
                        startPayload = old.startPayload,
                        errorMessage = old.errorMessage,
                        unfinished = old.unfinished,
                        insights = insightsFor(old.assessment)
                    )
                }
            }
        }
        refresh()
    }

    /** Re-assesses readiness (free; saves nothing) and re-reads Health Connect status. */
    fun refresh() {
        viewModelScope.launch {
            val availability = rhrDataSource.getAvailability()
            val assessment = assessReadiness()
            val unfinished = resolveUnfinished()
            // Fail closed: if the row lookup throws, treat today as finished so the chips hide.
            val finishedToday = try {
                readinessRepository?.getAssessmentForDate(LocalDate.now(zone)) != null
            } catch (e: Exception) {
                true
            }
            val canEdit = canEditCheckInToday(checkInStore != null, assessment.isDemo, finishedToday)
            _state.update { old ->
                old.copy(
                    canEditCheckIn = canEdit,
                    unfinished = unfinished,
                    assessment = assessment,
                    healthConnect = availability,
                    insights = insightsFor(assessment)
                )
            }
        }
    }

    /** Chip tap on the readiness card: store today's answer, then re-assess so the card updates at once. */
    fun onCheckIn(answer: CheckIn) {
        val store = checkInStore ?: return
        val current = _state.value
        if (!current.canEditCheckIn) return
        if (current.assessment?.checkIn == answer) return // no un-answer, no repeat write
        store.set(LocalDate.now(zone), answer)
        refresh()
    }

    /** Everything buildInsights needs except today's assessment (which arrives separately). */
    private class InsightBase(
        val weekCount: Int,
        val goal: Int,
        val improver: com.autofit.domain.dashboard.Improver?,
        val streakWeeks: Int,
        val daysSinceLastWorkout: Int?,
        val stalled: com.autofit.domain.dashboard.StalledExercise?
    )

    private var insightBase: InsightBase? = null

    /** Deload due = saved Red session + today's Red (the assessment already combines them). */
    private fun insightsFor(assessment: Assessment?): List<Insight> {
        val b = insightBase ?: return emptyList()
        return buildInsights(
            // A beginner hold is not a deload (the weights are held), so no "next session is a deload" note.
            deloadDue = assessment?.isDeload == true && !(simplified && assessment.redFromSelfReportOnly),
            weekCount = b.weekCount,
            goalPerWeek = b.goal,
            improver = b.improver,
            streakWeeks = b.streakWeeks,
            daysSinceLastWorkout = b.daysSinceLastWorkout,
            stalled = b.stalled
        )
    }

    private suspend fun build(
        workouts: List<com.autofit.domain.history.CompletedWorkout>,
        savedRoutine: SavedRoutine?,
        profile: UserProfile?,
        weights: List<Measurement>,
        latest: Map<MeasurementType, Measurement>
    ): TodayUiState {
        val now = Instant.now()
        val today = LocalDate.now(zone)
        val goal = profile?.daysPerWeek ?: 3
        // Same date source as the History calendar (start of the workout), so circles and calendar agree.
        val dates = workouts.map { it.startedAt.atZone(zone).toLocalDate() }

        // "Up next" follows the ACTIVE routine only, and only that routine's own workouts (quick workouts and other
        // routines with a same-named day never count).
        val next = nextRoutineDay(
            savedRoutine?.routine?.days.orEmpty(),
            savedRoutine?.let { lastCompletedDayName(workouts, it.id) }
        )
        upNextDay = next
        upNextRoutineId = savedRoutine?.id
        val week = weekProgress(dates, today, goal)
        val streak = goalStreakWeeks(dates, today, goal)
        val prs = detectPersonalRecords(workouts.sortedBy { it.finishedAt })
        val daysSince = dates.maxOrNull()?.let { ChronoUnit.DAYS.between(it, today).toInt() }
        val snoozes = workouts.flatMap { w -> w.exercises.map { it.exerciseId } }.distinct()
            .mapNotNull { id -> plateauSnoozeStore.snoozedOn(id)?.let { id to it } }.toMap()
        insightBase = InsightBase(week.count, goal, bestImprover(workouts, now), streak, daysSince, stalledExercise(workouts, now, today, snoozes))

        return TodayUiState(
            isLoading = false,
            missingAge = profile != null && profile.age == null,
            missingActivity = profile != null && profile.dailyActivity == null,
            today = today,
            hasRoutine = savedRoutine != null && savedRoutine.routine.days.isNotEmpty(),
            upNext = next?.let {
                UpNext(it, summarizeExercises(it.exercises.map { e -> e.exerciseName }), it.exercises.size, it.exercises.filterNot { e -> e.isCardio }.sumOf { e -> e.sets })
            },
            week = week,
            cardioDoneMin = cardioMinutesThisWeek(workouts, today, zone),
            cardioPlannedMin = plannedWeeklyCardioMinutes(savedRoutine?.routine),
            streakWeeks = streak,
            weeklyBars = workoutsPerWeek(dates, today, AutoFitConstants.DASHBOARD_WEEKS),
            goalPerWeek = goal,
            weight = measurementTrend(weights, now),
            latestBodyFat = latest[MeasurementType.BODY_FAT]?.value,
            latestWaist = latest[MeasurementType.WAIST]?.value,
            recentPrs = recentPersonalBests(workouts, prs, now),
            nowMillis = now.toEpochMilli()
        )
    }

    /** Same start path as the Routine preview sheet: resolve the day's exercises, then navigate. */
    fun startWorkout() {
        val day = upNextDay ?: return
        viewModelScope.launch {
            val planned = resolvePlannedExercises(day, masterExerciseRepository)
            if (planned == null) {
                _state.update { it.copy(errorMessage = "Some exercises in this routine couldn't be resolved. Try regenerating it.") }
            } else {
                _state.update { it.copy(startPayload = StartPayload(upNextRoutineId, day.dayName, planned), errorMessage = null) }
            }
        }
    }

    /** Rebuilds the interrupted workout (its routine day if it still exists, else just what was logged). */
    fun resumeWorkout() {
        val workout = (_state.value.unfinished as? UnfinishedStatus.Recent)?.workout ?: return
        viewModelScope.launch {
            val planned = resumePlannedExercises(workout, routineRepository, masterExerciseRepository)
            _state.update {
                it.copy(startPayload = StartPayload(workout.routineId, workout.dayName, planned, resumeWorkoutId = workout.id))
            }
        }
    }

    fun discardUnfinished() {
        val workout = unfinishedWorkout() ?: return
        viewModelScope.launch {
            workoutRepository.discardWorkout(workout.id) // sets cascade
            refresh()
        }
    }

    /** Old unfinished workout -> counts as a finished session (completed at its last set, readiness row saved). */
    fun saveUnfinishedWorkout() {
        val workout = (_state.value.unfinished as? UnfinishedStatus.Stale)?.workout ?: return
        viewModelScope.launch {
            saveUnfinished(workout)
            refresh()
        }
    }

    private fun unfinishedWorkout(): UnfinishedWorkout? = when (val u = _state.value.unfinished) {
        is UnfinishedStatus.Recent -> u.workout
        is UnfinishedStatus.Stale -> u.workout
        UnfinishedStatus.None -> null
    }

    fun onStartHandled() {
        _state.update { it.copy(startPayload = null) }
    }

    /** Answers the one-time card: fills ONLY what is still missing, never overwrites an existing answer. */
    fun saveMissingProfile(age: Int?, activity: DailyActivity?) {
        viewModelScope.launch {
            val profile = profileRepository.observeProfile().first() ?: return@launch
            profileRepository.saveProfile(
                profile.copy(age = profile.age ?: age, dailyActivity = profile.dailyActivity ?: activity)
            )
        }
    }

    fun logMeasurement(type: MeasurementType, value: Double) {
        viewModelScope.launch { measurementRepository.add(type, value, Instant.now()) }
    }

    class Factory(
        private val assessReadiness: AssessReadinessUseCase,
        private val rhrDataSource: RhrDataSource,
        private val historyRepository: HistoryRepository,
        private val routineRepository: RoutineRepository,
        private val profileRepository: ProfileRepository,
        private val measurementRepository: MeasurementRepository,
        private val masterExerciseRepository: MasterExerciseRepository,
        private val workoutRepository: WorkoutRepository,
        private val resolveUnfinished: ResolveUnfinishedWorkoutUseCase,
        private val saveUnfinished: SaveUnfinishedWorkoutUseCase,
        private val checkInStore: CheckInStore? = null,
        private val readinessRepository: ReadinessRepository? = null,
        private val plateauSnoozeStore: com.autofit.domain.workout.PlateauSnoozeStore = com.autofit.domain.workout.NoPlateauSnoozeStore,
        private val settingsRepository: com.autofit.domain.settings.SettingsRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = TodayViewModel(
            assessReadiness, rhrDataSource, historyRepository, routineRepository,
            profileRepository, measurementRepository, masterExerciseRepository,
            workoutRepository, resolveUnfinished, saveUnfinished, checkInStore, readinessRepository, plateauSnoozeStore,
            settingsRepository
        ) as T
    }
}
