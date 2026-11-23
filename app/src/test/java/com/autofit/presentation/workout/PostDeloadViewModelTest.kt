package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.overload.AdjustDirection
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.readiness.demoSignalsFor
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.SetField
import com.autofit.presentation.workout.rest.NoRestNotifier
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** post-deload spec §2.2 and §2.6 at the Workout screen: reference session for the prescription, deload-day set adjust. */
@OptIn(ExperimentalCoroutinesApi::class)
class PostDeloadViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val press = MasterExercise(5, "Machine Chest Press", "Chest", "Machine", true, setOf(Equipment.MACHINES))
    private val setsA = listOf(PreviousSet(1, 80f, 8, 2f), PreviousSet(2, 80f, 8, 2f), PreviousSet(3, 80f, 7, 2f))
    private val setsB = (1..3).map { PreviousSet(it, 65f, 4, 2f) }

    private fun scenario(s: DemoScenario) = object : ReadinessSignalOverride {
        override fun current() = demoSignalsFor(s)
    }

    private fun viewModel(workouts: FakeWorkoutRepo, override: ReadinessSignalOverride, planned: PlannedExercise): WorkoutViewModel {
        val library = FakeLibrary(listOf(planned.exercise))
        val readiness = FakeReadiness()
        val rhr = FakeRhr()
        return WorkoutViewModel(
            routineDayName = "Push",
            routineId = 1L,
            resumeWorkoutId = null,
            plannedExercises = listOf(planned),
            experienceLevel = ExperienceLevel.CONSISTENT,
            workoutRepository = workouts,
            assessReadiness = AssessReadinessUseCase(rhr, workouts, readiness, override = override),
            finishWorkout = FinishWorkoutUseCase(workouts, readiness),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), FakeSwapAi()),
            masterExerciseRepository = library,
            profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(library, FakeRoutines()),
            settingsRepository = FakeSettings(),
            restAlert = FakeRestAlert(),
            restNotifier = NoRestNotifier
        )
    }

    @Test fun green_afterADeload_prescribesFromTheReferenceSession_previousColumnKeepsTheDeload() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().apply {
            previousSets[press.id] = setsB
            referenceSets[press.id] = setsA
            performanceLogs[press.id] = PerformanceLog(press.name, 80f, 7, 2f, 2f, ExperienceLevel.CONSISTENT, 0)
        }
        val ex = viewModel(workouts, scenario(DemoScenario.GREEN), PlannedExercise(press, 3, 6, 10, 2f)).uiState.value.exercises[0]
        assertNull("no 'Adjusted to the ... rep range' after a deload", ex.prescription!!.rebasedRange)
        assertTrue("prefill comes from session A (80 kg), not the deload", ex.recommendedWeightKg!! > 80f)
        assertEquals("Previous column still shows the deload session", 65f, ex.rows[0].previous!!.weightKg, 0f)
    }

    private fun deloadDay(): WorkoutViewModel {
        // Range 8-12, reference 80 x 8: the deload prescribes 8 x 0.7 = 6 reps, below repMin 8.
        val workouts = FakeWorkoutRepo().apply {
            previousSets[press.id] = (1..3).map { PreviousSet(it, 80f, 8, 2f) }
            performanceLogs[press.id] = PerformanceLog(press.name, 80f, 8, 2f, 2f, ExperienceLevel.CONSISTENT, 0)
        }
        return viewModel(workouts, scenario(DemoScenario.DELOAD), PlannedExercise(press, 3, 8, 12, 2f))
    }

    private fun WorkoutViewModel.logSet(kg: String, reps: String) {
        onSetFieldChanged(0, 1, SetField.WEIGHT, kg)
        onSetFieldChanged(0, 1, SetField.REPS, reps)
        onSetFieldChanged(0, 1, SetField.RIR, "2")
        onToggleSet(0, 1)
    }

    @Test fun deloadDay_setDoneAsPrescribed_noHarderThanPlannedPrompt() = runTest(main.dispatcher) {
        val vm = deloadDay()
        val row = vm.uiState.value.exercises[0].rows[0]
        assertEquals(6, row.prescribedReps)
        vm.logSet(row.kgText, row.repsText)
        assertNull(vm.uiState.value.exercises[0].setAdjust)
    }

    @Test fun deloadDay_setShortOfThePrescription_stillSuggestsLower() = runTest(main.dispatcher) {
        val vm = deloadDay()
        val row = vm.uiState.value.exercises[0].rows[0]
        vm.logSet(row.kgText, "5")
        val pending = vm.uiState.value.exercises[0].setAdjust
        assertNotNull(pending)
        assertEquals(AdjustDirection.DOWN, pending!!.adjustment.direction)
    }
}
