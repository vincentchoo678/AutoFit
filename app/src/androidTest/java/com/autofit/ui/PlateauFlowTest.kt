package com.autofit.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.autofit.data.local.AppDatabase
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.mapper.toDbString
import com.autofit.data.repository.HistoryRepositoryImpl
import com.autofit.data.repository.MasterExerciseRepositoryImpl
import com.autofit.data.repository.ProfileRepositoryImpl
import com.autofit.data.repository.ReadinessRepositoryImpl
import com.autofit.data.repository.RoutineRepositoryImpl
import com.autofit.data.repository.SwapCacheRepositoryImpl
import com.autofit.data.repository.WorkoutRepositoryImpl
import com.autofit.data.settings.SharedPreferencesPlateauSnoozeStore
import com.autofit.data.settings.SharedPreferencesSettingsRepository
import com.autofit.domain.dashboard.stalledExercise
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.swap.SwapAiService
import com.autofit.domain.swap.SwapChoice
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.presentation.workout.RestAlert
import com.autofit.presentation.workout.WorkoutScreen
import com.autofit.presentation.workout.WorkoutViewModel
import com.autofit.presentation.workout.rest.NoRestNotifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Plateau note, end to end: in-memory Room, the real repositories and the real WorkoutScreen. Only the AI (a counting
 * fake: no network), Health Connect (empty) and the vibrator are faked. The snooze and settings use TEST-ONLY
 * SharedPreferences files, never the app's own, so a run cannot touch the owner's data.
 *
 * Seeds six completed Barbell Bench Press sessions (12, 10, 8, 6, 4, 2 days ago). Scores are the e1RM of one rep, i.e.
 * the weight: 80, 85, 85, 85, 85, 85. The earlier best (first two sessions) is 85 and the best of the last four is 85: a 0 %
 * gain, below the 1 % rule, so it is a plateau. The control case is the same seed with the 6th session at 87.5: +2.9 % over
 * the earlier best of 85, so no note.
 */
class PlateauFlowTest {

    @get:Rule val compose = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: AppDatabase
    private lateinit var workouts: WorkoutRepositoryImpl
    private lateinit var master: MasterExerciseRepositoryImpl
    private lateinit var history: HistoryRepositoryImpl
    private lateinit var routines: RoutineRepositoryImpl
    private lateinit var readiness: ReadinessRepositoryImpl
    private lateinit var snooze: SharedPreferencesPlateauSnoozeStore
    private lateinit var settings: SharedPreferencesSettingsRepository
    private lateinit var bench: MasterExercise
    private val fakeAi = CountingSwapAi()

    private val day = 86_400_000L
    private val hour = 3_600_000L
    private val note = "No progress on this exercise in 4 sessions"

    private class CountingSwapAi : SwapAiService {
        var calls = 0
        override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> {
            calls++
            return AiOutcome.Success(SwapChoice(candidates.first().name, "test answer"))
        }
    }

    private class NoRhr : RhrDataSource {
        override suspend fun getAvailability() = HealthConnectAvailability.Available
        override suspend fun hasRequiredPermissions() = true
        override suspend fun getRhrSnapshot() = RhrReadinessSnapshot(null, emptyList())
    }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        readiness = ReadinessRepositoryImpl(db.readinessHistoryDao())
        workouts = WorkoutRepositoryImpl(db.workoutLogDao(), db.exercisePerformanceDao(), db.masterExerciseDao(), readiness)
        master = MasterExerciseRepositoryImpl(db.masterExerciseDao(), db.exercisePerformanceDao())
        history = HistoryRepositoryImpl(db.workoutLogDao(), db.masterExerciseDao())
        routines = RoutineRepositoryImpl(db.savedRoutineDao(), db.routineFolderDao())
        context.deleteSharedPreferences(SNOOZE_PREFS)
        context.deleteSharedPreferences(SETTINGS_PREFS)
        snooze = SharedPreferencesPlateauSnoozeStore(context.getSharedPreferences(SNOOZE_PREFS, Context.MODE_PRIVATE))
        settings = SharedPreferencesSettingsRepository(context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE))
        runBlocking {
            insertExercise("Barbell Bench Press", "Barbell", setOf(Equipment.BARBELL, Equipment.BENCH))
            insertExercise("Dumbbell Bench Press", "Dumbbell", setOf(Equipment.DUMBBELLS, Equipment.BENCH))
            insertExercise("Incline Dumbbell Press", "Dumbbell", setOf(Equipment.DUMBBELLS, Equipment.BENCH))
            bench = master.getAll().first { it.name == "Barbell Bench Press" }
        }
    }

    @After fun tearDown() {
        db.close()
        context.deleteSharedPreferences(SNOOZE_PREFS)
        context.deleteSharedPreferences(SETTINGS_PREFS)
    }

    private suspend fun insertExercise(name: String, type: String, equipment: Set<Equipment>) {
        db.masterExerciseDao().insertOne(
            MasterExerciseEntity(
                name = name, primaryMuscleGroup = "Chest", equipmentType = type, isCompound = true,
                requiredEquipment = equipment.toDbString()
            )
        )
    }

    /** [weights] oldest to newest, dated 12, 10, 8, 6, 4, 2 days ago (all inside 120 days, the last under 14). */
    private fun seed(weights: List<Float>) = runBlocking {
        val now = System.currentTimeMillis()
        listOf(12L, 10L, 8L, 6L, 4L, 2L).zip(weights).forEach { (daysAgo, kg) ->
            val end = now - daysAgo * day
            val id = workouts.startWorkout("Push", null)
            workouts.logSet(
                workoutId = id, exerciseId = bench.id, setNumber = 1, weightKg = kg, reps = 1, rirAchieved = 2f,
                targetRir = 2f, rirSource = null, prescribedWeightKg = null, prescribedReps = null
            )
            workouts.completeWorkoutBetween(id, end - hour, end)
        }
    }

    private val flat = listOf(80f, 85f, 85f, 85f, 85f, 85f)

    private fun newViewModel(): WorkoutViewModel {
        var vm: WorkoutViewModel? = null
        // viewModelScope runs on the main dispatcher, so build it there.
        compose.runOnUiThread {
            vm = WorkoutViewModel(
                routineDayName = "Push",
                routineId = null,
                resumeWorkoutId = null,
                plannedExercises = listOf(PlannedExercise(bench, 3, 6, 10, 2f)),
                experienceLevel = ExperienceLevel.CONSISTENT,
                workoutRepository = workouts,
                assessReadiness = AssessReadinessUseCase(NoRhr(), workouts, readiness),
                finishWorkout = FinishWorkoutUseCase(workouts, readiness),
                suggestSwap = SuggestExerciseSwapUseCase(SwapCacheRepositoryImpl(db.exerciseSwapCacheDao(), master), fakeAi),
                masterExerciseRepository = master,
                profileRepository = ProfileRepositoryImpl(db.userProfileDao()),
                customExercises = CustomExerciseManager(master, routines),
                settingsRepository = settings,
                restAlert = RestAlert { },
                restNotifier = NoRestNotifier,
                historyRepository = history,
                plateauSnoozeStore = snooze
            )
        }
        return checkNotNull(vm)
    }

    /** One screen at a time; assigning a new ViewModel is the "relaunch" (setContent can only be called once per test). */
    private var current by mutableStateOf<WorkoutViewModel?>(null)

    private fun showScreen(vm: WorkoutViewModel) {
        val first = current == null
        current = vm
        if (first) {
            compose.setContent {
                AutoFitTheme {
                    current?.let { active -> key(active) { WorkoutScreen(active, onWorkoutComplete = {}, onLeave = {}) } }
                }
            }
        }
    }

    private fun waitForWorkoutToLoad() {
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Barbell Bench Press").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForNote() {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(note, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun stalledNow(snoozes: Map<Long, LocalDate>) = runBlocking {
        stalledExercise(history.observeCompletedWorkouts().first(), Instant.now(), LocalDate.now(), snoozes)
    }

    @Test fun note_showsForAFlatSixSessionHistory_andSwapOpensTheSwapSheet() {
        seed(flat)
        showScreen(newViewModel())
        waitForNote()

        compose.onNodeWithText("Swap exercise").performScrollTo().performClick()

        // The fake AI answers with a candidate: the sheet reaches its Suggestion state without any network call.
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Suggested by AI").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Keep original").assertExists()
        assertEquals(1, fakeAi.calls)
    }

    @Test fun notNow_hidesTheNote_surviveARelaunch_andTodayRespectsTheSnooze() {
        seed(flat)
        showScreen(newViewModel())
        waitForNote()
        // Before "Not now" the Today insight would name the exercise.
        assertNotNull(stalledNow(emptyMap()))

        compose.onNodeWithText("Not now").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText(note, substring = true).assertCountEquals(0)
        val snoozedOn = runBlocking { snooze.snoozedOn(bench.id) }
        assertNotNull("the snooze store marks bench", snoozedOn)

        // Relaunch: a fresh ViewModel and screen over the same stores.
        showScreen(newViewModel())
        waitForWorkoutToLoad()
        compose.waitForIdle()
        compose.onAllNodesWithText(note, substring = true).assertCountEquals(0)

        // Today: the same history, with the stored snooze, gives no stalled line; without it, there is one.
        assertNull(stalledNow(mapOf(bench.id to checkNotNull(snoozedOn))))
        assertNotNull(stalledNow(emptyMap()))
    }

    @Test fun control_aSixthSessionAt87_5_showsNoNote() {
        seed(flat.dropLast(1) + 87.5f) // same seed, 6th session 87.5: +2.9 % over the earlier best of 85
        showScreen(newViewModel())
        waitForWorkoutToLoad()
        compose.waitForIdle()
        compose.onAllNodesWithText(note, substring = true).assertCountEquals(0)
        assertNull(stalledNow(emptyMap()))
    }

    private companion object {
        const val SNOOZE_PREFS = "plateau_flow_test_snooze"
        const val SETTINGS_PREFS = "plateau_flow_test_settings"
    }
}
