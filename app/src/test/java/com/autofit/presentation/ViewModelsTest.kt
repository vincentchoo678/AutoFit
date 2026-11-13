package com.autofit.presentation

import com.autofit.data.settings.SharedPreferencesSettingsRepository
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.settings.ThemeChoice
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase
import com.autofit.domain.workout.UnfinishedStatus
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.library.LibraryViewModel
import com.autofit.presentation.readiness.ReadinessViewModel
import com.autofit.presentation.routine.RoutineViewModel
import com.autofit.presentation.settings.SettingsViewModel
import com.autofit.presentation.today.TodayViewModel
import com.autofit.presentation.workout.WorkoutSummaryUiState
import com.autofit.presentation.workout.WorkoutSummaryViewModel
import com.autofit.testing.FakeCloudAi
import com.autofit.testing.FakeHistory
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeSettings
import com.autofit.testing.FakeMeasurements
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.InMemoryPrefs
import com.autofit.testing.MainDispatcherRule
import com.autofit.testing.StatefulRoutines
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** The other ViewModels (WorkoutViewModel has its own file). Fakes only; no database, no network. */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {

    @get:Rule val main = MainDispatcherRule()

    private val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.entries.first(), 4, TrainingLocation.GYM, emptySet())

    private fun routine(name: String, vararg days: String) = GeneratedRoutine(
        name, days.map { RoutineDay(it, listOf(RoutineExercise("Barbell Bench Press", 3, 6, 10, 2f))) }
    )

    // ------------------------------------------------------------------------------------ RoutineViewModel

    private fun routineVm(store: StatefulRoutines, ai: FakeCloudAi) = RoutineViewModel(ai, FakeLibrary(), store, FakeHistory(), FakeSettings())

    @Test fun routine_generate_savesANewRoutine_andKeepsTheOldOne() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val oldId = store.seed(routine("Old plan", "A"), active = true)
        val vm = routineVm(store, FakeCloudAi(AiOutcome.Success(routine("New plan", "X", "Y"))))

        vm.generateRoutine(profile, activate = true) // "Regenerate": the new one becomes active, the old one is kept

        val all = vm.uiState.value.routines
        assertEquals(setOf("Old plan", "New plan"), all.map { it.name }.toSet())
        assertTrue(all.any { it.id == oldId })
        assertEquals("New plan", vm.uiState.value.active?.name)
        assertTrue(vm.uiState.value.generationSucceeded)
    }

    @Test fun routine_generate_withKeepCurrent_leavesTheActiveRoutine_andAsksToActivate() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val oldId = store.seed(routine("Old plan", "A"), active = true)
        val vm = routineVm(store, FakeCloudAi(AiOutcome.Success(routine("New plan", "X"))))

        vm.generateRoutine(profile, activate = false)

        assertEquals(oldId, vm.uiState.value.active?.id)
        assertEquals(2, vm.uiState.value.routines.size)
        assertEquals("New plan", vm.uiState.value.activationPrompt?.name)
    }

    @Test fun routine_generateFailure_showsAFriendlyMessage_andSavesNothing() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val oldId = store.seed(routine("Old plan", "A"), active = true)
        val ai = FakeCloudAi(AiOutcome.Failure(AiFailureReason.HALLUCINATED_EXERCISE, "raw server text", rejectedName = "Moon Press"))
        val vm = routineVm(store, ai)

        vm.generateRoutine(profile, activate = true)

        val failure = vm.uiState.value.generationFailure!!
        assertTrue(failure.message.contains("exercise library"))
        assertFalse("the raw provider text is not shown", failure.message.contains("raw server text"))
        assertEquals("Moon Press", failure.rejectedName)
        assertEquals(listOf(oldId), vm.uiState.value.routines.map { it.id })
        assertFalse(vm.uiState.value.generationSucceeded)
        assertFalse(vm.uiState.value.isLoading)
    }

    // ------------------------------------------------------------------------------------ ReadinessViewModel

    private fun redDayRhr() = FakeRhr(RhrReadinessSnapshot(todayRhr = 66, sevenDayBaseline = List(7) { 60 }))

    @Test fun readiness_opening_assessesAndSavesNothing_andReopeningDoesNotChangeTheStoredStreak() = runTest(main.dispatcher) {
        val readiness = FakeReadiness(streak = 1) // one saved Red session already
        val rhr = redDayRhr()
        val vm = ReadinessViewModel(rhr, AssessReadinessUseCase(rhr, FakeWorkoutRepo(), readiness))

        val first = vm.uiState.value.assessment!!
        assertEquals(ReadinessLevel.RED, first.level)
        assertEquals("saved streak + today's Red is shown", 2, first.consecutiveReds)

        vm.refresh(); vm.refresh() // re-opening on the same red day

        assertEquals("opening never saves", 0, readiness.saves)
        assertEquals("the stored streak is unchanged", 1, readiness.getConsecutiveRedFlagsStreak())
        assertEquals(2, vm.uiState.value.assessment!!.consecutiveReds)
    }

    // ------------------------------------------------------------------------------------ TodayViewModel

    private fun todayVm(
        workouts: FakeWorkoutRepo = FakeWorkoutRepo(),
        routines: StatefulRoutines = StatefulRoutines(),
        history: FakeHistory = FakeHistory()
    ): TodayViewModel {
        val readiness = FakeReadiness()
        val rhr = FakeRhr()
        val assess = AssessReadinessUseCase(rhr, workouts, readiness)
        return TodayViewModel(
            assess, rhr, history, routines, FakeProfile(profile), FakeMeasurements(), FakeLibrary(), workouts,
            ResolveUnfinishedWorkoutUseCase(workouts), SaveUnfinishedWorkoutUseCase(workouts, readiness, assess)
        )
    }

    private val hour = 3_600_000L
    private fun unfinished(hoursAgo: Long, sets: Int) =
        UnfinishedWorkout(id = 9, dayName = "Push", routineId = 1, startedAtMillis = System.currentTimeMillis() - hoursAgo * hour, setCount = sets, lastSetMillis = null)

    @Test fun today_unfinishedCard_none() = runTest(main.dispatcher) {
        assertEquals(UnfinishedStatus.None, todayVm().state.value.unfinished)
    }

    @Test fun today_unfinishedCard_recent() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().also { it.unfinished = unfinished(hoursAgo = 1, sets = 4) }
        assertTrue(todayVm(workouts).state.value.unfinished is UnfinishedStatus.Recent)
    }

    @Test fun today_unfinishedCard_stale() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().also { it.unfinished = unfinished(hoursAgo = 400, sets = 4) }
        assertTrue(todayVm(workouts).state.value.unfinished is UnfinishedStatus.Stale)
        assertTrue("stale with sets is kept for the user to decide", workouts.discarded.isEmpty())
    }

    @Test fun today_unfinishedCard_staleWithZeroSets_isAutoDiscarded() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().also { it.unfinished = unfinished(hoursAgo = 400, sets = 0) }
        val vm = todayVm(workouts)
        assertEquals(UnfinishedStatus.None, vm.state.value.unfinished)
        assertEquals(listOf(9L), workouts.discarded)
    }

    private fun completed(id: Long, day: String, routineId: Long, finished: Long) = CompletedWorkout(
        id = id, dayName = day, startedAt = Instant.ofEpochMilli(finished - hour), finishedAt = Instant.ofEpochMilli(finished),
        durationMinutes = 60, exercises = emptyList(), routineId = routineId
    )

    @Test fun today_upNext_followsTheActiveRoutine_only() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val other = store.seed(routine("Other", "X", "Y"), active = false)
        val active = store.seed(routine("Active", "A", "B", "C"), active = true)
        val now = System.currentTimeMillis()
        val history = FakeHistory(
            listOf(
                completed(1, "B", active, now - 2 * hour),   // the active routine's newest session was day B -> next is C
                completed(2, "X", other, now - 1 * hour)     // a newer session of ANOTHER routine must not matter
            )
        )
        assertEquals("C", todayVm(routines = store, history = history).state.value.upNext?.day?.dayName)
    }

    @Test fun today_upNext_isTheFirstDay_whenTheActiveRoutineHasNoHistory() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        store.seed(routine("Active", "A", "B"), active = true)
        assertEquals("A", todayVm(routines = store).state.value.upNext?.day?.dayName)
    }

    // ------------------------------------------------------------------------------------ WorkoutSummaryViewModel

    private fun summary(id: Long) = WorkoutSessionSummary(
        workoutId = id, routineDayName = "Push", completedAtMillis = 0L, durationSeconds = 3_000, totalSets = 3, totalVolumeKg = 1500f,
        exercises = listOf(ExerciseSessionSummary("Barbell Bench Press", 3, BestSet(110f, 5), 1500f)), effort = null
    )

    private fun benchSession(id: Long, kg: Float, finished: Long) = CompletedWorkout(
        id, "Push", Instant.ofEpochMilli(finished - hour), Instant.ofEpochMilli(finished), 60,
        listOf(CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, kg, 5, 2f))))
    )

    @Test fun summary_prCount_countsExercisesThatBeatTheirHistory() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().also { it.sessionSummaries[2] = summary(2); it.sessionSummaries[1] = summary(1) }
        val history = FakeHistory(listOf(benchSession(2, 110f, 20 * hour), benchSession(1, 100f, 10 * hour)))

        val second = WorkoutSummaryViewModel(2, workouts, history).uiState.value as WorkoutSummaryUiState.Loaded
        val first = WorkoutSummaryViewModel(1, workouts, history).uiState.value as WorkoutSummaryUiState.Loaded
        assertEquals(1, second.prCount)
        assertEquals("the first session of an exercise has nothing to beat", 0, first.prCount)
    }

    @Test fun summary_completionAnimationFlag_isSetOnce() = runTest(main.dispatcher) {
        val vm = WorkoutSummaryViewModel(1, FakeWorkoutRepo().also { it.sessionSummaries[1] = summary(1) }, FakeHistory())
        assertFalse(vm.completionPlayed)
        vm.markCompletionPlayed()
        vm.markCompletionPlayed()
        assertTrue(vm.completionPlayed)
    }

    @Test fun summary_completionAnimationFlag_survivesARecreatedViewModel() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().also { it.sessionSummaries[1] = summary(1) }
        val saved = androidx.lifecycle.SavedStateHandle() // the saved state that outlives the ViewModel
        WorkoutSummaryViewModel(1, workouts, FakeHistory(), saved).markCompletionPlayed()
        // A new instance stands in for "recreated with the same saved state": it should still know the animation played.
        assertTrue(WorkoutSummaryViewModel(1, workouts, FakeHistory(), saved).completionPlayed)
    }

    // ------------------------------------------------------------------------------------ SettingsViewModel

    private fun settingsVm(prefs: InMemoryPrefs = InMemoryPrefs()) = SettingsViewModel(SharedPreferencesSettingsRepository(prefs))

    @Test fun settings_theLastPlateCannotBeRemoved() = runTest(main.dispatcher) {
        val prefs = InMemoryPrefs()
        val vm = settingsVm(prefs)
        listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5).forEach { vm.togglePlateSelected(it) } // leaves 1.25 only
        assertEquals(listOf(1.25), vm.settings.value.availablePlatesKg)
        vm.togglePlateSelected(1.25) // would empty the list
        assertEquals(listOf(1.25), vm.settings.value.availablePlatesKg)
    }

    @Test fun settings_restDefaults_clampToThirtySecondsToFiveMinutes() = runTest(main.dispatcher) {
        val vm = settingsVm()
        vm.setDefaultRestCompound(5); vm.setDefaultRestIsolation(9_999)
        assertEquals(30, vm.settings.value.defaultRestCompoundSec)
        assertEquals(300, vm.settings.value.defaultRestIsolationSec)
        vm.setDefaultRestCompound(150)
        assertEquals(150, vm.settings.value.defaultRestCompoundSec)
    }

    @Test fun settings_themeChoice_roundTrips() = runTest(main.dispatcher) {
        val prefs = InMemoryPrefs()
        val vm = settingsVm(prefs)
        assertEquals(ThemeChoice.SYSTEM, vm.settings.value.theme)
        vm.setTheme(ThemeChoice.DARK)
        assertEquals(ThemeChoice.DARK, vm.settings.value.theme)
        assertEquals(ThemeChoice.DARK, settingsVm(prefs).settings.value.theme) // a new ViewModel over the same storage
    }

    // ------------------------------------------------------------------------------------ Library / custom exercises

    private val press = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL))

    private fun libraryVm(library: FakeLibrary) =
        LibraryViewModel(library, FakeProfile(null), CustomExerciseManager(library, StatefulRoutines()))

    @Test fun library_createValidation_nameRules() = runTest(main.dispatcher) {
        val vm = libraryVm(FakeLibrary(listOf(press)))
        suspend fun create(name: String) = vm.manager.create(name, "Chest", setOf(Equipment.DUMBBELLS), true)

        assertTrue(create("a") is CustomExerciseResult.Invalid)                                   // too short
        assertTrue(create("x".repeat(100)) is CustomExerciseResult.Invalid)                       // too long
        assertTrue(create("  barbell bench press ") is CustomExerciseResult.Invalid)              // clashes with a library name
        assertTrue(create("My Cable Thing") is CustomExerciseResult.Saved)
        assertTrue(vm.state.value.exercises.any { it.name == "My Cable Thing" && it.isCustom })
    }

    @Test fun library_deleteIsBlockedWhenTheExerciseIsUsed_andAllowedWhenUnused() = runTest(main.dispatcher) {
        val used = MasterExercise(10, "My Used Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS), isCustom = true)
        val unused = MasterExercise(11, "My Spare Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS), isCustom = true)
        val library = FakeLibrary(listOf(press, used, unused)).also { it.loggedSets = mapOf(10L to 3) }
        val vm = libraryVm(library)

        assertTrue(vm.manager.delete(used) is CustomExerciseResult.Blocked)
        assertTrue(library.deleted.isEmpty())
        assertEquals(CustomExerciseResult.Deleted, vm.manager.delete(unused))
        assertEquals(listOf(11L), library.deleted)
        assertTrue("library exercises can never be deleted", vm.manager.delete(press) is CustomExerciseResult.Invalid)
        assertNull(vm.state.value.exercises.firstOrNull { it.id == 11L })
    }
}
