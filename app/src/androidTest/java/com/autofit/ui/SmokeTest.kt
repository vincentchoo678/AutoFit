package com.autofit.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.WarmupStep
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.readiness.ReadinessContent
import com.autofit.presentation.readiness.ReadinessUiState
import com.autofit.presentation.summary.rememberCompletionClock
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.ActiveExerciseUiState
import com.autofit.presentation.workout.FinishWorkoutSheet
import com.autofit.presentation.workout.SetRowUiState
import com.autofit.presentation.workout.SummaryContent
import com.autofit.presentation.workout.WarmupRowUiState
import com.autofit.presentation.workout.WorkoutActions
import com.autofit.presentation.workout.WorkoutBody
import com.autofit.presentation.workout.WorkoutUiState
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** Four smoke tests with fake state: no database, no network, no ViewModel. */
class SmokeTest {

    @get:Rule val compose = createComposeRule()

    // ---------------------------------------------------------------- Readiness

    @Test fun readiness_showsTheFlagHeadline_andABasedOnRow() {
        val assessment = Assessment(
            level = ReadinessLevel.RED, rhrDeviationPct = 6.5f, baselineBpm = 60, todayBpm = 64, rirDelta = -1f,
            lastSessionDate = LocalDate.of(2026, 11, 2), lastSessionName = "Push A",
            consecutiveReds = 1, isDeload = false, reasons = emptyList()
        )
        compose.setContent {
            AutoFitTheme {
                ReadinessContent(
                    state = ReadinessUiState(isLoading = false, assessment = assessment, healthConnectAvailability = HealthConnectAvailability.Available),
                    today = LocalDate.of(2026, 11, 4),
                    onConnectClick = {}, onSkipHealthConnect = {}, onUseHealthConnectAgain = {}, onOpenProfile = {}, onChooseWorkout = {}
                )
            }
        }
        compose.onNodeWithText("Fatigued").assertIsDisplayed()          // the Red flag headline
        compose.onNodeWithText("Based on").performScrollTo().assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Workout

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet())

    private fun exercise(warmups: Boolean) = ActiveExerciseUiState(
        exercise = bench, targetSets = 2, repRangeLow = 6, repRangeHigh = 10, targetRir = 2f,
        recommendedWeightKg = 80f, recommendedReps = 8, isFirstTimeExercise = false, overloadRationale = "Test",
        rows = (1..2).map { SetRowUiState(rowId = it.toLong(), setNumber = it, kgText = "80", repsText = "8", rirText = "2", restSeconds = 120) },
        restSeconds = 120,
        warmups = if (warmups) listOf(
            WarmupRowUiState(100, "W1", WarmupStep(30.0, 8)),
            WarmupRowUiState(101, "W2", WarmupStep(47.5, 5))
        ) else emptyList()
    )

    private fun state(ex: ActiveExerciseUiState) = WorkoutUiState(
        isLoading = false, routineDayName = "Push A", startedAtMillis = 0L, readinessLevel = ReadinessLevel.GREEN, exercises = listOf(ex)
    )

    @Test fun workout_showsFinishWorkoutAtTheBottom_andTappingItOpensTheFinishSheet() {
        compose.setContent {
            AutoFitTheme {
                var showSheet by androidx.compose.runtime.remember { mutableStateOf(false) }
                WorkoutBody(state(exercise(warmups = false)), nowMillis = 1_000L, actions = WorkoutActions(onFinish = { showSheet = true }))
                if (showSheet) FinishWorkoutSheet(unticked = 2, startedAtMillis = 0L, nowMillis = 1_000L, onFinish = {}, onDismiss = {})
            }
        }
        compose.onNodeWithText("Finish workout").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Finish workout?").assertIsDisplayed()   // the sheet title
        compose.onNodeWithText("Time").assertIsDisplayed()
    }

    @Test fun workout_warmupHeaderCollapsesItsRows() {
        compose.setContent {
            AutoFitTheme {
                var open by androidx.compose.runtime.remember { mutableStateOf(true) }
                WorkoutBody(
                    state(exercise(warmups = true).copy(warmupsOpen = open)),
                    nowMillis = 1_000L,
                    actions = WorkoutActions(onToggleWarmupsOpen = { open = !open })
                )
            }
        }
        compose.onNodeWithText("W1").assertIsDisplayed()
        compose.onNodeWithText("Warm-up").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("W1").assertDoesNotExist()   // folded away (AnimatedVisibility removes the rows)
        compose.onNodeWithText("0/2 done, not counted").assertIsDisplayed() // the header stays
        compose.onNodeWithText("Warm-up").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("W1").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Summary (reduced motion)

    @Test fun summary_inReducedMotionMode_showsTheFinalVolumeImmediately() {
        val summary = WorkoutSessionSummary(
            workoutId = 1, routineDayName = "Push A", completedAtMillis = 0L, durationSeconds = 3_120,
            totalSets = 14, totalVolumeKg = 2_340f,
            exercises = listOf(ExerciseSessionSummary("Barbell Bench Press", 4, BestSet(84f, 8), 2_000f)),
            effort = null
        )
        compose.setContent {
            AutoFitTheme {
                // animate = false is what the screen chooses when the system animator scale is 0: the clock starts at the end.
                val clock = rememberCompletionClock(animate = false, onStarted = {})
                SummaryContent(summary, onDone = {}, prCount = 1, clock = clock)
            }
        }
        compose.onNodeWithText("2,340").assertIsDisplayed()      // no count-up from 0
        compose.onNodeWithText("1 new PR").assertIsDisplayed()   // the chip is already there
    }
}
