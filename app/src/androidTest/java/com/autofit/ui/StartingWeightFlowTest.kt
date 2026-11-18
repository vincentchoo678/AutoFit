package com.autofit.ui

import android.content.Context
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
import com.autofit.data.settings.SharedPreferencesSettingsRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Starting-weight suggestion, end to end: in-memory Room, the real repositories and the real WorkoutScreen. No AI is used
 * (a fake that fails if it is ever called), Health Connect is empty, and settings use a TEST-ONLY SharedPreferences file,
 * never the app's own, so a run cannot touch the owner's data.
 *
 * History: one Dumbbell Curl session 10 days ago, one rep at 50 kg (best e1RM 50, inside 90 days). A never-logged Hammer
 * Curl (same muscle group, dumbbells, not compound), range 8-12, RIR 1.5, gets 50 x 0.8 = 40, 40 / (1 + 9.5 / 30) = 30.4,
 * rounded down to the 1.25 kg step = 30 kg x 8. A machine leg lift has no related history, so it gets the plain sentence.
 */
class StartingWeightFlowTest {

    @get:Rule val compose = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: AppDatabase
    private lateinit var workouts: WorkoutRepositoryImpl
    private lateinit var master: MasterExerciseRepositoryImpl
    private lateinit var history: HistoryRepositoryImpl
    private lateinit var routines: RoutineRepositoryImpl
    private lateinit var readiness: ReadinessRepositoryImpl
    private lateinit var settings: SharedPreferencesSettingsRepository
    private lateinit var curl: MasterExercise
    private lateinit var hammer: MasterExercise
    private lateinit var legPress: MasterExercise

    private val day = 86_400_000L
    private val hour = 3_600_000L

    private class NoAi : SwapAiService {
        override suspend fun chooseSubstitute(current: MasterExercise, candidates: List<MasterExercise>): AiOutcome<SwapChoice> =
            error("the starting weight must never call the AI")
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
        context.deleteSharedPreferences(SETTINGS_PREFS)
        settings = SharedPreferencesSettingsRepository(context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE))
        runBlocking {
            insertExercise("Dumbbell Curl", "Biceps", "Dumbbell", compound = false, setOf(Equipment.DUMBBELLS))
            insertExercise("Hammer Curl", "Biceps", "Dumbbell", compound = false, setOf(Equipment.DUMBBELLS))
            insertExercise("Leg Press", "Legs", "Machine", compound = true, setOf(Equipment.MACHINES))
            val all = master.getAll()
            curl = all.first { it.name == "Dumbbell Curl" }
            hammer = all.first { it.name == "Hammer Curl" }
            legPress = all.first { it.name == "Leg Press" }
        }
    }

    @After fun tearDown() {
        db.close()
        context.deleteSharedPreferences(SETTINGS_PREFS)
    }

    private suspend fun insertExercise(name: String, group: String, type: String, compound: Boolean, equipment: Set<Equipment>) {
        db.masterExerciseDao().insertOne(
            MasterExerciseEntity(
                name = name, primaryMuscleGroup = group, equipmentType = type, isCompound = compound,
                requiredEquipment = equipment.toDbString()
            )
        )
    }

    /** One completed Dumbbell Curl session 10 days ago, one rep at [kg] (so its e1RM is [kg]). */
    private fun seedCurl(kg: Float) = runBlocking {
        val end = System.currentTimeMillis() - 10 * day
        val id = workouts.startWorkout("Arms", null)
        workouts.logSet(
            workoutId = id, exerciseId = curl.id, setNumber = 1, weightKg = kg, reps = 1, rirAchieved = 2f,
            targetRir = 2f, rirSource = null, prescribedWeightKg = null, prescribedReps = null
        )
        workouts.completeWorkoutBetween(id, end - hour, end)
    }

    private fun newViewModel(exercise: MasterExercise): WorkoutViewModel {
        var vm: WorkoutViewModel? = null
        // viewModelScope runs on the main dispatcher, so build it there.
        compose.runOnUiThread {
            vm = WorkoutViewModel(
                routineDayName = "Arms",
                routineId = null,
                resumeWorkoutId = null,
                plannedExercises = listOf(PlannedExercise(exercise, 3, 8, 12, 1.5f)),
                experienceLevel = ExperienceLevel.CONSISTENT,
                workoutRepository = workouts,
                assessReadiness = AssessReadinessUseCase(NoRhr(), workouts, readiness),
                finishWorkout = FinishWorkoutUseCase(workouts, readiness),
                suggestSwap = SuggestExerciseSwapUseCase(SwapCacheRepositoryImpl(db.exerciseSwapCacheDao(), master), NoAi()),
                masterExerciseRepository = master,
                profileRepository = ProfileRepositoryImpl(db.userProfileDao()),
                customExercises = CustomExerciseManager(master, routines),
                settingsRepository = settings,
                restAlert = RestAlert { },
                restNotifier = NoRestNotifier,
                historyRepository = history
            )
        }
        return checkNotNull(vm)
    }

    private fun show(vm: WorkoutViewModel) {
        compose.setContent { AutoFitTheme { WorkoutScreen(vm, onWorkoutComplete = {}, onLeave = {}) } }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun suggestion_namesTheCurl_useFillsTheRows_andNothingIsPrescribed() {
        seedCurl(50f)
        val vm = newViewModel(hammer)
        show(vm)
        waitForText("Suggested start: 30 kg x 8")
        compose.onNodeWithText("Dumbbell Curl", substring = true).assertExists()

        // Nothing is prefilled without the tap.
        assertTrue(vm.uiState.value.exercises[0].rows.all { it.kgText.isEmpty() })

        compose.onNodeWithText("Use").performScrollTo().performClick()
        compose.waitForIdle()
        val rows = vm.uiState.value.exercises[0].rows
        assertEquals(listOf("30", "30", "30"), rows.map { it.kgText })
        assertEquals(listOf("8", "8", "8"), rows.map { it.repsText })
        assertTrue("an estimate is not a prescription", rows.all { it.prescribedKg == null && it.prescribedReps == null })

        // Ticking a set logs it with a null prescription (it is the user's choice, not a prescription).
        compose.runOnUiThread { vm.onToggleSet(0, 1) }
        compose.waitUntil(10_000) { runBlocking { workouts.getUnfinishedWorkout()?.setCount ?: 0 } >= 1 }
        val workoutId = runBlocking { workouts.getUnfinishedWorkout()!!.id }
        val logged = runBlocking { db.exercisePerformanceDao().getForWorkout(workoutId) }
        assertEquals(30f, logged.single().weightKg, 0f)
        assertNull(logged.single().prescribedWeightKg)
        assertNull(logged.single().prescribedReps)
    }

    @Test fun control_aMachineLegLiftWithNoRelatedHistory_showsTheAboutNRepsSentence() {
        seedCurl(50f)
        show(newViewModel(legPress))
        waitForText("about 14 reps")
        compose.onNodeWithText("First time: pick a weight you could lift for about 14 reps.").assertExists()
        compose.onAllNodesWithText("Suggested start", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("Use").assertCountEquals(0)
    }

    private companion object {
        const val SETTINGS_PREFS = "starting_weight_flow_test_settings"
    }
}
