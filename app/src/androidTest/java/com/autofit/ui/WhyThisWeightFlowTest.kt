package com.autofit.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.CheckInStore
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.readiness.demoSignalsFor
import java.time.LocalDate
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * why-this-weight, end to end: CONSISTENT profile, one finished session, Demo scenario Red. The callout says
 * "Lighter today" with the "Demo: " prefix; tapping it shows the "Based on:" line.
 * In-memory Room, real repositories, real WorkoutScreen, TEST-ONLY SharedPreferences. No AI, no Health Connect.
 */
class WhyThisWeightFlowTest {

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
            error("a prescription must never call the AI")
    }

    private class NoRhr : RhrDataSource {
        override suspend fun getAvailability() = HealthConnectAvailability.NotInstalled
        override suspend fun hasRequiredPermissions() = false
        override suspend fun getRhrSnapshot() = RhrReadinessSnapshot(null, emptyList())
    }

    /** The check-in is never asked in Demo mode; this keeps the sheet from ever opening. */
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
        }
    }

    @After fun tearDown() {
        db.close()
        context.deleteSharedPreferences(SETTINGS_PREFS)
    }

    /** One finished session 3 days ago: 40 kg x 10, 10, 9 with a typed RIR of 1. */
    private fun seedSession() = runBlocking {
        val end = System.currentTimeMillis() - 3 * day
        val id = workouts.startWorkout("Push", null)
        listOf(10, 10, 9).forEachIndexed { i, reps ->
            workouts.logSet(
                workoutId = id, exerciseId = press.id, setNumber = i + 1, weightKg = 40f, reps = reps, rirAchieved = 1f,
                targetRir = 2f, rirSource = RirSource.LOGGED, prescribedWeightKg = null, prescribedReps = null
            )
        }
        workouts.completeWorkoutBetween(id, end - hour, end)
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
                assessReadiness = AssessReadinessUseCase(
                    NoRhr(), workouts, readiness, override = ReadinessSignalOverride { demoSignalsFor(DemoScenario.RED) },
                    checkInStore = AlreadyAsked()
                ),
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

    @Test fun demoRed_showsTheReason_andTapExpandsBasedOn() {
        seedSession()
        val vm = newViewModel()
        compose.setContent { AutoFitTheme { WorkoutScreen(vm, onWorkoutComplete = {}, onLeave = {}) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Lighter today", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Demo: ", substring = true).assertExists()
        // Collapsed by default.
        assertTrue(compose.onAllNodesWithText("Based on:", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("workout_ex_1_callout").performClick()
        compose.onNodeWithText("Based on:", substring = true).assertExists()
    }

    private companion object {
        const val SETTINGS_PREFS = "why_this_weight_flow_test_settings"
    }
}
