package com.autofit.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.Assessment
import com.autofit.domain.workout.BestSet
import com.autofit.domain.workout.ExerciseSessionSummary
import com.autofit.domain.workout.TemplateChange
import com.autofit.domain.workout.TemplateUpdate
import com.autofit.domain.workout.WarmupStep
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.presentation.importing.CustomDraft
import com.autofit.presentation.importing.ExerciseDecision
import com.autofit.presentation.importing.ImportActions
import com.autofit.presentation.importing.ImportContent
import com.autofit.presentation.importing.ImportPreview
import com.autofit.presentation.importing.ImportStage
import com.autofit.presentation.importing.ImportUiState
import com.autofit.presentation.importing.ReviewItem
import com.autofit.presentation.readiness.ReadinessContent
import com.autofit.presentation.readiness.ReadinessUiState
import com.autofit.presentation.summary.rememberCompletionClock
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.ActiveExerciseUiState
import com.autofit.presentation.workout.FinishWorkoutSheet
import com.autofit.presentation.workout.FlexCardUiState
import com.autofit.presentation.workout.RemoveExerciseDialog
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

    // ---------------------------------------------------------------- Beginner effort (simplified mode)

    @Test fun workout_advanced_showsTheRirColumn_andTheRirTargetLine() {
        compose.setContent { AutoFitTheme { WorkoutBody(state(exercise(warmups = false)), nowMillis = 1_000L, actions = WorkoutActions()) } }
        compose.onNodeWithText("RIR").assertIsDisplayed()
        compose.onNodeWithText("2 sets of 6-10 reps at RIR 2.0").assertIsDisplayed()
    }

    @Test fun workout_simplified_hasNoRirAnywhere_andTheTargetLineIsSetsAndReps() {
        compose.setContent {
            AutoFitTheme { WorkoutBody(state(exercise(warmups = true)).copy(simplified = true), nowMillis = 1_000L, actions = WorkoutActions()) }
        }
        compose.onAllNodesWithText("RIR", substring = true).assertCountEquals(0)
        compose.onNodeWithText("2 sets of 6-10 reps").assertIsDisplayed()
        compose.onNodeWithText("Reps").assertIsDisplayed()
        compose.onAllNodesWithText("How did that feel?").assertCountEquals(0) // nothing ticked yet
    }

    private fun ticked(ex: ActiveExerciseUiState) = ex.copy(rows = ex.rows.map { it.copy(isDone = true) })

    @Test fun workout_simplified_afterTheLastSet_showsTheEffortRow_andATapIsReported() {
        var tapped: com.autofit.domain.model.EffortTap? = null
        compose.setContent {
            AutoFitTheme {
                WorkoutBody(
                    state(ticked(exercise(warmups = false))).copy(simplified = true), nowMillis = 1_000L,
                    actions = WorkoutActions(onEffortTap = { _, tap -> tapped = tap })
                )
            }
        }
        compose.onNodeWithText("How did that feel?").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Easy").assertIsDisplayed()
        compose.onNodeWithText("Hard").assertIsDisplayed()
        compose.onNodeWithText("Good").performScrollTo().performClick()
        org.junit.Assert.assertEquals(com.autofit.domain.model.EffortTap.GOOD, tapped)
    }

    @Test fun workout_simplified_aTappedAnswerFoldsIntoAChip_thatCanBeChanged() {
        compose.setContent {
            AutoFitTheme {
                WorkoutBody(
                    state(ticked(exercise(warmups = false)).copy(effortTap = com.autofit.domain.model.EffortTap.GOOD)).copy(simplified = true),
                    nowMillis = 1_000L, actions = WorkoutActions()
                )
            }
        }
        compose.onNodeWithText("Felt Good, change").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("How did that feel?").performScrollTo().assertIsDisplayed() // reopened
    }

    @Test fun workout_simplified_noEffortRowWhileSetsAreStillOpen_andNeverInAdvancedMode() {
        compose.setContent {
            AutoFitTheme {
                WorkoutBody(
                    state(exercise(warmups = false).let { it.copy(rows = it.rows.mapIndexed { i, r -> r.copy(isDone = i == 0) }) }).copy(simplified = true),
                    nowMillis = 1_000L, actions = WorkoutActions()
                )
            }
        }
        compose.onAllNodesWithText("How did that feel?").assertCountEquals(0)
    }

    @Test fun workout_advanced_neverShowsTheEffortRow() {
        compose.setContent { AutoFitTheme { WorkoutBody(state(ticked(exercise(warmups = false))), nowMillis = 1_000L, actions = WorkoutActions()) } }
        compose.onAllNodesWithText("How did that feel?").assertCountEquals(0)
    }

    private fun ratedSummary(rated: Int) = WorkoutSessionSummary(
        workoutId = 1, routineDayName = "Push A", completedAtMillis = 0L, durationSeconds = 3_120,
        totalSets = 14, totalVolumeKg = 2_340f,
        exercises = listOf(ExerciseSessionSummary("Barbell Bench Press", 4, BestSet(84f, 8), 2_000f)),
        effort = null, ratedExercises = rated, strengthExercises = 6,
        mostlyEffort = if (rated > 0) com.autofit.domain.model.EffortTap.GOOD else null
    )

    private fun showSummary(summary: WorkoutSessionSummary, simplified: Boolean) {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(com.autofit.presentation.common.LocalSimplifiedMode provides simplified) {
                AutoFitTheme { SummaryContent(summary, onDone = {}, clock = rememberCompletionClock(animate = false, onStarted = {})) }
            }
        }
    }

    @Test fun summary_simplified_showsHowManyExercisesWereRated_withoutRir() {
        showSummary(ratedSummary(4), simplified = true)
        compose.onNodeWithText("You rated 4 of 6 exercises (mostly Good)").assertIsDisplayed()
        compose.onAllNodesWithText("RIR", substring = true).assertCountEquals(0)
    }

    @Test fun summary_simplified_hidesTheCaptionWhenNothingWasRated() {
        showSummary(ratedSummary(0), simplified = true)
        compose.onAllNodesWithText("You rated", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("RIR", substring = true).assertCountEquals(0)
    }

    @Test fun summary_advanced_keepsTheRirFigures() {
        showSummary(ratedSummary(0), simplified = false)
        compose.onNodeWithText("Average RIR").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Edit workout

    private fun editState(saveEnabled: Boolean = true, simplified: Boolean = false) =
        state(ticked(exercise(warmups = false))).copy(
            editMode = true, editSubtitle = "Push A, 14 Nov 2026", editTimesText = "14 Nov 2026, 18:05 - 19:05, 1 h",
            saveEnabled = saveEnabled, simplified = simplified
        )

    @Test fun editMode_showsTheEditChrome_andNoLiveOnlyParts() {
        compose.setContent { AutoFitTheme { WorkoutBody(editState(), nowMillis = 1_000L, actions = WorkoutActions()) } }
        compose.onNodeWithText("Edit workout").assertIsDisplayed()
        compose.onNodeWithText("Push A, 14 Nov 2026").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Date and time").assertIsDisplayed()
        // The same set rows as a live session (RIR column included for an advanced user) ...
        compose.onNodeWithText("RIR").assertIsDisplayed()
        // ... and none of the live-only parts.
        compose.onAllNodesWithText("Finish workout").assertCountEquals(0)
        compose.onAllNodesWithText("Cancel workout").assertCountEquals(0)
        compose.onAllNodesWithText("Finish").assertCountEquals(0)
        compose.onAllNodesWithText("Plates").assertCountEquals(0)
        compose.onAllNodesWithText("Green, increase load").assertCountEquals(0)
        compose.onAllNodesWithText("sets of 6-10", substring = true).assertCountEquals(0) // no target line
        compose.onAllNodesWithText("Add set (", substring = true).assertCountEquals(0) // no "(2:00)" rest label
        compose.onNodeWithText("+ Add set").performScrollTo().assertIsDisplayed()
    }

    @Test fun editMode_saveAndDateAndTime_reportTheirTaps() {
        var saved = false
        var times = false
        compose.setContent {
            AutoFitTheme { WorkoutBody(editState(), nowMillis = 1_000L, actions = WorkoutActions(onSave = { saved = true }, onEditTimes = { times = true })) }
        }
        compose.onNodeWithText("Date and time").performClick()
        compose.onNodeWithText("Save").performClick()
        org.junit.Assert.assertTrue(times && saved)
    }

    @Test fun editMode_withNothingTicked_disablesSave_andExplainsWhy() {
        compose.setContent {
            AutoFitTheme { WorkoutBody(editState(saveEnabled = false), nowMillis = 1_000L, actions = WorkoutActions()) }
        }
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("A workout needs at least one set. To remove it, delete the workout.").performScrollTo().assertIsDisplayed()
    }

    @Test fun editMode_beginnerLayout_hasNoRir_andKeepsTheEffortRow() {
        compose.setContent { AutoFitTheme { WorkoutBody(editState(simplified = true), nowMillis = 1_000L, actions = WorkoutActions()) } }
        compose.onAllNodesWithText("RIR", substring = true).assertCountEquals(0)
        compose.onNodeWithText("How did that feel?").performScrollTo().assertIsDisplayed() // editable in the beginner layout
    }

    @Test fun workoutDetail_menu_hasEditWorkout_aboveEditDateAndTime() {
        var edited = false
        val workout = com.autofit.domain.history.CompletedWorkout(
            id = 1, dayName = "Push A", startedAt = java.time.Instant.parse("2026-11-10T10:00:00Z"),
            finishedAt = java.time.Instant.parse("2026-11-10T11:00:00Z"), durationMinutes = 60,
            exercises = listOf(
                com.autofit.domain.history.CompletedExercise(1, "Barbell Bench Press", false, listOf(com.autofit.domain.history.LoggedSet(1, 80f, 8, 2f)))
            )
        )
        compose.setContent {
            AutoFitTheme {
                com.autofit.presentation.history.WorkoutDetailContent(
                    workout, emptySet(), java.time.ZoneId.of("UTC"), onBack = {}, onOpenExercise = {}, onDelete = {}, onSaveTimes = {},
                    onEdit = { edited = true }
                )
            }
        }
        compose.onNodeWithContentDescription("Workout options").performClick()
        compose.onNodeWithText("Edit date and time").assertIsDisplayed()
        compose.onNodeWithText("Edit workout").assertIsDisplayed().performClick()
        org.junit.Assert.assertTrue(edited)
    }

    // ---------------------------------------------------------------- Gentle reminders

    private fun reminder(n: Int) = com.autofit.domain.routine.Reminder(com.autofit.domain.routine.ReminderKind.LOW_VOLUME, "Reminder number $n.")

    @Test fun reminders_areCollapsedByDefault_andOpenWithAtMostThreeLines() {
        compose.setContent { AutoFitTheme { com.autofit.presentation.routine.GentleRemindersCard((1..5).map(::reminder)) } }
        compose.onNodeWithText("A few gentle reminders").assertIsDisplayed()
        compose.onNodeWithText("5").assertIsDisplayed() // the count, while collapsed
        compose.onAllNodesWithText("Reminder number", substring = true, useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("A few gentle reminders").performClick()
        compose.onAllNodesWithText("Reminder number", substring = true, useUnmergedTree = true).assertCountEquals(3) // max 3 lines
        compose.onNodeWithText("Hide").assertIsDisplayed()
    }

    @Test fun reminders_showNothingAtAll_whenEveryTargetIsMet() {
        compose.setContent { AutoFitTheme { com.autofit.presentation.routine.GentleRemindersCard(emptyList()) } }
        compose.onAllNodesWithText("A few gentle reminders").assertCountEquals(0)
    }

    // ---------------------------------------------------------------- Workout flex

    @Test fun removeExerciseDialog_rendersItsTextAndButtons() {
        compose.setContent {
            AutoFitTheme { RemoveExerciseDialog(name = "Barbell Bench Press", loggedCount = 2, isCardio = false, onConfirm = {}, onDismiss = {}) }
        }
        compose.onNodeWithText("Remove Barbell Bench Press?").assertIsDisplayed()
        compose.onNodeWithText("Its 2 logged sets will be discarded.").assertIsDisplayed()
        compose.onNodeWithText("Remove").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test fun workout_withNoExercises_showsTheEmptyMessage_andFinishIsDisabled() {
        compose.setContent {
            AutoFitTheme {
                WorkoutBody(
                    WorkoutUiState(isLoading = false, routineDayName = "Push A", readinessLevel = ReadinessLevel.GREEN),
                    nowMillis = 1_000L, actions = WorkoutActions()
                )
            }
        }
        compose.onNodeWithText("No exercises. Add exercises to continue.").assertIsDisplayed()
        compose.onNodeWithText("Finish workout").performScrollTo().assertIsNotEnabled()
    }

    private val flexSummary = WorkoutSessionSummary(
        workoutId = 1, routineDayName = "Push A", completedAtMillis = 0L, durationSeconds = 3_120,
        totalSets = 4, totalVolumeKg = 640f,
        exercises = listOf(ExerciseSessionSummary("Barbell Bench Press", 4, BestSet(80f, 8), 640f)),
        effort = null
    )

    @Test fun summary_showsTheChangedWorkoutCard_withBothButtons() {
        val card = FlexCardUiState(
            listOf(
                TemplateChange.Removed("Cable Fly"),
                TemplateChange.Added("Dumbbell Curl"),
                TemplateChange.Swapped("Barbell Row", "Seated Row")
            ),
            TemplateUpdate.Ready(GeneratedRoutine("R", emptyList()))
        )
        compose.setContent {
            AutoFitTheme {
                val clock = rememberCompletionClock(animate = false, onStarted = {})
                SummaryContent(flexSummary, onDone = {}, clock = clock, flexCard = card)
            }
        }
        compose.onNodeWithText("You changed today's workout").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Removed: Cable Fly").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Added: Dumbbell Curl").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Swapped: Barbell Row -> Seated Row").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Update routine").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Keep original").performScrollTo().assertIsEnabled()
    }

    @Test fun summaryCard_whenBlocked_showsTheReason_andOnlyKeepOriginalIsEnabled() {
        val card = FlexCardUiState(
            listOf(TemplateChange.Removed("Barbell Bench Press")),
            TemplateUpdate.Blocked("A day needs at least one strength exercise.")
        )
        var kept = false
        compose.setContent {
            AutoFitTheme {
                val clock = rememberCompletionClock(animate = false, onStarted = {})
                SummaryContent(flexSummary, onDone = {}, clock = clock, flexCard = card, onKeepOriginal = { kept = true })
            }
        }
        compose.onNodeWithText("A day needs at least one strength exercise.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Update routine").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Keep original").performScrollTo().assertIsEnabled().performClick()
        assert(kept)
    }

    // ---------------------------------------------------------------- Strong import

    private val importPreview = ImportPreview(
        workouts = 462, firstStartMillis = 1_713_000_000_000L, lastStartMillis = 1_794_000_000_000L, sets = 6151,
        warmupsSkipped = 900, dropsSkipped = 12, cardioRows = 8, duplicates = 0, invalidRows = 0, exercisesMatched = 61, exercisesToReview = 1
    )

    private val reviewItem = ReviewItem(
        key = "farmer's walk (dumbbell)", name = "Farmer's Walk (Dumbbell)", setCount = 14,
        inferred = CustomDraft("Legs", setOf(com.autofit.domain.model.Equipment.DUMBBELLS), isCompound = false, isCardio = false), assisted = false
    )

    @Test fun import_previewShowsTheCounts_andApplyWaitsForTheReviewDecision() {
        var decision by mutableStateOf<ExerciseDecision?>(null)
        compose.setContent {
            AutoFitTheme {
                ImportContent(
                    state = ImportUiState(
                        stage = ImportStage.PREVIEW, fileName = "strong_workouts.csv", preview = importPreview, review = listOf(reviewItem),
                        decisions = decision?.let { mapOf(reviewItem.key to it) } ?: emptyMap()
                    ),
                    zone = java.time.ZoneId.of("UTC"),
                    actions = ImportActions(onDecision = { _, d -> decision = d })
                )
            }
        }
        compose.onNodeWithText("Exercises: 61 matched, 1 need a decision").assertIsDisplayed()
        compose.onNodeWithText("Skipped: 900 warm-ups, 12 drop sets").assertIsDisplayed()
        compose.onNodeWithText("Farmer's Walk (Dumbbell)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Apply").assertIsNotEnabled()
        compose.onNodeWithText("Skip").performScrollTo().performClick()
        compose.onNodeWithText("Apply").assertIsEnabled()
    }

    @Test fun import_preview_withManyReviewItems_showsApplyWithoutScrolling() {
        val items = (1..30).map { reviewItem.copy(key = "exercise $it", name = "Exercise $it") }
        compose.setContent {
            AutoFitTheme {
                ImportContent(
                    ImportUiState(stage = ImportStage.PREVIEW, fileName = "s.csv", preview = importPreview, review = items),
                    java.time.ZoneId.of("UTC"), ImportActions()
                )
            }
        }
        compose.onNodeWithText("Apply").assertIsDisplayed() // no performScrollTo: the bar is pinned
    }

    @Test fun import_review_showsTheTwoBulkButtons_andHowManyNamesTheyApplyTo() {
        compose.setContent {
            AutoFitTheme {
                ImportContent(
                    ImportUiState(stage = ImportStage.PREVIEW, fileName = "s.csv", preview = importPreview, review = listOf(reviewItem)),
                    java.time.ZoneId.of("UTC"), ImportActions()
                )
            }
        }
        compose.onNodeWithText("Create all as custom").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Skip all").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Applies to 1 names without a decision.").performScrollTo().assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Exercise progress

    private fun progressSessions(count: Int) = (0 until count).map { i ->
        com.autofit.domain.history.ExerciseSession(
            i + 1L, java.time.Instant.parse("2026-11-10T10:00:00Z").minusSeconds((count - 1 - i) * 86_400L),
            com.autofit.domain.history.CompletedExercise(
                1, "Smith Machine Squat", false, listOf(com.autofit.domain.history.LoggedSet(1, 60f + i, 8, 2f))
            )
        )
    }

    private fun showProgress(count: Int) = showProgress(progressSessions(count))

    /** [widthDp] and [fontScale] reproduce a narrow phone and the large-text setting. */
    private fun showProgress(sessions: List<com.autofit.domain.history.ExerciseSession>, widthDp: Int? = null, fontScale: Float = 1f) {
        val zone = java.time.ZoneId.of("UTC")
        compose.setContent {
            val base = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, fontScale)
            ) {
                AutoFitTheme {
                    androidx.compose.foundation.layout.Box(
                        if (widthDp != null) androidx.compose.ui.Modifier.width(widthDp.dp) else androidx.compose.ui.Modifier
                    ) {
                        com.autofit.presentation.history.ExerciseProgressContent(
                            com.autofit.presentation.history.progressUiState(
                                MasterExercise(1, "Smith Machine Squat", "Legs", "Machine", true, emptySet()), sessions,
                                com.autofit.presentation.history.exercisePrs(sessions),
                                com.autofit.domain.history.ProgressRange.DEFAULT, null, LocalDate.of(2026, 11, 10), zone
                            ),
                            zone, {}
                        )
                    }
                }
            }
        }
    }

    /** One line, and not wider than its box (the value shrinks instead of wrapping or clipping). */
    private fun assertStatFitsOneLine(text: String) {
        compose.waitForIdle()
        val node = compose.onNodeWithText(text).assertIsDisplayed().fetchSemanticsNode()
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        org.junit.Assert.assertEquals("'$text' wrapped", 1, layout.lineCount)
        org.junit.Assert.assertFalse("'$text' overflows its width", layout.didOverflowWidth)
    }

    // Worst case for the stats row: the widest Best value, a negative Change.
    private fun statsSessions() = listOf(
        com.autofit.domain.history.ExerciseSession(
            1, java.time.Instant.parse("2026-10-01T10:00:00Z"),
            com.autofit.domain.history.CompletedExercise(1, "Smith Machine Squat", false, listOf(com.autofit.domain.history.LoggedSet(1, 158.1f, 8, 2f)))
        ),
        com.autofit.domain.history.ExerciseSession(
            2, java.time.Instant.parse("2026-11-05T10:00:00Z"),
            com.autofit.domain.history.CompletedExercise(1, "Smith Machine Squat", false, listOf(com.autofit.domain.history.LoggedSet(1, 150.5f, 8, 2f)))
        )
    )

    @Test fun progress_statsNeverWrap_on360dp_atFontScale1() {
        showProgress(statsSessions(), widthDp = 360, fontScale = 1f)
        compose.onNodeWithText("Best e1RM").assertIsDisplayed()
        assertStatFitsOneLine("200.26 kg")
        assertStatFitsOneLine("2")
        assertStatFitsOneLine("-4.8%")
        compose.onNodeWithText("1 Oct - 5 Nov").assertIsDisplayed() // no year inside one calendar year under 12 months
    }

    @Test fun progress_statsNeverWrap_on360dp_atFontScale1_3() {
        showProgress(statsSessions(), widthDp = 360, fontScale = 1.3f)
        assertStatFitsOneLine("200.26 kg")
        assertStatFitsOneLine("2")
        assertStatFitsOneLine("-4.8%")
    }

    @Test fun progress_withNoSessions_showsAMessageInsteadOfAChart() {
        showProgress(0)
        compose.onNodeWithText("Log this exercise to see a trend.").assertIsDisplayed()
        compose.onNodeWithText("3M").assertIsDisplayed()
    }

    @Test fun progress_withOneSession_showsTheStatsAndNoChange() {
        showProgress(1)
        compose.onNodeWithText("Best e1RM").assertIsDisplayed()
        compose.onNodeWithText("Not enough sessions in this range").assertIsDisplayed()
    }

    @Test fun progress_with128Sessions_rendersTheRangeChips_andTheFullSessionList() {
        showProgress(128)
        listOf("1M", "3M", "6M", "1Y", "All", "Custom").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("All sessions").performScrollTo().assertIsDisplayed()
    }

    // ---------------------------------------------------------------- Profile v2

    private fun showProfile(state: com.autofit.presentation.profile.ProfileUiState) {
        compose.setContent {
            AutoFitTheme {
                com.autofit.presentation.profile.ProfileContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
    }

    @Test fun profile_showsFourExperienceCards_withTheirDescriptions() {
        showProfile(com.autofit.presentation.profile.ProfileUiState(isLoaded = true))
        com.autofit.domain.model.ExperienceLevel.entries.forEach { level ->
            compose.onNodeWithText(level.label).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(level.description).performScrollTo().assertIsDisplayed()
        }
    }

    @Test fun profile_showsTheThreeDailyActivityCards_andTheGenderChips() {
        showProfile(com.autofit.presentation.profile.ProfileUiState(isLoaded = true))
        com.autofit.domain.model.DailyActivity.entries.forEach { compose.onNodeWithText(it.label).performScrollTo().assertIsDisplayed() }
        com.autofit.domain.model.Gender.entries.forEach { compose.onNodeWithText(it.label).performScrollTo().assertIsDisplayed() }
    }

    @Test fun profile_newWithSixDays_showsTheGentleSuggestion_butFourDaysDoesNot() {
        showProfile(com.autofit.presentation.profile.ProfileUiState(isLoaded = true, experienceLevel = com.autofit.domain.model.ExperienceLevel.NEW, daysPerWeek = 6))
        compose.onNodeWithText("Most people new to training stick with 3-4 days a week.").performScrollTo().assertIsDisplayed()
    }

    @Test fun profile_fourDaysForANewLifter_showsNoSuggestion() {
        showProfile(com.autofit.presentation.profile.ProfileUiState(isLoaded = true, experienceLevel = com.autofit.domain.model.ExperienceLevel.NEW, daysPerWeek = 4))
        compose.onAllNodesWithText("Most people new to training stick with 3-4 days a week.").assertCountEquals(0)
    }

    @Test fun profile_age15_showsTheMessage() {
        showProfile(com.autofit.presentation.profile.ProfileUiState(isLoaded = true, ageText = "15", ageError = com.autofit.domain.model.AGE_RANGE_MESSAGE))
        compose.onNodeWithText("AutoFit is designed for ages 16 to 90.").performScrollTo().assertIsDisplayed()
    }

    @Test fun today_profileQuestionCard_saveWaitsForBothAnswers() {
        var saved: Pair<Int?, com.autofit.domain.model.DailyActivity?>? = null
        compose.setContent {
            AutoFitTheme {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    com.autofit.presentation.today.ProfileQuestionCard(missingAge = true, missingActivity = true, onSave = { a, d -> saved = a to d })
                }
            }
        }
        compose.onNodeWithText("One new question: how active is your day?").assertIsDisplayed()
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("27")
        compose.onNodeWithText("Save").performScrollTo().assertIsNotEnabled() // still needs the activity
        compose.onNodeWithText(com.autofit.domain.model.DailyActivity.ON_FEET.label).performScrollTo().performClick()
        compose.onNodeWithText("Save").performScrollTo().assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(27 to com.autofit.domain.model.DailyActivity.ON_FEET, saved)
    }

    @Test fun today_profileQuestionCard_onlyAsksForWhatIsMissing() {
        compose.setContent {
            AutoFitTheme { com.autofit.presentation.today.ProfileQuestionCard(missingAge = false, missingActivity = true, onSave = { _, _ -> }) }
        }
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).assertCountEquals(0) // no age field
        compose.onNodeWithText(com.autofit.domain.model.DailyActivity.PHYSICAL.label).assertIsDisplayed()
    }

    @Test fun import_firstStepShowsChooseFile_andTheStrongCaption() {
        compose.setContent { AutoFitTheme { ImportContent(ImportUiState(), java.time.ZoneId.of("UTC"), ImportActions()) } }
        compose.onNodeWithText("Choose file").assertIsDisplayed()
        compose.onNodeWithText("Supports CSV exports from the Strong app.").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- ui-polish-2

    private val polishProfile = com.autofit.domain.model.UserProfile(
        com.autofit.domain.model.ExperienceLevel.CONSISTENT, com.autofit.domain.model.TrainingGoal.HYPERTROPHY, 4,
        com.autofit.domain.model.TrainingLocation.GYM, emptySet()
    )

    private fun savedRoutine(id: Long, active: Boolean) = com.autofit.domain.routine.SavedRoutine(
        id, GeneratedRoutine("Routine number $id", listOf(com.autofit.domain.model.RoutineDay("Day A", listOf(
            com.autofit.domain.model.RoutineExercise("Back Squat", 3, 6, 10, 2f)
        )))),
        com.autofit.domain.routine.RoutineSource.CUSTOM, 1_730_000_000_000L, active
    )

    private fun showRoutines(others: Int) {
        val routines = listOf(savedRoutine(1, true)) + (2L..(others + 1L)).map { savedRoutine(it, false) }
        compose.setContent {
            AutoFitTheme {
                com.autofit.presentation.routine.RoutineHomeContent(
                    com.autofit.presentation.routine.RoutineUiState(hasLoadedSavedRoutine = true, routines = routines),
                    polishProfile, com.autofit.presentation.routine.RoutineTabActions()
                )
            }
        }
    }

    // ---------------------------------------------------------------- routine-folders (replaces "Other routines (n)")

    private fun folderedRoutine(id: Long, active: Boolean, folderId: Long?) = savedRoutine(id, active).copy(folderId = folderId)

    /** Routine 1 is active and unfiled; routines 2..4 are in the folder "Upper Lower". The collapse tap updates the state. */
    private fun showFolderedRoutines() {
        compose.setContent {
            var state by remember {
                mutableStateOf(
                    com.autofit.presentation.routine.RoutineUiState(
                        hasLoadedSavedRoutine = true,
                        routines = listOf(folderedRoutine(1, true, null)) + (2L..4L).map { folderedRoutine(it, false, 10L) },
                        folders = listOf(com.autofit.domain.routine.RoutineFolder(10L, "Upper Lower", 0, collapsed = false))
                    )
                )
            }
            AutoFitTheme {
                com.autofit.presentation.routine.RoutineHomeContent(
                    state, polishProfile,
                    com.autofit.presentation.routine.RoutineTabActions(
                        onToggleFolder = { id -> state = state.copy(folders = state.folders.map { if (it.id == id) it.copy(collapsed = !it.collapsed) else it }) }
                    )
                )
            }
        }
    }

    @Test fun routineFolder_withThreeRoutines_showsItsCount_andThreeCards() {
        showFolderedRoutines()
        compose.onNodeWithText("Your routines").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Upper Lower (3)").performScrollTo().assertIsDisplayed()
        (2..4).forEach { compose.onNodeWithText("Routine number $it").performScrollTo().assertIsDisplayed() }
        compose.onNodeWithText("My routines (1)").performScrollTo().assertIsDisplayed() // the active, unfiled routine
    }

    @Test fun routineFolder_collapsesToOneLine_onTap_andOpensAgain() {
        showFolderedRoutines()
        compose.onNodeWithText("Upper Lower (3)").performScrollTo().performClick()
        compose.onNodeWithText("Upper Lower (3)").assertIsDisplayed() // the header stays
        (2..4).forEach { compose.onNodeWithText("Routine number $it").assertDoesNotExist() }
        compose.onNodeWithText("Upper Lower (3)").performClick()
        (2..4).forEach { compose.onNodeWithText("Routine number $it").performScrollTo().assertIsDisplayed() }
    }

    @Test fun routineFolder_menu_showsTheFourItems() {
        showFolderedRoutines()
        compose.onNodeWithContentDescription("Folder options").performScrollTo().performClick()
        compose.onNodeWithText("Collapse folder").assertIsDisplayed()
        compose.onNodeWithText("Add routine").assertIsDisplayed()
        compose.onNodeWithText("Rename").assertIsDisplayed()
        compose.onNodeWithText("Delete").assertIsDisplayed()
    }

    @Test fun routineCard_menu_hasMoveToFolder() {
        showFolderedRoutines()
        // The first card menu on screen belongs to the header routine; the card menus are the "Routine options" after it.
        compose.onAllNodesWithContentDescription("Routine options")[1].performScrollTo().performClick()
        compose.onNodeWithText("Move to folder...").assertIsDisplayed()
    }

    @Test fun routines_withoutFolders_listEverythingUnderMyRoutines() {
        showRoutines(others = 5)
        compose.onNodeWithText("My routines (6)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("New folder", useUnmergedTree = true).assertDoesNotExist() // an icon, found by description below
        compose.onNodeWithContentDescription("New folder").performScrollTo().assertIsDisplayed()
    }

    @Test fun routines_newRoutine_isUnderStartAnEmptyWorkout() {
        showRoutines(others = 5)
        compose.onNodeWithText("Start an empty workout").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("+ New routine").performScrollTo().assertIsDisplayed()
    }

    @Test fun routines_screenShowsNoGentleRemindersCard() {
        showRoutines(others = 0)
        compose.onAllNodesWithText("A few gentle reminders").assertCountEquals(0)
    }

    @Test fun dayPreviewSheet_withEightExercises_showsStartWorkoutWithoutScrolling() {
        val day = com.autofit.domain.model.RoutineDay(
            "Legs A", (1..8).map { com.autofit.domain.model.RoutineExercise("Exercise $it", 3, 6, 10, 2f) }
        )
        compose.setContent {
            AutoFitTheme {
                com.autofit.presentation.routine.DayPreviewSheet(day, "Last done: Yesterday", emptyMap(), onDismiss = {}, onStart = {})
            }
        }
        compose.onNodeWithText("Start workout").assertIsDisplayed() // no performScrollTo: it must be pinned in view
    }

    // ---------------------------------------------------------------- history-routine

    private val historyPicks = listOf(
        com.autofit.domain.routine.HistoryPick("Upper", 6, 1_731_000_000_000L),
        com.autofit.domain.routine.HistoryPick("Lower", 5, 1_730_900_000_000L),
        com.autofit.domain.routine.HistoryPick("Afternoon Workout", 1, 1_730_000_000_000L)
    )

    /** The whole pick screen with a real (stateful) tick list, so taps on the cards change the badges. */
    private fun showPickScreen(initialTicked: List<String> = emptyList()) {
        compose.setContent {
            var ticked by remember { mutableStateOf(initialTicked) }
            AutoFitTheme {
                com.autofit.presentation.routine.HistoryRoutinePickScreenContent(
                    com.autofit.presentation.routine.HistoryPickUiState(isLoading = false, picks = historyPicks, ticked = ticked),
                    onBack = {},
                    onToggle = { name -> ticked = if (name in ticked) ticked - name else ticked + name },
                    onBuild = {},
                    zone = java.time.ZoneId.of("UTC")
                )
            }
        }
    }

    private fun stateDescriptionIs(text: String) =
        androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, text)

    @Test fun historyPick_showsTheNamesWithTheirCounts() {
        showPickScreen()
        compose.onNodeWithText("Upper").assertIsDisplayed()
        compose.onNodeWithText("Lower").assertIsDisplayed()
        compose.onNodeWithText("Afternoon Workout").assertIsDisplayed() // a generic name is listed like any other
        compose.onNodeWithText("6 times · last", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1 time · last", substring = true).assertIsDisplayed()
    }

    @Test fun historyPick_hasOneTitle_andNoSecondRoutineTitle() {
        showPickScreen()
        compose.onAllNodesWithText("Build from your history").assertCountEquals(1)
        compose.onAllNodesWithText("Routine").assertCountEquals(0)
        compose.onNodeWithText("Pick the workouts to turn into days, in the order you train them.").assertIsDisplayed()
    }

    @Test fun historyPick_showsTheHintUnderTheList() {
        showPickScreen()
        compose.onNodeWithText("Days follow the order you tick. You can rename and reorder them in the editor next.").assertIsDisplayed()
    }

    @Test fun historyPick_withNothingTicked_buildSaysPickAtLeastTwo_andIsDisabled() {
        showPickScreen()
        compose.onNodeWithText("Pick at least 2 workouts").assertIsNotEnabled()
    }

    @Test fun historyPick_withOneTick_buildStillSaysPickAtLeastTwo() {
        showPickScreen(listOf("Upper"))
        compose.onNodeWithText("Pick at least 2 workouts").assertIsNotEnabled()
    }

    @Test fun historyPick_tappingTwoCards_showsBadges1And2_andEnablesBuild_andUntappingRenumbers() {
        showPickScreen()
        compose.onNodeWithText("Upper").performClick()
        compose.onNodeWithText("Lower").performClick()
        compose.onNodeWithText("Build routine (2 days)").assertIsEnabled()
        compose.onNode(hasContentDescription("Upper, 6 times, last", substring = true)).assert(stateDescriptionIs("selected, day 1"))
        compose.onNode(hasContentDescription("Lower, 5 times, last", substring = true)).assert(stateDescriptionIs("selected, day 2"))
        compose.onNodeWithText("1").assertIsDisplayed()
        compose.onNodeWithText("2").assertIsDisplayed()

        compose.onNodeWithText("Upper").performClick() // untap: Lower becomes day 1
        compose.onNode(hasContentDescription("Lower, 5 times, last", substring = true)).assert(stateDescriptionIs("selected, day 1"))
        compose.onNode(hasContentDescription("Upper, 6 times, last", substring = true)).assert(stateDescriptionIs("not selected"))
        compose.onAllNodesWithText("2").assertCountEquals(0)
        compose.onNodeWithText("Pick at least 2 workouts").assertIsNotEnabled()
    }

    @Test fun historyPick_withTwoTicks_buildIsEnabled_andTheBadgesShowTheOrder() {
        showPickScreen(listOf("Lower", "Upper"))
        compose.onNodeWithText("Build routine (2 days)").assertIsEnabled()
        compose.onNodeWithText("1").assertIsDisplayed() // Lower was ticked first
        compose.onNodeWithText("2").assertIsDisplayed()
    }

    @Test fun newRoutineSheet_showsFromMyHistory_onlyWhenAvailable() {
        compose.setContent {
            AutoFitTheme { com.autofit.presentation.routine.NewRoutineOptions("My routine", {}, {}, {}, onFromHistory = {}) }
        }
        compose.onNodeWithText("From my history").assertIsDisplayed()
    }

    @Test fun newRoutineSheet_hidesFromMyHistory_whenThereIsNoRecentWorkout() {
        compose.setContent { AutoFitTheme { com.autofit.presentation.routine.NewRoutineOptions("My routine", {}, {}, {}) } }
        compose.onAllNodesWithText("From my history").assertCountEquals(0)
    }
}
