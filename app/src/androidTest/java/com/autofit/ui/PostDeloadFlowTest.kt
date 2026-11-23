package com.autofit.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.RirSource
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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * post-deload, end to end (spec §4): session A (80 x 8, 8, 7 on a Green day) and deload session B (65 x 4 x 3 on a Red
 * day with streak 2) seeded with their readiness rows, then the Workout opens on a Green day (heart rate on baseline).
 * The card must not say "Adjusted to the ... rep range" and the weight is prefilled from the session-A based result.
 * In-memory Room, real repositories (incl. the new DAO read), real WorkoutScreen. No AI, no Health Connect.
 */
class PostDeloadFlowTest {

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

    /** Heart rate exactly on its 7-day baseline: Green from RHR. */
    private class OnBaselineRhr : RhrDataSource {
        override suspend fun getAvailability() = HealthConnectAvailability.Available
        override suspend fun hasRequiredPermissions() = true
        override suspend fun getRhrSnapshot() = RhrReadinessSnapshot(60, List(7) { 60 })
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

    /** A finished session [daysAgo] days ago; returns the local date it finished on (FinishWorkoutUseCase files its row there). */
    private fun seedSession(daysAgo: Int, kg: Float, reps: List<Int>): LocalDate {
        val end = System.currentTimeMillis() - daysAgo * day
        return seedSessionBetween(end - hour, end, kg, reps)
    }

    private fun seedSessionBetween(start: Long, end: Long, kg: Float, reps: List<Int>): LocalDate = runBlocking {
        val id = workouts.startWorkout("Push", null)
        reps.forEachIndexed { i, r ->
            workouts.logSet(
                workoutId = id, exerciseId = press.id, setNumber = i + 1, weightKg = kg, reps = r, rirAchieved = 2f,
                targetRir = 2f, rirSource = RirSource.LOGGED, prescribedWeightKg = null, prescribedReps = null
            )
        }
        workouts.completeWorkoutBetween(id, start, end)
        Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    private fun saveRow(date: LocalDate, level: ReadinessLevel) = runBlocking {
        readiness.saveReadinessAssessment(
            date, ReadinessInput(List(7) { 60 }, 60, 2f, 2f), ReadinessAssessment(level, null, 0f, false, "")
        )
    }

    private fun newViewModel(): WorkoutViewModel {
        var vm: WorkoutViewModel? = null
        compose.runOnUiThread {
            vm = WorkoutViewModel(
                routineDayName = "Push",
                routineId = null,
                resumeWorkoutId = null,
                plannedExercises = listOf(PlannedExercise(press, 3, 6, 10, 2f)),
                experienceLevel = ExperienceLevel.CONSISTENT,
                workoutRepository = workouts,
                assessReadiness = AssessReadinessUseCase(OnBaselineRhr(), workouts, readiness),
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

    @Test fun greenDayAfterADeload_prescribesFromSessionA_noAdjustedTitle() {
        // Rows in date order so the repository's streak counter gives B a streak of 2.
        saveRow(seedSession(5, 80f, listOf(8, 8, 7)), ReadinessLevel.GREEN)
        saveRow(LocalDate.now().minusDays(4), ReadinessLevel.RED)
        saveRow(seedSession(2, 65f, listOf(4, 4, 4)), ReadinessLevel.RED)

        val vm = newViewModel()
        compose.setContent { AutoFitTheme { WorkoutScreen(vm, onWorkoutComplete = {}, onLeave = {}) } }
        compose.waitUntil(10_000) { vm.uiState.value.exercises.firstOrNull()?.rows?.isNotEmpty() == true }
        compose.waitForIdle()

        val ex = vm.uiState.value.exercises[0]
        assertEquals(ReadinessLevel.GREEN, vm.uiState.value.readinessLevel)
        assertNull("no re-base after a deload", ex.prescription?.rebasedRange)
        assertTrue(
            "no 'Adjusted to the' title",
            compose.onAllNodesWithText("Adjusted to the", substring = true).fetchSemanticsNodes().isEmpty()
        )
        // Prefilled from session A (80 kg, Green increase), not re-estimated from the 65 x 4 deload sets (about 58.9 kg).
        val kg = ex.rows.map { it.kgText.toFloat() }
        assertTrue("prefill $kg comes from session A", kg.all { it > 80f })
        // The Previous column still shows what was actually done last time.
        assertEquals(65f, ex.rows[0].previous?.weightKg)
        // 2.2 "the PerformanceLog": built from session A's last set, so the card needs no separate "from" weight.
        val log = runBlocking { workouts.buildPerformanceLogForExercise(press.id, press.name, 2f, ExperienceLevel.CONSISTENT) }
        assertEquals(80f, log?.lastWeightKg)
        assertEquals(7, log?.lastReps)
    }

    @Test fun deloadSessionAcrossMidnight_isFoundByItsFinishDay() {
        saveRow(seedSession(6, 80f, listOf(8, 8, 7)), ReadinessLevel.GREEN)
        saveRow(LocalDate.now().minusDays(4), ReadinessLevel.RED)
        // Started 23:30 three days ago, finished 00:30 two days ago: the row is filed under the finish day.
        val zone = ZoneId.systemDefault()
        val finishDay = LocalDate.now().minusDays(2)
        val end = finishDay.atTime(0, 30).atZone(zone).toInstant().toEpochMilli()
        val rowDay = seedSessionBetween(end - hour, end, 65f, listOf(4, 4, 4))
        assertEquals(finishDay, rowDay)
        saveRow(rowDay, ReadinessLevel.RED)

        val reference = runBlocking { workouts.getReferenceSessionSets(press.id, -1L) }
        assertEquals(listOf(80f, 80f, 80f), reference.map { it.weightKg })
    }

    private companion object {
        const val SETTINGS_PREFS = "post_deload_flow_test_settings"
    }
}
