package com.autofit.testing

import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.UserProfile
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import com.autofit.domain.settings.AppSettings
import com.autofit.domain.settings.SettingsRepository
import com.autofit.domain.settings.ThemeChoice
import com.autofit.domain.swap.SwapAiService
import com.autofit.domain.swap.SwapCacheRepository
import com.autofit.domain.swap.SwapChoice
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.RestSnapshot
import com.autofit.domain.workout.RestTimerHolder
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.workout.RestAlert
import com.autofit.presentation.workout.rest.RestNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.LocalDate

/** Runs viewModelScope on a test dispatcher (eager, with controllable virtual time for `delay`). */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

class FakeRhr(var snapshot: RhrReadinessSnapshot = RhrReadinessSnapshot(null, emptyList())) : RhrDataSource {
    var snapshotReads = 0
    override suspend fun getAvailability() = HealthConnectAvailability.Available
    override suspend fun hasRequiredPermissions() = true
    override suspend fun getRhrSnapshot(): RhrReadinessSnapshot {
        snapshotReads++
        return snapshot
    }
}

class FakeReadiness(var streak: Int = 0) : ReadinessRepository {
    var saves = 0
    val savedDates = mutableListOf<LocalDate>()
    override suspend fun saveReadinessAssessment(date: LocalDate, input: ReadinessInput, assessment: ReadinessAssessment): DailyReadinessRecord {
        saves++
        savedDates += date
        return DailyReadinessRecord(date, assessment, streak)
    }
    /** Set to simulate "today's workout is finished" (a saved row exists for the day). */
    var rowToday: DailyReadinessRecord? = null
    override suspend fun getAssessmentForDate(date: LocalDate): DailyReadinessRecord? = rowToday
    override suspend fun getLatestAssessment(): DailyReadinessRecord? = null
    override suspend fun getConsecutiveRedFlagsStreak(): Int = streak
    var history: List<DailyReadinessRecord> = emptyList()
    var lastHistoryLimit = -1
    override fun observeRecentHistory(limit: Int): Flow<List<DailyReadinessRecord>> {
        lastHistoryLimit = limit
        return flowOf(history)
    }
}

/** In-memory WorkoutRepository that records what the ViewModels write. */
class FakeWorkoutRepo : WorkoutRepository {
    var nextWorkoutId = 1L
    var unfinished: UnfinishedWorkout? = null
    var logged: MutableList<LoggedSetRecord> = mutableListOf()
    val logSetCalls = mutableListOf<LoggedSetRecord>()
    val unlogCalls = mutableListOf<Triple<Long, Long, Int>>()
    val completed = mutableListOf<Long>()
    val completedBetween = mutableListOf<Triple<Long, Long, Long>>()
    val discarded = mutableListOf<Long>()
    var performanceLogs: MutableMap<Long, PerformanceLog> = mutableMapOf()
    var previousSets: MutableMap<Long, List<PreviousSet>> = mutableMapOf()
    var lastSession: WorkoutSessionSummary? = null
    var sessionSummaries: MutableMap<Long, WorkoutSessionSummary> = mutableMapOf()
    var startedWorkouts = 0

    override suspend fun startWorkout(routineDayName: String, routineId: Long?): Long {
        startedWorkouts++
        return nextWorkoutId
    }
    override suspend fun getUnfinishedWorkout() = unfinished
    override suspend fun getLoggedSets(workoutId: Long) = logged.toList()
    override suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long) { completed += workoutId }
    override suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long) {
        completedBetween += Triple(workoutId, startedAtMillis, completedAtMillis)
    }
    override suspend fun completeWorkout(workoutId: Long) { completed += workoutId }
    override suspend fun logSet(workoutId: Long, exerciseId: Long, setNumber: Int, weightKg: Float, reps: Int, rirAchieved: Float?, targetRir: Float, rirSource: com.autofit.domain.model.RirSource?, prescribedWeightKg: Float?, prescribedReps: Int?) {
        logSetCalls += LoggedSetRecord(exerciseId, setNumber, weightKg, reps, rirAchieved, targetRir, 0L, rirSource = rirSource, prescribedWeightKg = prescribedWeightKg, prescribedReps = prescribedReps)
    }

    /** Edit workout: every Save the ViewModel made (workoutId, exercises, times). */
    val replaceCalls = mutableListOf<Triple<Long, List<com.autofit.domain.workout.EditedExercise>, com.autofit.domain.workout.WorkoutTimes?>>()
    override suspend fun replaceWorkout(workoutId: Long, exercises: List<com.autofit.domain.workout.EditedExercise>, times: com.autofit.domain.workout.WorkoutTimes?) {
        replaceCalls += Triple(workoutId, exercises, times)
    }

    /** "Previous" for edit mode: the session BEFORE the edited workout, per exercise (empty when not set). */
    var previousBefore: MutableMap<Long, List<PreviousSet>> = mutableMapOf()
    val previousBeforeCalls = mutableListOf<Triple<Long, Long, Long>>()
    override suspend fun getPreviousSessionSetsBefore(exerciseId: Long, excludeWorkoutId: Long, beforeMillis: Long): List<PreviousSet> {
        previousBeforeCalls += Triple(exerciseId, excludeWorkoutId, beforeMillis)
        return previousBefore[exerciseId].orEmpty()
    }

    /** Every effort tap the ViewModel wrote (workoutId, exerciseId, tap); null = cleared. */
    val effortCalls = mutableListOf<Triple<Long, Long, com.autofit.domain.model.EffortTap?>>()
    override suspend fun setExerciseEffort(workoutId: Long, exerciseId: Long, tap: com.autofit.domain.model.EffortTap?) {
        effortCalls += Triple(workoutId, exerciseId, tap)
    }
    val cardioCalls = mutableListOf<Triple<Long, Long, com.autofit.domain.model.CardioResult>>()
    var lastCardio: MutableMap<Long, com.autofit.domain.model.CardioResult> = mutableMapOf()
    override suspend fun logCardio(workoutId: Long, exerciseId: Long, result: com.autofit.domain.model.CardioResult) {
        cardioCalls += Triple(workoutId, exerciseId, result)
    }
    override suspend fun getLastCardioResult(exerciseId: Long) = lastCardio[exerciseId]
    override suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int) { unlogCalls += Triple(workoutId, exerciseId, setNumber) }
    override suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long) = previousSets[exerciseId].orEmpty()
    /** post-deload: the session the prescription works from; absent = the previous session (no deload skipped). */
    val referenceSets: MutableMap<Long, List<PreviousSet>> = mutableMapOf()
    override suspend fun getReferenceSessionSets(exerciseId: Long, excludeWorkoutId: Long) =
        referenceSets[exerciseId] ?: previousSets[exerciseId].orEmpty()
    /** When the previous session of an exercise finished (epoch millis); absent = none (long-break rule off). */
    val previousCompletedAt = mutableMapOf<Long, Long>()
    override suspend fun getPreviousSessionCompletedAt(exerciseId: Long, excludeWorkoutId: Long): Long? = previousCompletedAt[exerciseId]
    override suspend fun buildPerformanceLogForExercise(exerciseId: Long, exerciseName: String, targetRir: Float, experienceLevel: ExperienceLevel) =
        performanceLogs[exerciseId]
    var recentReads = 0
    override suspend fun getRecentCompletedWorkouts(limit: Int): List<CompletedWorkoutSummary> { recentReads++; return emptyList() }
    override suspend fun getCompletedSessionsSince(sinceMillis: Long): List<com.autofit.domain.model.HistorySession> = emptyList()
    override suspend fun getWorkoutSessionSummary(workoutId: Long) = sessionSummaries[workoutId]
    override suspend fun getLastCompletedSessionSummary() = lastSession
    override fun observeLastDoneByDay(): Flow<Map<String, Long>> = flowOf(emptyMap())
    override suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int) = Unit
    val removedExercises = mutableListOf<Pair<Long, Long>>()
    override suspend fun removeExerciseFromWorkout(workoutId: Long, exerciseId: Long) { removedExercises += workoutId to exerciseId }
    override suspend fun discardWorkout(workoutId: Long) { discarded += workoutId }
}

class FakeLibrary(initial: List<MasterExercise> = emptyList()) : MasterExerciseRepository {
    private val flow = MutableStateFlow(initial)
    var all: List<MasterExercise>
        get() = flow.value
        set(value) { flow.value = value }
    var loggedSets: Map<Long, Int> = emptyMap()
    val inserted = mutableListOf<MasterExercise>()
    val deleted = mutableListOf<Long>()
    override suspend fun getAll() = all
    override suspend fun getById(id: Long) = all.firstOrNull { it.id == id }
    override suspend fun existsByName(name: String) = all.any { it.name.equals(name, true) }
    override suspend fun findByName(name: String) = all.firstOrNull { it.name.equals(name, true) }
    override suspend fun getByMuscleGroup(muscleGroup: String) = all.filter { it.primaryMuscleGroup == muscleGroup }
    override fun observeAll(): Flow<List<MasterExercise>> = flow
    override suspend fun insertCustom(exercise: MasterExercise): Long {
        val id = (all.maxOfOrNull { it.id } ?: 0) + 1
        all = all + exercise.copy(id = id)
        inserted += exercise
        return id
    }
    override suspend fun updateCustom(id: Long, muscleGroup: String, equipmentType: String, required: Set<Equipment>, isCompound: Boolean) = Unit
    override suspend fun deleteCustom(id: Long) { deleted += id; all = all.filterNot { it.id == id } }
    override suspend fun countLoggedSets(exerciseId: Long) = loggedSets[exerciseId] ?: 0
    override suspend fun countLoggedWorkouts(exerciseId: Long) = if ((loggedSets[exerciseId] ?: 0) > 0) 1 else 0
}

class FakeProfile(profile: UserProfile? = null) : ProfileRepository {
    private val state = MutableStateFlow(profile)
    override fun observeProfile(): Flow<UserProfile?> = state
    override suspend fun saveProfile(profile: UserProfile) { state.value = profile }
}

class FakeRoutines : RoutineRepository {
    val saved = MutableStateFlow<List<SavedRoutine>>(emptyList())
    override fun observeRoutines(): Flow<List<SavedRoutine>> = saved
    override fun observeActiveRoutine(): Flow<SavedRoutine?> = flowOf(null)
    override suspend fun getRoutine(id: Long) = saved.value.firstOrNull { it.id == id }
    override suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource): Long = 1L
    override suspend fun update(id: Long, routine: GeneratedRoutine) = Unit
    override suspend fun setActive(id: Long) = Unit
    override suspend fun rename(id: Long, name: String) = Unit
    override suspend fun delete(id: Long) = Unit
    override fun observeFolders(): Flow<List<com.autofit.domain.routine.RoutineFolder>> = flowOf(emptyList())
    override suspend fun createFolder(name: String): Long = 1L
    override suspend fun renameFolder(id: Long, name: String) = Unit
    override suspend fun deleteFolder(id: Long) = Unit
    override suspend fun setFolderCollapsed(id: Long, collapsed: Boolean) = Unit
    override suspend fun moveRoutine(routineId: Long, folderId: Long?) = Unit
}

class FakeSettings(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override fun observe(): Flow<AppSettings> = state.asStateFlow()
    override suspend fun current() = state.value
    override suspend fun setAutoWarmups(enabled: Boolean) { state.value = state.value.copy(autoWarmups = enabled) }
    override suspend fun setBarWeightKg(kg: Double) { state.value = state.value.copy(barWeightKg = kg) }
    override suspend fun setAvailablePlatesKg(plates: List<Double>) { if (plates.isNotEmpty()) state.value = state.value.copy(availablePlatesKg = plates) }
    override suspend fun setDumbbellStepKg(kg: Float) { state.value = state.value.copy(dumbbellStepKg = kg) }
    override suspend fun setMachineStepKg(kg: Float) { state.value = state.value.copy(machineStepKg = kg) }
    override suspend fun setDefaultRestCompoundSec(seconds: Int) { state.value = state.value.copy(defaultRestCompoundSec = seconds) }
    override suspend fun setDefaultRestIsolationSec(seconds: Int) { state.value = state.value.copy(defaultRestIsolationSec = seconds) }
    override suspend fun setRestNotifications(enabled: Boolean) { state.value = state.value.copy(restNotifications = enabled) }
    override suspend fun markNotificationPermissionAsked() { state.value = state.value.copy(notificationPermissionAsked = true) }
    override suspend fun setTheme(choice: ThemeChoice) { state.value = state.value.copy(theme = choice) }
    override suspend fun setShowRirAdvanced(enabled: Boolean) { state.value = state.value.copy(showRirAdvanced = enabled) }
    override suspend fun setMyRoutinesCollapsed(collapsed: Boolean) { state.value = state.value.copy(myRoutinesCollapsed = collapsed) }
    override suspend fun setAskCheckIn(enabled: Boolean) { state.value = state.value.copy(askCheckIn = enabled) }
}

class FakeSwapCache : SwapCacheRepository {
    var cached: Map<Long, List<MasterExercise>> = emptyMap()
    val saved = mutableListOf<Pair<Long, Long>>()
    override suspend fun getCachedSubstitutes(originalExerciseId: Long) = cached[originalExerciseId].orEmpty()
    override suspend fun recordCacheHit(originalExerciseId: Long, substituteExerciseId: Long) = Unit
    override suspend fun saveSuggestion(originalExerciseId: Long, substituteExerciseId: Long) { saved += originalExerciseId to substituteExerciseId }
}

class FakeSwapAi(var outcome: AiOutcome<SwapChoice> = AiOutcome.Failure(com.autofit.domain.model.AiFailureReason.NETWORK, "offline")) : SwapAiService {
    var calls = 0
    override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> {
        calls++
        return outcome
    }
}

class FakeRestAlert : RestAlert {
    var finished = 0
    override fun onRestFinished() { finished++ }
}

/** A notifier over the REAL shared holder, so +15s / Skip are applied exactly as the service applies them. */
class FakeNotifier(val holder: RestTimerHolder = RestTimerHolder(), var allowed: Boolean = true, var background: Boolean = false) : RestNotifier {
    val published = mutableListOf<RestSnapshot>()
    var cleared = 0
    var alertsDismissed = 0
    override fun canNotify() = allowed
    override fun needsPermissionRequest() = false
    override fun publish(snapshot: RestSnapshot) { published += snapshot; holder.set(snapshot) }
    override fun clear() { cleared++; holder.clear() }
    override fun dismissAlert() { alertsDismissed++ }
    override fun isActive() = holder.snapshot.value != null
    override fun willAlertInBackground() = isActive() && background && allowed
    override val snapshots: Flow<RestSnapshot?> = holder.snapshot
}

class FakeHistory(var workouts: List<CompletedWorkout> = emptyList()) : HistoryRepository {
    override fun observeCompletedWorkouts(): Flow<List<CompletedWorkout>> = flowOf(workouts)
    override fun observeCompletedWorkout(id: Long): Flow<CompletedWorkout?> = flowOf(workouts.firstOrNull { it.id == id })
    override fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSession>> = flowOf(emptyList())
    override suspend fun deleteWorkout(id: Long) = Unit
    override suspend fun updateWorkoutTimes(id: Long, startedAtMillis: Long, completedAtMillis: Long) = Unit
}

/** Stateful in-memory routines: real active/inactive bookkeeping, so "kept" and "activated" can be asserted. */
class StatefulRoutines : RoutineRepository {
    private val list = MutableStateFlow<List<SavedRoutine>>(emptyList())
    private var nextId = 1L
    val saveNewCalls get() = nextId - 1

    override fun observeRoutines(): Flow<List<SavedRoutine>> = list
    override fun observeActiveRoutine(): Flow<SavedRoutine?> = list.map { l -> l.firstOrNull { it.isActive } }
    override suspend fun getRoutine(id: Long) = list.value.firstOrNull { it.id == id }
    override suspend fun saveNew(routine: GeneratedRoutine, source: RoutineSource): Long {
        val id = nextId++
        list.value = list.value + SavedRoutine(id, routine, source, createdAtMillis = id, isActive = false)
        return id
    }
    val updateCalls = mutableListOf<Pair<Long, GeneratedRoutine>>()
    override suspend fun update(id: Long, routine: GeneratedRoutine) {
        updateCalls += id to routine
        list.value = list.value.map { if (it.id == id) it.copy(routine = routine) else it }
    }
    override suspend fun setActive(id: Long) {
        list.value = list.value.map { it.copy(isActive = it.id == id) }
    }
    override suspend fun rename(id: Long, name: String) = Unit
    override suspend fun delete(id: Long) { list.value = list.value.filterNot { it.id == id } }

    // Folders: real bookkeeping (a move changes folderId, deleting a folder unfiles and never deletes a routine).
    private val folders = MutableStateFlow<List<com.autofit.domain.routine.RoutineFolder>>(emptyList())
    private var nextFolderId = 1L
    override fun observeFolders(): Flow<List<com.autofit.domain.routine.RoutineFolder>> = folders
    override suspend fun createFolder(name: String): Long {
        val id = nextFolderId++
        folders.value = folders.value + com.autofit.domain.routine.RoutineFolder(id, name, position = folders.value.size, collapsed = false)
        return id
    }
    override suspend fun renameFolder(id: Long, name: String) {
        folders.value = folders.value.map { if (it.id == id) it.copy(name = name) else it }
    }
    override suspend fun deleteFolder(id: Long) {
        list.value = list.value.map { if (it.folderId == id) it.copy(folderId = null) else it }
        folders.value = folders.value.filterNot { it.id == id }
    }
    override suspend fun setFolderCollapsed(id: Long, collapsed: Boolean) {
        folders.value = folders.value.map { if (it.id == id) it.copy(collapsed = collapsed) else it }
    }
    override suspend fun moveRoutine(routineId: Long, folderId: Long?) {
        list.value = list.value.map { if (it.id == routineId) it.copy(folderId = folderId) else it }
    }

    /** Test setup helper: add a routine directly. */
    fun seed(routine: GeneratedRoutine, active: Boolean): Long {
        val id = nextId++
        list.value = list.value + SavedRoutine(id, routine, RoutineSource.AI, createdAtMillis = id, isActive = active)
        return id
    }
}

class FakeMeasurements : com.autofit.domain.measurements.MeasurementRepository {
    override fun observe(type: com.autofit.domain.measurements.MeasurementType) = flowOf(emptyList<com.autofit.domain.measurements.Measurement>())
    override fun observeLatestAll() = flowOf(emptyMap<com.autofit.domain.measurements.MeasurementType, com.autofit.domain.measurements.Measurement>())
    override suspend fun add(type: com.autofit.domain.measurements.MeasurementType, value: Double, at: java.time.Instant) = Unit
    override suspend fun delete(id: Long) = Unit
}

class FakeCloudAi(var outcome: AiOutcome<GeneratedRoutine>) : com.autofit.domain.repository.CloudAiRepository {
    var calls = 0
    override suspend fun generateRoutine(profile: UserProfile): AiOutcome<GeneratedRoutine> {
        calls++
        return outcome
    }
}

/** Minimal in-memory SharedPreferences, so the real settings repository (and its clamping) runs on the plain JVM. */
class InMemoryPrefs : android.content.SharedPreferences {
    val map = mutableMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = map
    override fun getString(key: String, defValue: String?) = map[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String, defValue: Int) = map[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = map[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = map[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = map[key] as? Boolean ?: defValue
    override fun contains(key: String) = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { pending[key] = values }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { pending[key] = null }
        override fun clear() = apply { map.clear() }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { map.putAll(pending) }
    }
}

/** In-memory [com.autofit.domain.workout.SessionFlexStore]: single slot like the real one. */
class FakeSessionStore : com.autofit.domain.workout.SessionFlexStore {
    var state: com.autofit.domain.workout.SessionFlexState? = null
    var saves = 0
    override suspend fun load(workoutId: Long) = state?.takeIf { it.workoutId == workoutId }
    override suspend fun save(state: com.autofit.domain.workout.SessionFlexState) { this.state = state; saves++ }
    override suspend fun clear(workoutId: Long) { if (state?.workoutId == workoutId) state = null }
}

/** In-memory [com.autofit.domain.importing.ImportRepository]: keeps what was inserted, per batch. */
class FakeImportRepository : com.autofit.domain.importing.ImportRepository {
    class Stored(val batchId: String, val workout: com.autofit.domain.importing.InsertWorkout)

    val stored = mutableListOf<Stored>()
    private val created = mutableMapOf<String, List<Long>>()
    var insertBatchCalls = 0

    /** Workouts that were NOT imported (recorded in AutoFit), by start second. */
    var existing: Set<Long> = emptySet()

    override suspend fun existingStartSeconds(): Set<Long> = existing + stored.map { it.workout.startMillis / 1000 }
    override suspend fun insertBatch(batchId: String, workouts: List<com.autofit.domain.importing.InsertWorkout>) {
        insertBatchCalls++
        stored += workouts.map { Stored(batchId, it) }
    }
    override suspend fun batches(): List<com.autofit.domain.importing.ImportBatchInfo> =
        stored.groupBy { it.batchId }.map { (id, list) ->
            com.autofit.domain.importing.ImportBatchInfo(id, list.size, list.minOf { it.workout.startMillis }, list.maxOf { it.workout.startMillis })
        }
    override suspend fun removeBatch(batchId: String): Int {
        val n = stored.count { it.batchId == batchId }
        stored.removeAll { it.batchId == batchId }
        return n
    }
    override suspend fun recordCreatedExercises(batchId: String, exerciseIds: List<Long>) { if (exerciseIds.isNotEmpty()) created[batchId] = exerciseIds }
    override suspend fun createdExercises(batchId: String): List<Long> = created[batchId].orEmpty()
    override suspend fun forgetCreatedExercises(batchId: String) { created.remove(batchId) }
}

/** In-memory check-in store. [asked] = answered or skipped today. */
class FakeCheckInStore(var answer: com.autofit.domain.model.CheckIn? = null, var asked: Boolean = false) : com.autofit.domain.readiness.CheckInStore {
    var sets = 0
    override fun today(date: LocalDate): com.autofit.domain.model.CheckIn? = if (asked) answer else null
    override fun isAsked(date: LocalDate): Boolean = asked
    override fun set(date: LocalDate, answer: com.autofit.domain.model.CheckIn?) { sets++; this.answer = answer; asked = true }
}

/** History whose per-exercise sessions are given directly (plateau tests). Everything else is empty. */
class FakePlateauHistory(var sessions: List<ExerciseSession> = emptyList()) : HistoryRepository {
    override fun observeCompletedWorkouts(): Flow<List<CompletedWorkout>> = flowOf(emptyList())
    override fun observeCompletedWorkout(id: Long): Flow<CompletedWorkout?> = flowOf(null)
    override fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSession>> =
        flowOf(sessions.filter { it.exercise.exerciseId == exerciseId }.sortedByDescending { it.finishedAt })
    override suspend fun deleteWorkout(id: Long) = Unit
    override suspend fun updateWorkoutTimes(id: Long, startedAtMillis: Long, completedAtMillis: Long) = Unit
}

class FakePlateauSnoozeStore : com.autofit.domain.workout.PlateauSnoozeStore {
    val days = mutableMapOf<Long, LocalDate>()
    override suspend fun snoozedOn(exerciseId: Long): LocalDate? = days[exerciseId]
    override suspend fun snooze(exerciseId: Long, date: LocalDate) { days[exerciseId] = date }
}
