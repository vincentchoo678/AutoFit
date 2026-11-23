package com.autofit.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
import com.autofit.data.settings.SharedPreferencesSettingsRepository
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.swap.SwapAiService
import com.autofit.domain.swap.SwapChoice
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.readiness.ReadinessContent
import com.autofit.presentation.readiness.ReadinessUiState
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.today.TodayContent
import com.autofit.presentation.today.TodayUiState
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.presentation.workout.RestAlert
import com.autofit.presentation.workout.WorkoutScreen
import com.autofit.presentation.workout.WorkoutViewModel
import com.autofit.presentation.workout.rest.NoRestNotifier
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import java.time.LocalDate
import java.time.ZoneId

/**
 * ui-polish-v2, end to end (spec §4): the real Today and Readiness content for a Red that rests on the check-in only
 * (heart rate not connected) after a session done as planned, and the real Workout screen's running rest timer.
 * The spec names Demo Red; a Demo assessment carries heart-rate and effort samples, so it can never show the
 * check-in-only caption. A real Red check-in assessment is used instead. No AI, no Health Connect.
 */
class UiPolishFlowTest {

    @get:Rule val compose = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.now()
    private var db: AppDatabase? = null

    /** Red from "Run down" only, 3 in a row; a session yesterday with every set done as planned (no effort signal). */
    private val runDown = Assessment(
        level = ReadinessLevel.RED, rhrDeviationPct = null, baselineBpm = null, todayBpm = null, rirDelta = null,
        lastSessionDate = today.minusDays(1), lastSessionName = "Push A", consecutiveReds = 3, isDeload = true,
        reasons = emptyList(), checkIn = CheckIn.RUN_DOWN
    )

    @After fun tearDown() {
        db?.close()
        context.deleteSharedPreferences(SETTINGS_PREFS)
    }

    @Test fun todayCaption_namesTheCheckIn() {
        compose.setContent {
            AutoFitTheme {
                TodayContent(
                    TodayUiState(isLoading = false, today = today, assessment = runDown, healthConnect = HealthConnectAvailability.NotInstalled),
                    ZoneId.systemDefault(), {}, {}, {}, {}, {}, {}, {}, {}
                )
            }
        }
        compose.onNodeWithText("You said: run down, heart rate not connected").assertExists()
        assertTrue(compose.onAllNodesWithContentDescription("Not enough data", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun readiness_basedOnAndStreak() {
        compose.setContent {
            AutoFitTheme {
                ReadinessContent(
                    state = ReadinessUiState(isLoading = false, assessment = runDown, healthConnectAvailability = HealthConnectAvailability.NotInstalled),
                    today = today, onConnectClick = {}, onSkipHealthConnect = {}, onUseHealthConnectAgain = {},
                    onBack = {}, onChooseWorkout = {}
                )
            }
        }
        compose.onNodeWithText("3 fatigued days in a row").assertExists()
        compose.onNodeWithText("Last session: no effort typed (done as planned)").performScrollTo().assertIsDisplayed()
    }

    private class NoAi : SwapAiService {
        override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> =
            error("never called")
    }

    private class NoRhr : RhrDataSource {
        override suspend fun getAvailability() = HealthConnectAvailability.NotInstalled
        override suspend fun hasRequiredPermissions() = false
        override suspend fun getRhrSnapshot() = RhrReadinessSnapshot(null, emptyList())
    }

    @Test fun restTimer_showsPlusFiveSeconds() {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build().also { db = it }
        val readiness = ReadinessRepositoryImpl(database.readinessHistoryDao())
        val workouts = WorkoutRepositoryImpl(database.workoutLogDao(), database.exercisePerformanceDao(), database.masterExerciseDao(), readiness)
        val master = MasterExerciseRepositoryImpl(database.masterExerciseDao(), database.exercisePerformanceDao())
        context.deleteSharedPreferences(SETTINGS_PREFS)
        val settings = SharedPreferencesSettingsRepository(context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE))
        val press = runBlocking {
            database.masterExerciseDao().insertOne(
                MasterExerciseEntity(
                    name = "Chest Press Machine", primaryMuscleGroup = "Chest", equipmentType = "Machine", isCompound = true,
                    requiredEquipment = setOf(Equipment.MACHINES).toDbString()
                )
            )
            val p = master.getAll().first { it.name == "Chest Press Machine" }
            // One earlier session, so the rows are prefilled and set 1 can be ticked as it is.
            val end = System.currentTimeMillis() - 3 * 86_400_000L
            val id = workouts.startWorkout("Push", null)
            (1..3).forEach { n ->
                workouts.logSet(id, p.id, n, 40f, 10, 2f, 2f, RirSource.LOGGED, null, null)
            }
            workouts.completeWorkoutBetween(id, end - 3_600_000L, end)
            p
        }
        var vm: WorkoutViewModel? = null
        compose.runOnUiThread {
            vm = WorkoutViewModel(
                routineDayName = "Push", routineId = null, resumeWorkoutId = null,
                plannedExercises = listOf(PlannedExercise(press, 3, 8, 12, 2f)),
                experienceLevel = ExperienceLevel.CONSISTENT,
                workoutRepository = workouts,
                assessReadiness = AssessReadinessUseCase(NoRhr(), workouts, readiness),
                finishWorkout = FinishWorkoutUseCase(workouts, readiness),
                suggestSwap = SuggestExerciseSwapUseCase(SwapCacheRepositoryImpl(database.exerciseSwapCacheDao(), master), NoAi()),
                masterExerciseRepository = master,
                profileRepository = ProfileRepositoryImpl(database.userProfileDao()),
                customExercises = CustomExerciseManager(master, RoutineRepositoryImpl(database.savedRoutineDao(), database.routineFolderDao())),
                settingsRepository = settings,
                restAlert = RestAlert { },
                restNotifier = NoRestNotifier,
                historyRepository = HistoryRepositoryImpl(database.workoutLogDao(), database.masterExerciseDao())
            )
        }
        val model = checkNotNull(vm)
        compose.setContent { AutoFitTheme { WorkoutScreen(model, onWorkoutComplete = {}, onLeave = {}) } }
        compose.waitUntil(10_000) { model.uiState.value.exercises.firstOrNull()?.rows?.isNotEmpty() == true }
        compose.onNodeWithTag(TestTags.setDone(1, 1)).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Add 5 seconds").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("+5 s", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("-5 s", useUnmergedTree = true).assertExists()
    }

    private companion object {
        const val SETTINGS_PREFS = "ui_polish_flow_test_settings"
    }
}
