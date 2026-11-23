package com.autofit.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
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
import com.autofit.data.settings.SharedPreferencesSettingsRepository
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.history.SetOutcome
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.CheckInStore
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.swap.SwapAiService
import com.autofit.domain.swap.SwapChoice
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.presentation.workout.RestAlert
import com.autofit.presentation.workout.WorkoutScreen
import com.autofit.presentation.workout.WorkoutViewModel
import com.autofit.presentation.workout.rest.NoRestNotifier
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/**
 * done-as-planned, end to end: CONSISTENT profile, a lift with history. Ticking set 1 without typing saves it as
 * RirSource.PLANNED and shows "as planned"; set 2 with an edited weight saves LOGGED and shows no label.
 * In-memory Room, real repositories, real WorkoutScreen, TEST-ONLY SharedPreferences. No AI, no Health Connect.
 */
class DoneAsPlannedFlowTest {

    @get:Rule val compose = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: AppDatabase
    private lateinit var workouts: WorkoutRepositoryImpl
    private lateinit var master: MasterExerciseRepositoryImpl
    private lateinit var history: HistoryRepositoryImpl
    private lateinit var routines: RoutineRepositoryImpl
    private lateinit var readiness: ReadinessRepositoryImpl
    private lateinit var settings: SharedPreferencesSettingsRepository
    private lateinit var press: MasterExercise

    private val day = 86_400_000L
    private val hour = 3_600_000L

    private class NoAi : SwapAiService {
        override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> =
            error("logging a set must never call the AI")
    }

    private class NoRhr : RhrDataSource {
        override suspend fun getAvailability() = HealthConnectAvailability.NotInstalled
        override suspend fun hasRequiredPermissions() = false
        override suspend fun getRhrSnapshot() = RhrReadinessSnapshot(null, emptyList())
    }

    private class AlreadyAsked : CheckInStore {
        override fun today(date: LocalDate): CheckIn? = null
        override fun isAsked(date: LocalDate) = true
        override fun set(date: LocalDate, answer: CheckIn?) {}
    }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        readiness = ReadinessRepositoryImpl(db.readinessHistoryDao())
        workouts = WorkoutRepositoryImpl(db.workoutLogDao(), db.exercisePerformanceDao(), db.masterExerciseDao(), readiness)
        master = MasterExerciseRepositoryImpl(db.masterExerciseDao(), db.exercisePerformanceDao())
        history = HistoryRepositoryImpl(db.workoutLogDao(), db.masterExerciseDao())
        routines = RoutineRepositoryImpl(db.savedRoutineDao(), db.routineFolderDao())
        context.deleteSharedPreferences(SETTINGS_PREFS)
        settings = SharedPreferencesSettingsRepository(context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE))
        runBlocking {
            db.masterExerciseDao().insertOne(
                MasterExerciseEntity(
                    name = "Chest Press Machine", primaryMuscleGroup = "Chest", equipmentType = "Machine", isCompound = true,
                    requiredEquipment = setOf(Equipment.MACHINES).toDbString()
                )
            )
            press = master.getAll().first { it.name == "Chest Press Machine" }
            // One finished session 3 days ago: 40 kg x 10 with a typed RIR of 2, so the rows carry a prescription.
            val end = System.currentTimeMillis() - 3 * day
            val id = workouts.startWorkout("Push", null)
            (1..3).forEach { n ->
                workouts.logSet(
                    workoutId = id, exerciseId = press.id, setNumber = n, weightKg = 40f, reps = 10, rirAchieved = 2f,
                    targetRir = 2f, rirSource = RirSource.LOGGED, prescribedWeightKg = null, prescribedReps = null
                )
            }
            workouts.completeWorkoutBetween(id, end - hour, end)
        }
    }

    @After fun tearDown() {
        db.close()
        context.deleteSharedPreferences(SETTINGS_PREFS)
    }

    private fun newViewModel(): WorkoutViewModel {
        var vm: WorkoutViewModel? = null
        compose.runOnUiThread {
            vm = WorkoutViewModel(
                routineDayName = "Push",
                routineId = null,
                resumeWorkoutId = null,
                plannedExercises = listOf(PlannedExercise(press, 3, 8, 12, 2f)),
                experienceLevel = ExperienceLevel.CONSISTENT,
                workoutRepository = workouts,
                assessReadiness = AssessReadinessUseCase(NoRhr(), workouts, readiness, checkInStore = AlreadyAsked()),
                finishWorkout = FinishWorkoutUseCase(workouts, readiness),
                suggestSwap = SuggestExerciseSwapUseCase(SwapCacheRepositoryImpl(db.exerciseSwapCacheDao(), master), NoAi()),
                masterExerciseRepository = master,
                profileRepository = ProfileRepositoryImpl(db.userProfileDao()),
                customExercises = CustomExerciseManager(master, routines),
                settingsRepository = settings,
                restAlert = RestAlert { },
                restNotifier = NoRestNotifier,
                historyRepository = history,
                checkInStore = AlreadyAsked()
            )
        }
        return checkNotNull(vm)
    }

    private fun savedSources(vm: WorkoutViewModel): Map<Int, RirSource?> = runBlocking {
        workouts.getLoggedSets(checkNotNull(vm.uiState.value.workoutId)).associate { it.setNumber to it.rirSource }
    }

    @Test fun untouchedTick_isAsPlanned_anEditedRowIsNot() {
        val vm = newViewModel()
        compose.setContent { AutoFitTheme { WorkoutScreen(vm, onWorkoutComplete = {}, onLeave = {}) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(TestTags.setDone(1, 1)).fetchSemanticsNodes().isNotEmpty() }

        // Set 1: tick without typing anything.
        compose.onNodeWithTag(TestTags.setDone(1, 1)).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag(TestTags.setPlanned(1, 1)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { savedSources(vm)[1] != null }
        assertEquals(RirSource.PLANNED, savedSources(vm)[1])

        // Set 2: change the weight, then tick (RIR stays prefilled): saved as typed, no label.
        compose.onNodeWithTag(TestTags.setWeight(1, 2)).performScrollTo().performTextReplacement("42.5")
        compose.onNodeWithTag(TestTags.setDone(1, 2)).performScrollTo().performClick()
        compose.waitUntil(5_000) { savedSources(vm)[2] != null }
        assertEquals(RirSource.LOGGED, savedSources(vm)[2])
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTag(TestTags.setPlanned(1, 2)).fetchSemanticsNodes().size)
    }

    /**
     * Prescription inputs read PLANNED rows exactly like typed ones (owner decision + calibration auto-decision): two finished
     * sessions of PLANNED sets still give calibration their outcomes and the overload maths their weight, reps and RIR.
     */
    @Test fun plannedSets_stillFeedCalibrationAndThePerformanceLog() = runBlocking {
        repeat(2) { k ->
            val end = System.currentTimeMillis() - (2 - k) * day
            val id = workouts.startWorkout("Push", null)
            (1..3).forEach { n ->
                workouts.logSet(
                    workoutId = id, exerciseId = press.id, setNumber = n, weightKg = 42.5f, reps = 10, rirAchieved = 2f,
                    targetRir = 2f, rirSource = RirSource.PLANNED, prescribedWeightKg = 42.5f, prescribedReps = 10
                )
            }
            workouts.completeWorkoutBetween(id, end - hour, end)
        }
        val outcomes = workouts.getRecentSessionOutcomes(press.id, -1L)
        assertEquals(listOf(List(3) { SetOutcome.HIT }, List(3) { SetOutcome.HIT }), outcomes)
        val log = checkNotNull(workouts.buildPerformanceLogForExercise(press.id, press.name, 2f, ExperienceLevel.CONSISTENT))
        assertEquals(42.5f, log.lastWeightKg)
        assertEquals(10, log.lastReps)
        assertEquals(2f, log.lastRirAchieved)
    }

    private companion object {
        const val SETTINGS_PREFS = "done_as_planned_flow_test_settings"
    }
}
