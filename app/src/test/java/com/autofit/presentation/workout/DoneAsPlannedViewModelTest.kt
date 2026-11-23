package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RirSource
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.testing.FakeHistory
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRestAlert
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeRoutines
import com.autofit.testing.FakeSettings
import com.autofit.testing.FakeSwapAi
import com.autofit.testing.FakeSwapCache
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/**
 * done-as-planned, owner decision option A: ticking a prefilled row whose weight, reps AND RIR are untouched saves
 * RirSource.PLANNED; any edit (even retyping the same number) saves LOGGED. Beginners are unchanged.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DoneAsPlannedViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))
    private val fly = MasterExercise(2, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION))
    private val pushUp = MasterExercise(3, "Push-Up", "Chest", "Bodyweight", true, emptySet())

    private fun plan(ex: MasterExercise, sets: Int = 3) = PlannedExercise(ex, sets, 6, 10, 2f)

    private fun viewModel(
        workouts: FakeWorkoutRepo, planned: List<PlannedExercise>, level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        resumeId: Long? = null
    ): WorkoutViewModel {
        val library = FakeLibrary(planned.map { it.exercise })
        return WorkoutViewModel(
            routineDayName = "Push", routineId = 1L, resumeWorkoutId = resumeId, plannedExercises = planned,
            experienceLevel = level, workoutRepository = workouts,
            assessReadiness = AssessReadinessUseCase(FakeRhr(), workouts, FakeReadiness()),
            finishWorkout = FinishWorkoutUseCase(workouts, FakeReadiness()),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), FakeSwapAi()),
            masterExerciseRepository = library, profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(library, FakeRoutines()),
            settingsRepository = FakeSettings(), restAlert = FakeRestAlert()
        )
    }

    /** Bench with last session 60 x 8 (RIR 2, target 2), so the rows are prefilled with a real prescription. */
    private fun withHistory(source: RirSource? = RirSource.LOGGED) = FakeWorkoutRepo().apply {
        performanceLogs[bench.id] = PerformanceLog(bench.name, 60f, 8, 2f, 2f, ExperienceLevel.CONSISTENT)
        previousSets[bench.id] = (1..3).map { PreviousSet(it, 60f, 8, 2f, source) }
    }

    private val WorkoutViewModel.rows get() = uiState.value.exercises[0].rows

    // ------------------------------------------------------------------ spec §3 rows 1-4

    @Test fun row1_untouchedPrefilledRow_savesTheTargetRir_asPlanned() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        val row = vm.rows[0]
        assertTrue(row.prescribedKg != null)
        vm.onToggleSet(0, 1)
        val saved = repo.logSetCalls.single()
        assertEquals(row.kgText.toFloat(), saved.weightKg)
        assertEquals(row.repsText.toInt(), saved.reps)
        assertEquals(2f, saved.rirAchieved)
        assertEquals(RirSource.PLANNED, saved.rirSource)
        assertTrue(vm.rows[0].isDone)
        assertTrue(vm.rows[0].savedAsPlanned)
    }

    @Test fun row2_editedWeight_savesLogged_withNoLabel() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "62.5")
        vm.onToggleSet(0, 1)
        val saved = repo.logSetCalls.single()
        assertEquals(62.5f, saved.weightKg)
        assertEquals(RirSource.LOGGED, saved.rirSource)
        assertFalse(vm.rows[0].savedAsPlanned)
    }

    @Test fun row2b_editedReps_savesLogged() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.REPS, "9")
        vm.onToggleSet(0, 1)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.single().rirSource)
    }

    @Test fun row3_typedRir_wins_andIsLogged() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.RIR, "1")
        vm.onToggleSet(0, 1)
        assertEquals(1f, repo.logSetCalls.single().rirAchieved)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.single().rirSource)
    }

    @Test fun retypingTheSameRir_countsAsTyped() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.RIR, "")
        vm.onSetFieldChanged(0, 1, SetField.RIR, "2")
        vm.onToggleSet(0, 1)
        assertEquals(2f, repo.logSetCalls.single().rirAchieved)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.single().rirSource)
    }

    @Test fun row4_noPrescription_neverPlanned() = runTest(main.dispatcher) {
        // First-time exercise: nothing prescribed, the user types the weight; the prefilled RIR is saved as LOGGED as before.
        val repo = FakeWorkoutRepo()
        val vm = viewModel(repo, listOf(plan(fly)))
        assertNull(vm.rows[0].prescribedKg)
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "20")
        vm.onToggleSet(0, 1)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.single().rirSource)
        assertFalse(vm.rows[0].savedAsPlanned)
    }

    @Test fun anAddedSet_isNotAPrescription_soNeverPlanned() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench, sets = 1)))
        vm.onAddSet(0)
        vm.onToggleSet(0, 2)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.single().rirSource)
    }

    @Test fun blankRir_stillBlocksTheTick() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.RIR, "")
        vm.onToggleSet(0, 1)
        assertEquals(SetField.RIR, vm.rows[0].errorField)
        assertTrue(repo.logSetCalls.isEmpty())
    }

    // ------------------------------------------------------------------ app-made changes (review round 1)

    private fun withBodyweightHistory() = FakeWorkoutRepo().apply {
        performanceLogs[pushUp.id] = PerformanceLog(pushUp.name, 0f, 10, 2f, 2f, ExperienceLevel.CONSISTENT)
        previousSets[pushUp.id] = (1..3).map { PreviousSet(it, 0f, 10, 2f, RirSource.LOGGED) }
    }

    @Test fun bodyweight_carriedZeroWeight_keepsLaterRowsAsPlanned() = runTest(main.dispatcher) {
        val repo = withBodyweightHistory()
        val vm = viewModel(repo, listOf(plan(pushUp)))
        assertTrue(vm.rows[1].isUntouchedPrescription)
        vm.onToggleSet(0, 1)
        vm.onToggleSet(0, 2)
        assertEquals(listOf(RirSource.PLANNED, RirSource.PLANNED), repo.logSetCalls.map { it.rirSource })
        assertTrue(vm.rows[1].savedAsPlanned)
    }

    @Test fun carriedForwardWeight_thatDiffersFromThePlan_marksLaterRowsTouched() = runTest(main.dispatcher) {
        // Set 1 done with a 10 kg vest: the 10 is carried into set 2, which is then no longer the plan.
        val repo = withBodyweightHistory()
        val vm = viewModel(repo, listOf(plan(pushUp)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "10")
        vm.onToggleSet(0, 1)
        assertEquals("10", vm.rows[1].kgText)
        vm.onToggleSet(0, 2)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.last().rirSource)
        assertFalse(vm.rows[1].savedAsPlanned)
    }

    @Test fun appliedSetAdjust_marksTheRemainingRowsTouched() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.RIR, "0") // much harder than the target 2: a "lower" suggestion
        vm.onToggleSet(0, 1)
        assertTrue("expected a set-adjust suggestion", vm.uiState.value.exercises[0].setAdjust != null)
        vm.onApplySetAdjust(0)
        vm.onToggleSet(0, 2)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.last().rirSource)
    }

    // ------------------------------------------------------------------ row 6: beginners unchanged

    @Test fun row6_beginner_untouchedTick_isUnchanged() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)), ExperienceLevel.SOME)
        vm.onToggleSet(0, 1)
        assertNull(repo.logSetCalls.single().rirAchieved)
        assertNull(repo.logSetCalls.single().rirSource)
        assertFalse(vm.rows[0].savedAsPlanned)
    }

    // ------------------------------------------------------------------ untick, correct, resume

    @Test fun untickThenCorrectRir_savesLogged() = runTest(main.dispatcher) {
        val repo = withHistory()
        val vm = viewModel(repo, listOf(plan(bench)))
        vm.onToggleSet(0, 1)
        vm.onToggleSet(0, 1) // untick
        assertFalse(vm.rows[0].savedAsPlanned)
        vm.onSetFieldChanged(0, 1, SetField.RIR, "1")
        vm.onToggleSet(0, 1)
        assertEquals(RirSource.LOGGED, repo.logSetCalls.last().rirSource)
        assertEquals(1f, repo.logSetCalls.last().rirAchieved)
    }

    @Test fun resume_keepsThePlannedLabel_andALoggedSetStaysLoggedWhenReticked() = runTest(main.dispatcher) {
        val repo = withHistory().apply {
            unfinished = UnfinishedWorkout(7, "Push", 1L, System.currentTimeMillis() - 60_000, 2, System.currentTimeMillis())
            logged = mutableListOf(
                LoggedSetRecord(bench.id, 1, 60f, 8, 2f, 2f, 1_000, rirSource = RirSource.PLANNED, prescribedWeightKg = 60f, prescribedReps = 8),
                LoggedSetRecord(bench.id, 2, 60f, 8, 2f, 2f, 2_000, rirSource = RirSource.LOGGED, prescribedWeightKg = 60f, prescribedReps = 8)
            )
        }
        val vm = viewModel(repo, listOf(plan(bench)), resumeId = 7)
        assertTrue(vm.rows[0].savedAsPlanned)
        assertFalse(vm.rows[1].savedAsPlanned)
        vm.onToggleSet(0, 2); vm.onToggleSet(0, 2) // untick and re-tick the typed set without editing
        assertEquals(RirSource.LOGGED, repo.logSetCalls.last().rirSource)
    }

    // ------------------------------------------------------------------ prescription inputs unchanged

    @Test fun prescription_isTheSame_whetherTheLastSetsWerePlannedOrLogged() = runTest(main.dispatcher) {
        val fromLogged = viewModel(withHistory(RirSource.LOGGED), listOf(plan(bench))).uiState.value.exercises[0]
        val fromPlanned = viewModel(withHistory(RirSource.PLANNED), listOf(plan(bench))).uiState.value.exercises[0]
        assertEquals(fromLogged.recommendedWeightKg, fromPlanned.recommendedWeightKg)
        assertEquals(fromLogged.recommendedReps, fromPlanned.recommendedReps)
        assertEquals(fromLogged.prescription?.actionType, fromPlanned.prescription?.actionType)
    }

    // ------------------------------------------------------------------ edit mode

    private fun editViewModel(repo: FakeWorkoutRepo): EditWorkoutViewModel {
        val start = 1_700_000_000_000L
        val workout = CompletedWorkout(
            id = 5, dayName = "Push A", startedAt = Instant.ofEpochMilli(start), finishedAt = Instant.ofEpochMilli(start + 3_600_000L),
            durationMinutes = 60, exercises = listOf(CompletedExercise(1, bench.name, false, listOf(LoggedSet(1, 60f, 8, 2f)))), routineId = 9
        )
        val library = FakeLibrary(listOf(bench))
        val profile = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())
        return EditWorkoutViewModel(
            workoutId = 5, workoutRepository = repo, historyRepository = FakeHistory(listOf(workout)),
            masterExerciseRepository = library, profileRepository = FakeProfile(profile), settingsRepository = FakeSettings(),
            customExercises = CustomExerciseManager(library, FakeRoutines()), zone = java.time.ZoneId.of("UTC")
        )
    }

    private fun plannedLog() = FakeWorkoutRepo().apply {
        logged = mutableListOf(
            LoggedSetRecord(bench.id, 1, 60f, 8, 2f, 2f, 1_000, rirSource = RirSource.PLANNED, prescribedWeightKg = 60f, prescribedReps = 8),
            LoggedSetRecord(bench.id, 2, 60f, 8, 2f, 2f, 2_000, rirSource = RirSource.PLANNED, prescribedWeightKg = 60f, prescribedReps = 8)
        )
    }

    @Test fun editMode_untouchedPlannedSet_staysPlanned_anEditedOneBecomesLogged() = runTest(main.dispatcher) {
        val repo = plannedLog()
        val vm = editViewModel(repo)
        vm.onSetFieldChanged(0, 2, SetField.RIR, "1")
        vm.onSave()
        val sets = repo.replaceCalls.single().second[0].sets
        assertEquals(RirSource.PLANNED, sets[0].rirSource)
        assertEquals(RirSource.LOGGED, sets[1].rirSource)
        assertEquals(1f, sets[1].rirAchieved)
    }

    @Test fun editMode_aWeightEdit_alsoBecomesLogged() = runTest(main.dispatcher) {
        val repo = plannedLog()
        val vm = editViewModel(repo)
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "62.5")
        vm.onSave()
        assertEquals(RirSource.LOGGED, repo.replaceCalls.single().second[0].sets[0].rirSource)
    }
}
