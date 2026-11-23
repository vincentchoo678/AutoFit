package com.autofit.screenshots

import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.model.RirSource
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.presentation.workout.WorkoutScreen
import com.autofit.presentation.workout.WorkoutViewModel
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Clock

/**
 * Workout: the REAL WorkoutViewModel and WorkoutScreen with the JVM fakes (no database, no network). Readiness is Green from a fake
 * heart-rate snapshot. Only the first exercise card is captured: the screen header shows a live elapsed-time clock.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class WorkoutScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))

    private fun viewModel(level: ExperienceLevel): WorkoutViewModel {
        val workouts = FakeWorkoutRepo().apply {
            performanceLogs[bench.id] = PerformanceLog(bench.name, 80f, 8, 2f, 2f, level)
            previousSets[bench.id] = (1..3).map { PreviousSet(it, 80f, 8, 2f, RirSource.LOGGED) }
        }
        val library = FakeLibrary(listOf(bench))
        val readiness = FakeReadiness()
        return WorkoutViewModel(
            routineDayName = "Push A", routineId = 1L, resumeWorkoutId = null,
            plannedExercises = listOf(PlannedExercise(bench, 3, 6, 10, 2f)),
            experienceLevel = level, workoutRepository = workouts,
            assessReadiness = AssessReadinessUseCase(
                FakeRhr(RhrReadinessSnapshot(61, List(7) { 60 })), workouts, readiness,
                nowMillis = { ScreenshotFixtures.NOW.toEpochMilli() }
            ),
            finishWorkout = FinishWorkoutUseCase(workouts, readiness),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), FakeSwapAi()),
            masterExerciseRepository = library, profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(library, FakeRoutines()),
            settingsRepository = FakeSettings(), restAlert = FakeRestAlert(),
            clock = Clock.fixed(ScreenshotFixtures.NOW, ScreenshotFixtures.ZONE)
        )
    }

    private fun workout(name: String, level: ExperienceLevel, expand: Boolean = false) {
        val vm = viewModel(level)
        render { WorkoutScreen(vm, onWorkoutComplete = {}, onLeave = {}) }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag(TestTags.workoutExCallout(1)).fetchSemanticsNodes().isNotEmpty() }
        if (expand) compose.onNodeWithTag(TestTags.workoutExCallout(1)).performClick()
        capture("workout_$name", compose.onNodeWithTag(TestTags.workoutEx(1)))
    }

    @Test fun reasonLine() = workout("reason", ExperienceLevel.CONSISTENT)
    @Test fun basedOnExpanded() = workout("based_on", ExperienceLevel.CONSISTENT, expand = true)
    @Test fun beginner() = workout("beginner", ExperienceLevel.SOME)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}
