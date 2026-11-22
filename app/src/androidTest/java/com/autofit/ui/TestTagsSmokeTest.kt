package com.autofit.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.readiness.Assessment
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.today.TodayContent
import com.autofit.presentation.today.TodayUiState
import com.autofit.presentation.today.UpNext
import com.autofit.presentation.workout.ActiveExerciseUiState
import com.autofit.presentation.workout.SetRowUiState
import com.autofit.presentation.workout.WorkoutActions
import com.autofit.presentation.workout.WorkoutBody
import com.autofit.presentation.workout.WorkoutUiState
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The stable ids exist where the spec says (workout-test-tags). Fake state: no database, no network. */
class TestTagsSmokeTest {
    @get:Rule val compose = createComposeRule()

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet())

    @Test fun workout_hasTheSetRowFieldTags_andTheReadinessLine() {
        val exercise = ActiveExerciseUiState(
            exercise = bench, targetSets = 1, repRangeLow = 6, repRangeHigh = 10, targetRir = 2f,
            recommendedWeightKg = 80f, recommendedReps = 8, isFirstTimeExercise = false, overloadRationale = "Test",
            rows = listOf(SetRowUiState(rowId = 1, setNumber = 1, kgText = "80", repsText = "8", rirText = "2", restSeconds = 120)),
            restSeconds = 120
        )
        compose.setContent {
            AutoFitTheme {
                WorkoutBody(
                    WorkoutUiState(
                        isLoading = false, routineDayName = "Push A", startedAtMillis = 0L,
                        readinessLevel = ReadinessLevel.GREEN, exercises = listOf(exercise)
                    ),
                    nowMillis = 1_000L, actions = WorkoutActions()
                )
            }
        }
        compose.onNodeWithTag(TestTags.WORKOUT_READINESS_LINE).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.workoutEx(1)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.setWeight(1, 1)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.setReps(1, 1)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.setRir(1, 1)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.setDone(1, 1)).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.WORKOUT_FINISH).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.WORKOUT_ADD).performScrollTo().assertIsDisplayed()
    }

    @Test fun today_hasTheReadinessHeadline_theUpNextCard_andTheStartButtons() {
        val today = LocalDate.of(2026, 11, 4)
        val state = TodayUiState(
            isLoading = false, today = today,
            assessment = Assessment(ReadinessLevel.GREEN, 1.7f, 60, 61, 0.5f, today.minusDays(2), "Push A", 0, false, emptyList()),
            healthConnect = HealthConnectAvailability.PermissionsNotGranted,
            hasRoutine = true,
            upNext = UpNext(RoutineDay("Pull A", listOf(RoutineExercise("Barbell Row", 4, 6, 10, 2f))), "Barbell Row", 1, 4)
        )
        compose.setContent {
            AutoFitTheme { TodayContent(state, ZoneId.of("UTC"), {}, {}, {}, {}, {}, {}, {}, {}) }
        }
        // The readiness card merges its children into one node, so the headline is only visible in the unmerged tree.
        compose.onNodeWithTag(TestTags.TODAY_READINESS_HEADLINE, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TODAY_READINESS).assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TODAY_UPNEXT).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TODAY_START_UPNEXT).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(TestTags.TODAY_START_EMPTY).performScrollTo().assertIsDisplayed()
    }
}
