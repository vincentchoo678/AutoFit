package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReasonCode
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.readiness.demoSignalsFor
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.presentation.readiness.streakPillText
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * ui-polish-v2 rule 7 (review r1 #2): the Workout deload reason shows the SAME number the Readiness pill shows, i.e. the
 * assessment's consecutiveReds (saved streak + today). Both come from AssessReadinessUseCase; this pins the Workout side.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UiPolishStreakViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val press = MasterExercise(5, "Machine Chest Press", "Chest", "Machine", true, setOf(Equipment.MACHINES))

    @Test fun deloadReason_usesTheAssessmentsConsecutiveReds() = runTest(main.dispatcher) {
        val workouts = FakeWorkoutRepo().apply {
            previousSets[press.id] = (1..3).map { PreviousSet(it, 80f, 8, 2f) }
            // The SAVED streak in the log (1) differs from today's assessment on purpose.
            performanceLogs[press.id] = PerformanceLog(press.name, 80f, 8, 2f, 2f, ExperienceLevel.CONSISTENT, 1)
        }
        val demo = object : ReadinessSignalOverride { override fun current() = demoSignalsFor(DemoScenario.DELOAD) }
        val library = FakeLibrary(listOf(press))
        val readiness = FakeReadiness()
        val vm = WorkoutViewModel(
            routineDayName = "Push", routineId = 1L, resumeWorkoutId = null,
            plannedExercises = listOf(PlannedExercise(press, 3, 6, 10, 2f)),
            experienceLevel = ExperienceLevel.CONSISTENT,
            workoutRepository = workouts,
            assessReadiness = AssessReadinessUseCase(FakeRhr(), workouts, readiness, override = demo),
            finishWorkout = FinishWorkoutUseCase(workouts, readiness),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), FakeSwapAi()),
            masterExerciseRepository = library,
            profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(library, FakeRoutines()),
            settingsRepository = FakeSettings(),
            restAlert = FakeRestAlert(),
            restNotifier = NoRestNotifier
        )
        val expected = requireNotNull(demoSignalsFor(DemoScenario.DELOAD)).savedRedStreak + 1
        val reason = requireNotNull(vm.uiState.value.exercises[0].reason)
        assertEquals(ReasonCode.DELOAD, reason.code)
        assertEquals(expected, reason.redStreak)
        val sentence = reasonText(reason, ReadinessCause.None, simplified = false)
        assertTrue(sentence, sentence.contains(streakPillText(expected)))
    }
}
