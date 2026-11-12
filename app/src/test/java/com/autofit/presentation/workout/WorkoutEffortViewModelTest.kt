package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.settings.AppSettings
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeRoutines
import com.autofit.testing.FakeSettings
import com.autofit.testing.FakeSwapAi
import com.autofit.testing.FakeSwapCache
import com.autofit.testing.FakeRestAlert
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

/** Beginner (simplified) mode in the workout: no RIR typed, the Easy / Good / Hard tap, rep-completion prescription. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutEffortViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val press = MasterExercise(2, "Dumbbell Bench Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS, Equipment.BENCH))
    private val curl = MasterExercise(5, "Dumbbell Curl", "Biceps", "Dumbbell", false, setOf(Equipment.DUMBBELLS))

    private class Rig(val workouts: FakeWorkoutRepo = FakeWorkoutRepo(), val settings: FakeSettings = FakeSettings())

    private fun viewModel(
        rig: Rig, planned: List<PlannedExercise>, level: ExperienceLevel = ExperienceLevel.SOME, resumeId: Long? = null
    ): WorkoutViewModel {
        val library = FakeLibrary(planned.map { it.exercise })
        val readiness = FakeReadiness()
        val rhr = FakeRhr()
        return WorkoutViewModel(
            routineDayName = "Push", routineId = 1L, resumeWorkoutId = resumeId, plannedExercises = planned,
            experienceLevel = level, workoutRepository = rig.workouts,
            assessReadiness = AssessReadinessUseCase(rhr, rig.workouts, readiness),
            finishWorkout = FinishWorkoutUseCase(rig.workouts, readiness),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), FakeSwapAi()),
            masterExerciseRepository = library, profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(library, FakeRoutines()),
            settingsRepository = rig.settings, restAlert = FakeRestAlert()
        )
    }

    private fun plan(ex: MasterExercise, sets: Int = 3) = PlannedExercise(ex, sets, 6, 10, 2f)

    private fun WorkoutViewModel.tick(exercise: Int, set: Int, kg: String = "20") {
        onSetFieldChanged(exercise, set, SetField.WEIGHT, kg)
        onSetFieldChanged(exercise, set, SetField.REPS, "8")
        onToggleSet(exercise, set)
    }

    private val WorkoutViewModel.s get() = uiState.value

    // ------------------------------------------------------------------ who is simplified

    @Test fun simplified_forNewAndSome_notForReturningOrConsistent() = runTest(main.dispatcher) {
        assertTrue(viewModel(Rig(), listOf(plan(press)), ExperienceLevel.NEW).s.simplified)
        assertTrue(viewModel(Rig(), listOf(plan(press)), ExperienceLevel.SOME).s.simplified)
        assertFalse(viewModel(Rig(), listOf(plan(press)), ExperienceLevel.RETURNING).s.simplified)
        assertFalse(viewModel(Rig(), listOf(plan(press)), ExperienceLevel.CONSISTENT).s.simplified)
    }

    @Test fun showRirAdvanced_switchesSimplifiedModeOff() = runTest(main.dispatcher) {
        val rig = Rig(settings = FakeSettings(AppSettings(showRirAdvanced = true)))
        assertFalse(viewModel(rig, listOf(plan(press)), ExperienceLevel.NEW).s.simplified)
    }

    // ------------------------------------------------------------------ logging

    @Test fun simplified_aSetTicksWithoutAnyRir_andIsStoredWithNoRirAndNoSource() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press)))
        vm.onSetFieldChanged(0, 1, SetField.RIR, "") // the (hidden) field is blank: never validated
        vm.tick(0, 1)
        val saved = rig.workouts.logSetCalls.single()
        assertNull(saved.rirAchieved)
        assertNull(saved.rirSource)
        assertEquals(2f, saved.targetRir) // the routine's target is kept internally for readiness
        assertTrue(vm.s.exercises[0].rows[0].isDone)
    }

    @Test fun classic_aTypedRirIsLogged_withSourceLogged() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press)), ExperienceLevel.CONSISTENT)
        vm.onSetFieldChanged(0, 1, SetField.RIR, "1.5")
        vm.tick(0, 1)
        assertEquals(1.5f, rig.workouts.logSetCalls.single().rirAchieved)
        assertEquals(RirSource.LOGGED, rig.workouts.logSetCalls.single().rirSource)
    }

    @Test fun classic_aBlankRirStillBlocksTheTick() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(press)), ExperienceLevel.CONSISTENT)
        vm.onSetFieldChanged(0, 1, SetField.RIR, "")
        vm.tick(0, 1)
        assertFalse(vm.s.exercises[0].rows[0].isDone)
        assertEquals(SetField.RIR, vm.s.exercises[0].rows[0].errorField)
    }

    // ------------------------------------------------------------------ the effort tap

    @Test fun effortTap_writesTheEstimateToTheExercise_andRemembersIt() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press, 2)))
        vm.tick(0, 1); vm.tick(0, 2)
        vm.onEffortTap(0, EffortTap.GOOD)
        assertEquals(EffortTap.GOOD, vm.s.exercises[0].effortTap)
        assertEquals(listOf(Triple(vm.s.workoutId!!, press.id, EffortTap.GOOD as EffortTap?)), rig.workouts.effortCalls)
    }

    @Test fun effortTap_changingItOverwrites() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press, 1)))
        vm.tick(0, 1)
        vm.onEffortTap(0, EffortTap.EASY)
        vm.onEffortTap(0, EffortTap.HARD)
        assertEquals(EffortTap.HARD, vm.s.exercises[0].effortTap)
        assertEquals(listOf(EffortTap.EASY, EffortTap.HARD), rig.workouts.effortCalls.map { it.third })
    }

    @Test fun effortTap_isIgnoredBeforeAnythingIsTicked_andInClassicMode() = runTest(main.dispatcher) {
        val rig = Rig()
        val beginner = viewModel(rig, listOf(plan(press)))
        beginner.onEffortTap(0, EffortTap.GOOD)
        assertNull(beginner.s.exercises[0].effortTap)
        val classicRig = Rig()
        val classic = viewModel(classicRig, listOf(plan(press)), ExperienceLevel.CONSISTENT)
        classic.onSetFieldChanged(0, 1, SetField.RIR, "2")
        classic.tick(0, 1)
        classic.onEffortTap(0, EffortTap.GOOD)
        assertNull(classic.s.exercises[0].effortTap)
        assertTrue(rig.workouts.effortCalls.isEmpty() && classicRig.workouts.effortCalls.isEmpty())
    }

    @Test fun aSetTickedAfterTheTap_carriesThatEstimate() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press, 2)))
        vm.tick(0, 1)
        vm.onEffortTap(0, EffortTap.HARD)
        vm.tick(0, 2)
        val second = rig.workouts.logSetCalls.last()
        assertEquals(0f, second.rirAchieved)
        assertEquals(RirSource.EFFORT_TAP, second.rirSource)
    }

    @Test fun effortTap_isPerExercise() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press, 1), plan(curl, 1)))
        vm.tick(0, 1); vm.onEffortTap(0, EffortTap.GOOD)
        vm.tick(1, 1)
        assertNull(vm.s.exercises[1].effortTap)
        assertNull(rig.workouts.logSetCalls.last().rirAchieved) // the second exercise was not rated
    }

    @Test fun resume_restoresTheTapFromTheStoredEstimates() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.workouts.unfinished = UnfinishedWorkout(7, "Push", 1L, System.currentTimeMillis() - 60_000, 2, System.currentTimeMillis())
        rig.workouts.logged = mutableListOf(
            LoggedSetRecord(press.id, 1, 20f, 8, 3f, 2f, 1_000, rirSource = RirSource.EFFORT_TAP),
            LoggedSetRecord(press.id, 2, 20f, 8, 3f, 2f, 2_000, rirSource = RirSource.EFFORT_TAP)
        )
        val vm = viewModel(rig, listOf(plan(press, 2)), resumeId = 7)
        assertEquals(EffortTap.EASY, vm.s.exercises[0].effortTap)
        assertTrue(vm.s.exercises[0].rows.all { it.isDone })
    }

    // ------------------------------------------------------------------ prescription

    private fun withHistory(rig: Rig, ex: MasterExercise, vararg previous: PreviousSet) {
        rig.workouts.performanceLogs[ex.id] = PerformanceLog(ex.name, previous.maxOf { it.weightKg }, previous.last().reps, 2f, 2f, ExperienceLevel.SOME)
        rig.workouts.previousSets[ex.id] = previous.toList()
    }

    private fun top(vararg reps: Int, source: RirSource? = null, rir: Float? = null) =
        reps.mapIndexed { i, r -> PreviousSet(i + 1, 20f, r, rir, source) }.toTypedArray()

    @Test fun prescription_simplified_allSetsAtTheTop_noData_raisesTheLoad_andResetsReps() = runTest(main.dispatcher) {
        val rig = Rig()
        withHistory(rig, press, *top(10, 10, 10)) // range 6-10, no readiness data: a "no data" Yellow must not freeze progress
        val ex = viewModel(rig, listOf(plan(press))).s.exercises[0]
        assertEquals(21.25f, ex.recommendedWeightKg!!, 0.001f) // 20 x 1.05 on the 1.25 kg grid
        assertEquals(6, ex.recommendedReps)
        assertEquals(OverloadActionType.INCREASE_LOAD, ex.prescription!!.actionType)
        assertFalse(ex.overloadRationale.contains("RIR", ignoreCase = true))
    }

    @Test fun prescription_classic_sameHistory_keepsTheOldBehaviour() = runTest(main.dispatcher) {
        val rig = Rig()
        withHistory(rig, press, *top(10, 10, 10))
        val ex = viewModel(rig, listOf(plan(press)), ExperienceLevel.CONSISTENT).s.exercises[0]
        assertEquals(20f, ex.recommendedWeightKg!!, 0.001f) // Yellow (no data) holds the weight, exactly as before
    }

    @Test fun prescription_simplified_aHardTapBlocksTheIncrease() = runTest(main.dispatcher) {
        val rig = Rig()
        withHistory(rig, press, *top(10, 10, 10, source = RirSource.EFFORT_TAP, rir = 0f))
        val ex = viewModel(rig, listOf(plan(press))).s.exercises[0]
        assertEquals(20f, ex.recommendedWeightKg!!, 0.001f)
    }

    @Test fun prescription_simplified_aMissedSet_holdsTheWeight() = runTest(main.dispatcher) {
        val rig = Rig()
        withHistory(rig, press, *top(10, 5, 10)) // one set below the range minimum (6)
        val ex = viewModel(rig, listOf(plan(press))).s.exercises[0]
        assertEquals(20f, ex.recommendedWeightKg!!, 0.001f)
        assertEquals(6, ex.recommendedReps)
    }

    @Test fun addedExercise_inSimplifiedMode_keepsTheBeginnerTargetRirInternally() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(press)))
        vm.addExercises(listOf(curl))
        assertEquals(2f, vm.s.exercises.last().targetRir, 0f) // BEGINNER_TARGET_RIR, never shown
    }
}
