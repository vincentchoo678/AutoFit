package com.autofit.screenshots

import com.autofit.domain.history.AccuracySummary
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.ProgressRange
import com.autofit.domain.history.detectPersonalRecords
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.history.ExerciseProgressContent
import com.autofit.presentation.history.HistoryContent
import com.autofit.presentation.history.HistoryUiState
import com.autofit.presentation.history.exercisePrs
import com.autofit.presentation.history.progressUiState
import com.autofit.presentation.workout.SummaryContent
import com.autofit.screenshots.ScreenshotFixtures.NOW
import com.autofit.screenshots.ScreenshotFixtures.TODAY
import com.autofit.screenshots.ScreenshotFixtures.ZONE
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Workout summary, History list and the per-exercise Progress chart, from hand-made sessions. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class HistoryScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    @Test fun summary() = snap("summary") {
        SummaryContent(
            summary = WorkoutSessionSummary(
                workoutId = 1, routineDayName = "Push A", completedAtMillis = NOW.toEpochMilli(), durationSeconds = 3_120,
                totalSets = 14, totalVolumeKg = 2_340f,
                exercises = listOf(
                    ExerciseSessionSummary("Barbell Bench Press", 4, BestSet(84f, 8), 2_000f),
                    ExerciseSessionSummary("Overhead Press", 3, BestSet(47.5f, 8), 800f),
                    ExerciseSessionSummary("Push-Up", 3, BestSet(0f, 20), 0f)
                ),
                effort = SessionEffort(2f, 2.1f, 0.1f, ReadinessLevel.GREEN)
            ),
            onDone = {},
            prCount = 1
        )
    }

    private fun workout(id: Long, daysAgo: Long, bench: Float): CompletedWorkout {
        val start = NOW.minusSeconds(daysAgo * 86_400 + 7_200)
        return CompletedWorkout(
            id, "Push A", start, start.plusSeconds(3_000), 50,
            listOf(
                CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, bench, 10, 2f), LoggedSet(2, bench, 8, 2f))),
                CompletedExercise(2, "Push-Up", true, listOf(LoggedSet(1, 0f, 20, 1f)))
            )
        )
    }

    @Test fun historyList() = snap("history_list") {
        val workouts = listOf(workout(4, 1, 105f), workout(3, 4, 102.5f), workout(2, 8, 100f), workout(1, 33, 97.5f))
        HistoryContent(
            HistoryUiState(false, workouts, detectPersonalRecords(workouts.reversed()), AccuracySummary(30, 24, 4, 2)),
            TODAY, ZONE, {}, {}, {}
        )
    }

    @Test fun progressChart() = snap("progress_chart") {
        fun session(id: Long, daysAgo: Long, kg: Float) = ExerciseSession(
            id, NOW.minusSeconds(daysAgo * 86_400),
            CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, kg, 8, 2f), LoggedSet(2, kg, 8, 2f)))
        )
        val sessions = listOf(
            session(1, 60, 90f), session(2, 53, 92.5f), session(3, 46, 92.5f), session(4, 39, 95f),
            session(5, 25, 97.5f), session(6, 18, 100f), session(7, 11, 100f), session(8, 4, 102.5f)
        )
        ExerciseProgressContent(
            progressUiState(
                MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet()), sessions, exercisePrs(sessions),
                ProgressRange.DEFAULT, null, TODAY, ZONE
            ),
            ZONE, {}
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}
