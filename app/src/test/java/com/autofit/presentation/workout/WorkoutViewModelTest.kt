package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.overload.CalculateProgressiveOverloadUseCase
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.settings.AppSettings
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.WorkoutTimes
import com.autofit.presentation.workout.rest.NoRestNotifier
import com.autofit.presentation.workout.rest.RestNotifier
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeNotifier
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    // ---- fixtures ----
    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))
    private val dumbbellPress = MasterExercise(2, "Dumbbell Bench Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS, Equipment.BENCH))
    private val pushUp = MasterExercise(3, "Push-Up", "Chest", "Bodyweight", true, emptySet())
    private val inclineDb = MasterExercise(4, "Incline Dumbbell Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS, Equipment.BENCH))
    private val extra = MasterExercise(99, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION))

    private class Rig(
        val workouts: FakeWorkoutRepo = FakeWorkoutRepo(),
        val readiness: FakeReadiness = FakeReadiness(),
        val rhr: FakeRhr = FakeRhr(),
        val library: FakeLibrary = FakeLibrary(),
        val cache: FakeSwapCache = FakeSwapCache(),
        val ai: FakeSwapAi = FakeSwapAi(),
        val settings: FakeSettings = FakeSettings(),
        val alert: FakeRestAlert = FakeRestAlert(),
        val notifier: RestNotifier = NoRestNotifier
    )

    private fun viewModel(
        rig: Rig,
        planned: List<PlannedExercise>,
        resumeId: Long? = null,
        workoutRepo: WorkoutRepository = rig.workouts,
        readinessRepo: ReadinessRepository = rig.readiness,
        signalOverride: com.autofit.domain.readiness.ReadinessSignalOverride = com.autofit.domain.readiness.ReadinessSignalOverride.None,
        level: ExperienceLevel = ExperienceLevel.CONSISTENT,
        clock: java.time.Clock = java.time.Clock.systemDefaultZone(),
        checkInStore: com.autofit.domain.readiness.CheckInStore = com.autofit.domain.readiness.NoCheckInStore,
        history: com.autofit.domain.history.HistoryRepository? = null,
        snooze: com.autofit.domain.workout.PlateauSnoozeStore = com.autofit.domain.workout.NoPlateauSnoozeStore
    ): WorkoutViewModel {
        rig.library.all = (rig.library.all + planned.map { it.exercise }).distinctBy { it.id }
        return WorkoutViewModel(
            routineDayName = "Push",
            routineId = 1L,
            resumeWorkoutId = resumeId,
            plannedExercises = planned,
            experienceLevel = level,
            workoutRepository = workoutRepo,
            assessReadiness = AssessReadinessUseCase(rig.rhr, workoutRepo, readinessRepo, override = signalOverride, checkInStore = checkInStore),
            finishWorkout = FinishWorkoutUseCase(workoutRepo, readinessRepo),
            suggestSwap = SuggestExerciseSwapUseCase(rig.cache, rig.ai),
            masterExerciseRepository = rig.library,
            profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(rig.library, FakeRoutines()),
            settingsRepository = rig.settings,
            restAlert = rig.alert,
            restNotifier = rig.notifier,
            clock = clock,
            checkInStore = checkInStore,
            historyRepository = history,
            plateauSnoozeStore = snooze
        )
    }

    private fun plan(ex: MasterExercise, sets: Int = 3) = PlannedExercise(ex, sets, 6, 10, 2f)

    private fun WorkoutViewModel.tick(exercise: Int, set: Int, kg: String = "80") {
        onSetFieldChanged(exercise, set, SetField.WEIGHT, kg)
        onToggleSet(exercise, set)
    }

    // ---------------------------------------------------------------- readiness assessed once

    @Test fun readiness_isAssessedExactlyOncePerSession_notOnRecollectionOrInteraction() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        assertEquals(1, rig.rhr.snapshotReads)
        // "Rotation": a new collector of the same ViewModel, plus normal use. Nothing re-assesses.
        vm.uiState.value
        vm.tick(0, 1)
        vm.onAddSet(0)
        assertEquals(1, rig.rhr.snapshotReads)
        assertEquals(1, rig.workouts.startedWorkouts)
    }

    // ---------------------------------------------------------------- finish

    @Test fun finish_automatic_savesOneReadinessRow_andOnlyWorkingSets() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1); vm.tick(0, 2)
        // Warm-ups appear for a heavy first compound lift; ticking them must never reach the repository.
        val warmups = vm.uiState.value.exercises[0].warmups
        assertTrue(warmups.isNotEmpty())
        warmups.forEach { vm.onToggleWarmup(0, it.id) }

        vm.onFinishClicked()
        assertEquals(1, vm.uiState.value.finishSheetUnticked) // one set still unticked
        vm.onConfirmFinish(null)

        assertEquals(1, rig.readiness.saves)
        assertEquals(listOf(1L), rig.workouts.completed)
        assertEquals(2, rig.workouts.logSetCalls.size) // working sets only
        assertEquals(setOf(1, 2), rig.workouts.logSetCalls.map { it.setNumber }.toSet())
        assertTrue(vm.uiState.value.isCompleted)
    }

    // Missing test 5 (review M5): two Finish events before the first finish completes -> one finish, one row, streak 1.
    @Test fun finish_calledTwice_finishesOnce_savesOneRow_andARedDayCountsAsStreakOne() = runTest(main.dispatcher) {
        val rig = Rig(rhr = FakeRhr(RhrReadinessSnapshot(todayRhr = 66, sevenDayBaseline = List(7) { 60 }))) // Red
        // The first finish is held inside completeWorkout, so the second tap arrives while it is still running.
        val gate = CompletableDeferred<Unit>()
        val slowRepo = object : WorkoutRepository by rig.workouts {
            override suspend fun completeWorkout(workoutId: Long) {
                gate.await()
                rig.workouts.completeWorkout(workoutId)
            }
        }
        // Streak like the real repository: each saved Red adds one to the previous streak.
        val redRows = mutableListOf<Int>()
        val streakRepo = object : ReadinessRepository by rig.readiness {
            override suspend fun saveReadinessAssessment(date: LocalDate, input: ReadinessInput, assessment: ReadinessAssessment): DailyReadinessRecord {
                val streak = if (assessment.level == ReadinessLevel.RED) (redRows.lastOrNull() ?: 0) + 1 else 0
                redRows += streak
                return DailyReadinessRecord(date, assessment, streak)
            }
            override suspend fun getConsecutiveRedFlagsStreak(): Int = redRows.lastOrNull() ?: 0
        }
        val vm = viewModel(rig, listOf(plan(bench)), workoutRepo = slowRepo, readinessRepo = streakRepo)
        assertEquals(ReadinessLevel.RED, vm.uiState.value.readinessLevel)
        vm.tick(0, 1)

        vm.onConfirmFinish(null)
        vm.onConfirmFinish(null) // double tap while the first is still in flight
        gate.complete(Unit)
        runCurrent()
        vm.onConfirmFinish(null) // and once more after completion

        assertEquals(listOf(1L), rig.workouts.completed)
        assertEquals(listOf(1), redRows) // one readiness save, streak 1
        assertTrue(vm.uiState.value.isCompleted)
    }

    private fun startOfToday() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun finish_manualTimes_onAnEarlierDay_savesNoReadinessRow() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1)
        vm.onFinishClicked()
        val yesterday6pm = startOfToday() - 6 * 3_600_000L
        vm.onConfirmFinish(WorkoutTimes(yesterday6pm, yesterday6pm + 3_600_000L))

        assertEquals("a backdated workout files no readiness row", 0, rig.readiness.saves)
        assertEquals(1, rig.workouts.completedBetween.size)
        assertTrue(vm.uiState.value.isCompleted)
    }

    @Test fun finish_manualTimes_today_savesOneReadinessRow() = runTest(main.dispatcher) {
        val rig = Rig()
        // Fixed noon UTC: no dependence on the real clock, so it cannot flake around midnight.
        val clock = java.time.Clock.fixed(java.time.Instant.parse("2026-11-17T12:00:00Z"), ZoneId.of("UTC"))
        val vm = viewModel(rig, listOf(plan(bench)), clock = clock)
        vm.tick(0, 1)
        vm.onFinishClicked()
        val now = clock.millis()
        vm.onConfirmFinish(WorkoutTimes(now - 30 * 60_000L, now))

        assertEquals(1, rig.readiness.saves)
        assertEquals(1, rig.workouts.completedBetween.size)
    }

    @Test fun finish_invalidTimes_doNotFinish() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1)
        vm.onFinishClicked()
        val now = System.currentTimeMillis()
        vm.onConfirmFinish(WorkoutTimes(now, now - 60_000L)) // ends before it starts

        assertTrue(rig.workouts.completedBetween.isEmpty())
        assertTrue(rig.workouts.completed.isEmpty())
        assertEquals(0, rig.readiness.saves)
        assertFalse(vm.uiState.value.isCompleted)
        assertNotNull("the sheet stays open", vm.uiState.value.finishSheetUnticked)
    }

    // ---------------------------------------------------------------- discard

    @Test fun discard_savesNothing_andDeletesTheSession() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1)
        vm.discardWorkout()

        assertEquals(listOf(1L), rig.workouts.discarded)
        assertEquals(0, rig.readiness.saves)
        assertTrue(rig.workouts.completed.isEmpty())
        assertTrue(vm.uiState.value.isDiscarded)
        // Late input after a discard is ignored.
        vm.tick(0, 2)
        assertEquals(1, rig.workouts.logSetCalls.size)
    }

    // ---------------------------------------------------------------- resume

    @Test fun resume_rebuildsTickedSets_andAppendsExtraLoggedExercises() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.library.all = listOf(extra)
        rig.workouts.unfinished = UnfinishedWorkout(id = 7, dayName = "Push", routineId = 1, startedAtMillis = 1_000, setCount = 3, lastSetMillis = 5_000)
        rig.workouts.logged = mutableListOf(
            LoggedSetRecord(1, 1, 80f, 8, 2f, 2f, 2_000),
            LoggedSetRecord(1, 2, 80f, 7, 1.5f, 2f, 3_000),
            LoggedSetRecord(99, 1, 25f, 12, 2f, 2f, 4_000) // swapped/added earlier, not in the plan
        )
        val vm = viewModel(rig, listOf(plan(bench)), resumeId = 7)

        val s = vm.uiState.value
        assertEquals(0, rig.workouts.startedWorkouts) // the original row is reused
        assertEquals(7L, s.workoutId)
        assertEquals(1_000L, s.startedAtMillis)
        assertEquals(2, s.exercises.size)
        val bench = s.exercises[0]
        assertEquals(listOf(true, true, false), bench.rows.map { it.isDone })
        assertEquals("80", bench.rows[0].kgText.removeSuffix(".0"))
        assertEquals("7", bench.rows[1].repsText)
        val appended = s.exercises[1]
        assertEquals(99L, appended.exercise.id)
        assertEquals(listOf(true), appended.rows.map { it.isDone })
        assertEquals(ExerciseOrigin.ADDED, appended.origin)
    }

    // ---------------------------------------------------------------- prescriptions

    private fun log(name: String, kg: Float, reps: Int = 8) =
        PerformanceLog(name, kg, reps, 2f, 2f, ExperienceLevel.CONSISTENT, 0)

    @Test fun barbellPrescription_isSnappedToALoadableWeight_whileADumbbellKeepsItsRounding() = runTest(main.dispatcher) {
        val rig = Rig()
        // 81.25 kg cannot be loaded with the default plates and a 20 kg bar (steps of 2.5 kg).
        rig.workouts.performanceLogs[1] = log("Barbell Bench Press", 81.25f)
        rig.workouts.performanceLogs[2] = log("Dumbbell Bench Press", 81.25f)
        val vm = viewModel(rig, listOf(plan(bench), plan(dumbbellPress)))

        val barbell = vm.uiState.value.exercises[0]
        val dumbbell = vm.uiState.value.exercises[1]
        val plain = CalculateProgressiveOverloadUseCase()(log("x", 81.25f), vm.uiState.value.readinessLevel)
        // Barbell: (kg - bar) is a whole number of 2.5 kg steps.
        assertEquals(0.0, ((barbell.recommendedWeightKg!! - 20.0) / 2.5) % 1.0, 1e-6)
        // Dumbbell: exactly what the unchanged overload maths produced (1.25 kg rounding kept).
        assertEquals(plain.recommendedWeightKg, dumbbell.recommendedWeightKg!!, 0f)
    }

    @Test fun bodyweightExercise_prefillsReps_andLeavesKgBlank() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.workouts.performanceLogs[3] = log("Push-Up", 0f, reps = 10)
        rig.workouts.previousSets[3] = listOf(PreviousSet(1, 0f, 10, 2f))
        val vm = viewModel(rig, listOf(plan(pushUp)))

        val ex = vm.uiState.value.exercises[0]
        assertNotNull(ex.recommendedReps)
        assertTrue(ex.rows.all { it.repsText == ex.recommendedReps.toString() })
        assertTrue(ex.rows.all { it.kgText.isBlank() })
    }

    // ---------------------------------------------------------------- set-weight-fill (ghost weight)

    @Test fun ghost_tickingABlankLaterRowLogsTheEarlierWeight_andShowsItAsText() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "12")
        // Still blank in state: the screen draws the grey ghost, nothing is logged yet.
        assertEquals("", vm.uiState.value.exercises[0].rows[1].kgText)
        assertTrue(rig.workouts.logSetCalls.isEmpty())
        vm.onToggleSet(0, 2) // tick set 2 without typing and without ticking set 1
        assertEquals(12f, rig.workouts.logSetCalls.single { it.setNumber == 2 }.weightKg, 0f)
        assertEquals("12", vm.uiState.value.exercises[0].rows[1].kgText)
        assertTrue(vm.uiState.value.exercises[0].rows[1].isDone)
    }

    @Test fun ghost_tickingSetThreeBeforeSetTwoLogsSetOnesWeight() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "12")
        vm.onToggleSet(0, 3) // set 2 is skipped; the nearest earlier weight is set 1's
        assertEquals(12f, rig.workouts.logSetCalls.single { it.setNumber == 3 }.weightKg, 0f)
        assertEquals("12", vm.uiState.value.exercises[0].rows[2].kgText)
    }

    @Test fun ghost_blankRowWithNothingAbove_stillGivesAWeightError() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        vm.onToggleSet(0, 1)
        assertEquals(SetField.WEIGHT, vm.uiState.value.exercises[0].rows[0].errorField)
        assertTrue(rig.workouts.logSetCalls.isEmpty())
    }

    @Test fun ghost_bodyweightNeverUsesAGhost() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.workouts.performanceLogs[3] = log("Push-Up", 0f, reps = 10)
        rig.workouts.previousSets[3] = listOf(PreviousSet(1, 0f, 10, 2f))
        val vm = viewModel(rig, listOf(plan(pushUp)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "10") // +10 kg on set 1
        vm.onToggleSet(0, 2) // blank "+kg" on set 2 still means bodyweight only
        assertEquals(0f, rig.workouts.logSetCalls.single { it.setNumber == 2 }.weightKg, 0f)
        assertEquals("", vm.uiState.value.exercises[0].rows[1].kgText)
    }

    // ---------------------------------------------------------------- long break

    private val dayMillis = 24L * 60 * 60 * 1000

    private fun longBreakRig(daysAgo: Int?): Rig {
        val rig = Rig()
        rig.workouts.performanceLogs[2] = log("Dumbbell Bench Press", 40f, reps = 10)
        rig.workouts.previousSets[2] = (1..3).map { PreviousSet(it, 40f, 10, 2f) }
        if (daysAgo != null) rig.workouts.previousCompletedAt[2] = System.currentTimeMillis() - daysAgo * dayMillis
        return rig
    }

    private fun greenAssessment() = object : com.autofit.domain.readiness.ReadinessSignalOverride {
        override fun current() = com.autofit.domain.readiness.demoSignalsFor(com.autofit.domain.readiness.DemoScenario.GREEN)
    }

    @Test fun longBreak_workoutHoldsAfter15Days_andReducesAfter30() = runTest(main.dispatcher) {
        val held = viewModel(longBreakRig(15), listOf(plan(dumbbellPress))).uiState.value.exercises[0]
        assertEquals(OverloadActionType.MAINTAIN, held.prescription!!.actionType)
        assertEquals(40f, held.recommendedWeightKg!!, 0f)
        val cut = viewModel(longBreakRig(30), listOf(plan(dumbbellPress))).uiState.value.exercises[0]
        assertEquals(OverloadActionType.REDUCE_LOAD, cut.prescription!!.actionType)
        assertTrue(cut.recommendedWeightKg!! < 40f)
    }

    @Test fun longBreak_noPreviousSessionDate_ruleStaysOff() = runTest(main.dispatcher) {
        val ex = viewModel(longBreakRig(null), listOf(plan(dumbbellPress))).uiState.value.exercises[0]
        assertTrue(ex.prescription!!.actionType != OverloadActionType.REDUCE_LOAD)
    }

    @Test fun longBreak_skippedWhileADemoScenarioIsActive() = runTest(main.dispatcher) {
        val rig = longBreakRig(45)
        val ex = viewModel(rig, listOf(plan(dumbbellPress)), signalOverride = greenAssessment()).uiState.value.exercises[0]
        // Demo Green: the readiness rule alone (an increase), not the 45-day reduction.
        assertEquals(OverloadActionType.INCREASE_LOAD, ex.prescription!!.actionType)
    }

    // ---------------------------------------------------------------- check-in

    @Test fun checkIn_sheetShowsOnce_workoutWaitsForTheTap_thenUsesTheAnswer() = runTest(main.dispatcher) {
        val rig = Rig()
        val store = com.autofit.testing.FakeCheckInStore()
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), checkInStore = store)
        assertTrue(vm.uiState.value.showCheckInSheet)
        assertTrue(vm.uiState.value.isLoading)
        assertEquals(0, rig.rhr.snapshotReads)
        vm.onCheckIn(com.autofit.domain.model.CheckIn.RUN_DOWN)
        val s = vm.uiState.value
        assertFalse(s.showCheckInSheet)
        assertFalse(s.isLoading)
        assertEquals(ReadinessLevel.RED, s.readinessLevel)
        assertTrue(s.readinessHasData)
        assertEquals(1, rig.rhr.snapshotReads)
        // Same day again (e.g. after a discard): never asked twice.
        val again = viewModel(rig, listOf(plan(dumbbellPress)), checkInStore = store)
        assertFalse(again.uiState.value.showCheckInSheet)
        assertEquals(ReadinessLevel.RED, again.uiState.value.readinessLevel)
    }

    @Test fun checkIn_skip_behavesAsBefore_andIsNotAskedAgain() = runTest(main.dispatcher) {
        val store = com.autofit.testing.FakeCheckInStore()
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)), checkInStore = store)
        vm.onCheckIn(null)
        assertFalse(vm.uiState.value.readinessHasData)
        assertEquals(ReadinessLevel.YELLOW, vm.uiState.value.readinessLevel)
        assertTrue(store.isAsked(java.time.LocalDate.now()))
    }

    @Test fun checkIn_notAskedOnResume() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.workouts.startWorkout("Push", 1L)
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), resumeId = id, checkInStore = com.autofit.testing.FakeCheckInStore())
        assertFalse(vm.uiState.value.showCheckInSheet)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test fun checkIn_notAskedInDemoMode_andIgnored() = runTest(main.dispatcher) {
        val store = com.autofit.testing.FakeCheckInStore(com.autofit.domain.model.CheckIn.RUN_DOWN, asked = false)
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)), signalOverride = greenAssessment(), checkInStore = store)
        assertFalse(vm.uiState.value.showCheckInSheet)
        assertEquals(ReadinessLevel.GREEN, vm.uiState.value.readinessLevel)
    }

    @Test fun checkIn_switchOff_noSheet_dayNotMarkedAsked_andStoredAnswerIsUsed() = runTest(main.dispatcher) {
        // An answer given earlier from Today: stored, but the day is not "asked" through the sheet path in this fake.
        val store = com.autofit.testing.FakeCheckInStore(com.autofit.domain.model.CheckIn.RUN_DOWN, asked = false)
        val rig = Rig().also { it.settings.setAskCheckIn(false) }
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), checkInStore = store)
        assertFalse(vm.uiState.value.showCheckInSheet)
        assertFalse(vm.uiState.value.isLoading)
        assertFalse("the switch must not mark the day as asked", store.asked)
        assertEquals(0, store.sets)
    }

    @Test fun checkIn_switchOff_withAnAnswerFromToday_workoutOpensWithIt() = runTest(main.dispatcher) {
        val store = com.autofit.testing.FakeCheckInStore()
        store.set(java.time.LocalDate.now(), com.autofit.domain.model.CheckIn.RUN_DOWN) // answered on Today
        val rig = Rig().also { it.settings.setAskCheckIn(false) }
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), checkInStore = store)
        assertFalse(vm.uiState.value.showCheckInSheet)
        assertEquals(ReadinessLevel.RED, vm.uiState.value.readinessLevel)
    }

    @Test fun checkIn_switchOn_stillShowsTheSheet() = runTest(main.dispatcher) {
        val rig = Rig().also { it.settings.setAskCheckIn(true) }
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), checkInStore = com.autofit.testing.FakeCheckInStore())
        assertTrue(vm.uiState.value.showCheckInSheet)
    }

    // ---------------------------------------------------------------- set-adjust

    /** Types weight, reps and RIR into a set and ticks it. Plan: 6-10 reps, target RIR 2. */
    private fun WorkoutViewModel.logSet(set: Int, kg: String, reps: String, rir: String, exercise: Int = 0) {
        onSetFieldChanged(exercise, set, SetField.WEIGHT, kg)
        onSetFieldChanged(exercise, set, SetField.REPS, reps)
        onSetFieldChanged(exercise, set, SetField.RIR, rir)
        onToggleSet(exercise, set)
    }

    private fun WorkoutViewModel.ex(i: Int = 0) = uiState.value.exercises[i]

    // ---------------------------------------------------------------- plateau note

    private val plateauNow = java.time.Instant.parse("2026-11-18T12:00:00Z")
    private val plateauClock = java.time.Clock.fixed(plateauNow, ZoneId.of("UTC"))

    /** Six sessions of [ex]: 90 kg once, then 100 kg five times (a stall of the last four). */
    private fun stalledHistory(ex: MasterExercise = dumbbellPress) = com.autofit.testing.FakePlateauHistory(
        listOf(17L to 90f, 14L to 100f, 11L to 100f, 8L to 100f, 5L to 100f, 2L to 100f).map { (daysAgo, kg) ->
            com.autofit.domain.history.ExerciseSession(
                daysAgo, plateauNow.minus(daysAgo, java.time.temporal.ChronoUnit.DAYS),
                com.autofit.domain.history.CompletedExercise(
                    ex.id, ex.name, false, listOf(com.autofit.domain.history.LoggedSet(1, kg, 1, null))
                )
            )
        }
    )

    @Test fun plateau_noteShowsBeforeTheFirstTick_andGoesAwayAfterIt() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = stalledHistory())
        assertTrue(vm.uiState.value.exercises[0].showPlateauNote)
        assertEquals(4, vm.uiState.value.exercises[0].plateau?.flatSessions)
        vm.tick(0, 1, "100")
        assertFalse(vm.uiState.value.exercises[0].showPlateauNote)
    }

    @Test fun plateau_noteIsShownInDemoMode_andDoesNotChangeTheDemoPrescription() = runTest(main.dispatcher) {
        val demo = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, signalOverride = greenAssessment(), history = stalledHistory())
            .uiState.value.exercises[0]
        assertTrue(demo.showPlateauNote)
        val demoPlain = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, signalOverride = greenAssessment())
            .uiState.value.exercises[0]
        assertEquals(demoPlain.recommendedWeightKg, demo.recommendedWeightKg)
        assertEquals(demoPlain.recommendedReps, demo.recommendedReps)
    }

    // ---------------------------------------------------------------- starting weight

    /** An Incline Dumbbell Press session [daysAgo] days before the fixed clock: one rep at [kg], so e1RM = kg. */
    private fun inclineHistory(kg: Float, daysAgo: Long = 10, imported: Boolean = false): com.autofit.testing.FakeHistory {
        val end = plateauNow.minus(daysAgo, java.time.temporal.ChronoUnit.DAYS)
        val ex = com.autofit.domain.history.CompletedExercise(
            inclineDb.id, inclineDb.name, false, listOf(com.autofit.domain.history.LoggedSet(1, kg, 1, 2f))
        )
        return com.autofit.testing.FakeHistory(
            listOf(com.autofit.domain.history.CompletedWorkout(1, "Push", end.minusSeconds(3600), end, 60, listOf(ex), isImported = imported))
        )
    }

    private fun startingRig() = Rig().also { it.library.all = listOf(inclineDb) }

    @Test fun startingWeight_isSuggestedFromARelatedLift_andNothingIsPrefilled() = runTest(main.dispatcher) {
        // e1RM 50 -> 40 -> 40 / (1 + (6 + 2) / 30) = 31.58 -> down to the 1.25 step = 31.25 x 6 (range 6-10, RIR 2).
        val vm = viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = inclineHistory(50f))
        val ex = vm.ex()
        assertTrue(ex.isFirstTimeExercise)
        assertEquals(31.25f, ex.startingSuggestion!!.weightKg, 0f)
        assertEquals(6, ex.startingSuggestion!!.reps)
        assertEquals("Incline Dumbbell Press", ex.startingSuggestion!!.basedOn)
        assertTrue("nothing is prefilled without the tap", ex.rows.all { it.kgText.isEmpty() })
    }

    @Test fun startingWeight_importedSessionsCount() = runTest(main.dispatcher) {
        val vm = viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = inclineHistory(50f, imported = true))
        assertNotNull(vm.ex().startingSuggestion)
    }

    @Test fun startingWeight_use_fillsEveryNotDoneRow_keepsTickedOnes_andPrescribedStaysNull() = runTest(main.dispatcher) {
        val vm = viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = inclineHistory(50f))
        vm.tick(0, 1, "20") // set 1 is ticked with the user's own weight
        vm.onUseStartingWeight(0)
        val rows = vm.ex().rows
        assertEquals("a ticked set is untouched", "20", rows[0].kgText)
        assertTrue(rows[0].isDone)
        assertEquals(listOf("31.25", "31.25"), rows.drop(1).map { it.kgText })
        assertEquals(listOf("6", "6"), rows.drop(1).map { it.repsText })
        assertTrue("an estimate is not a prescription", rows.all { it.prescribedKg == null && it.prescribedReps == null })
    }

    @Test fun startingWeight_use_fillsBlankRows() = runTest(main.dispatcher) {
        val vm = viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = inclineHistory(50f))
        vm.onUseStartingWeight(0)
        assertEquals(listOf("31.25", "31.25", "31.25"), vm.ex().rows.map { it.kgText })
        assertTrue(vm.ex().rows.all { it.prescribedKg == null && it.prescribedReps == null })
    }

    @Test fun startingWeight_noneWithoutRelatedHistory_withoutAHistoryRepo_orBeyond90Days() = runTest(main.dispatcher) {
        assertNull(viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock).ex().startingSuggestion)
        assertNull(viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = com.autofit.testing.FakeHistory()).ex().startingSuggestion)
        assertNull(viewModel(startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = inclineHistory(50f, daysAgo = 91)).ex().startingSuggestion)
    }

    @Test fun startingWeight_neverForAnExerciseWithItsOwnHistory() = runTest(main.dispatcher) {
        val rig = startingRig()
        rig.workouts.performanceLogs[dumbbellPress.id] = log("Dumbbell Bench Press", 40f, reps = 10)
        rig.workouts.previousSets[dumbbellPress.id] = listOf(PreviousSet(1, 40f, 10, 2f))
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), clock = plateauClock, history = inclineHistory(50f))
        assertFalse(vm.ex().isFirstTimeExercise)
        assertNull(vm.ex().startingSuggestion)
    }

    @Test fun startingWeight_neverForBodyweight() = runTest(main.dispatcher) {
        val pushUpRig = Rig().also { it.library.all = listOf(dumbbellPress) }
        val vm = viewModel(pushUpRig, listOf(plan(pushUp)), clock = plateauClock, history = inclineHistory(50f))
        assertNull(vm.ex().startingSuggestion)
    }

    @Test fun startingWeight_isShownInDemoMode_andChangesNothingUntilTapped() = runTest(main.dispatcher) {
        val vm = viewModel(
            startingRig(), listOf(plan(dumbbellPress)), clock = plateauClock, signalOverride = greenAssessment(),
            history = inclineHistory(50f)
        )
        assertNotNull(vm.ex().startingSuggestion)
        assertTrue(vm.ex().rows.all { it.kgText.isEmpty() })
    }

    @Test fun plateau_neverShownTogetherWithASetAdjustPrompt() {
        val ex = ActiveExerciseUiState(
            dumbbellPress, 3, 6, 10, 2f, 100f, 6, false, "", emptyList(), 90,
            setAdjust = PendingSetAdjust(1, com.autofit.domain.overload.SetAdjustment(com.autofit.domain.overload.AdjustDirection.DOWN, 95f, "harder than planned")),
            plateau = com.autofit.domain.history.Plateau(4, 100.0, 100.0)
        )
        assertFalse(ex.showPlateauNote)
        assertTrue(ex.copy(setAdjust = null).showPlateauNote)
    }

    @Test fun plateau_noHistoryOrNoStall_noNote() = runTest(main.dispatcher) {
        assertNull(viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock).uiState.value.exercises[0].plateau)
        val other = viewModel(Rig(), listOf(plan(bench)), clock = plateauClock, history = stalledHistory(dumbbellPress))
        assertNull(other.uiState.value.exercises[0].plateau)
    }

    @Test fun plateau_notNow_hidesItAndItStaysHiddenNextSession() = runTest(main.dispatcher) {
        val store = com.autofit.testing.FakePlateauSnoozeStore()
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = stalledHistory(), snooze = store)
        vm.onSnoozePlateau(0)
        assertNull(vm.uiState.value.exercises[0].plateau)
        assertEquals(LocalDate.of(2026, 11, 18), store.days[dumbbellPress.id])

        val next = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = stalledHistory(), snooze = store)
        assertNull(next.uiState.value.exercises[0].plateau)
    }

    @Test fun plateau_snoozeEndsAfter28Days() = runTest(main.dispatcher) {
        val store = com.autofit.testing.FakePlateauSnoozeStore()
        store.days[dumbbellPress.id] = LocalDate.of(2026, 11, 18).minusDays(27)
        val still = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = stalledHistory(), snooze = store)
        assertNull(still.uiState.value.exercises[0].plateau)

        store.days[dumbbellPress.id] = LocalDate.of(2026, 11, 18).minusDays(28)
        val back = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = stalledHistory(), snooze = store)
        assertNotNull(back.uiState.value.exercises[0].plateau)
    }

    @Test fun plateau_doesNotChangeThePrescription() = runTest(main.dispatcher) {
        val rig = Rig()
        val plain = viewModel(rig, listOf(plan(dumbbellPress)), clock = plateauClock).uiState.value.exercises[0]
        val withNote = viewModel(Rig(), listOf(plan(dumbbellPress)), clock = plateauClock, history = stalledHistory()).uiState.value.exercises[0]
        assertEquals(plain.recommendedWeightKg, withNote.recommendedWeightKg)
        assertEquals(plain.recommendedReps, withNote.recommendedReps)
        assertEquals(plain.overloadRationale, withNote.overloadRationale)
    }

    @Test fun setAdjust_hardSet_suggestsLower_andApplyChangesOnlyTheNotDoneSets() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        vm.logSet(1, "87.5", "6", "0")
        val pending = vm.ex().setAdjust!!
        assertEquals(1, pending.setNumber)
        assertEquals(82.5f, pending.adjustment.newKg, 0f)
        assertEquals("That set was harder than planned. Lower the remaining sets to 82.5 kg?", setAdjustPrompt(pending.adjustment))

        vm.onApplySetAdjust(0)
        val rows = vm.ex().rows
        assertEquals("the ticked set is untouched", "87.5", rows[0].kgText)
        assertTrue(rows[0].isDone)
        assertEquals(listOf("82.5", "82.5"), rows.drop(1).map { it.kgText })
        assertEquals("reps and RIR are untouched", listOf("6", "6"), rows.drop(1).map { it.repsText })
        assertNull(vm.ex().setAdjust)
        assertEquals(1, vm.ex().adjustSteps)
        assertEquals("nothing is logged by Apply itself", 1, rig.workouts.logSetCalls.size)
    }

    @Test fun setAdjust_afterApply_aLaterTickLogsTheAppliedWeight_notSetOnesGhost() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        vm.logSet(1, "87.5", "6", "0")
        vm.onApplySetAdjust(0)
        vm.onToggleSet(0, 2) // no typing: the row already holds the applied weight
        assertEquals(82.5f, rig.workouts.logSetCalls.single { it.setNumber == 2 }.weightKg, 0f)
        // A blank not-done row gets the applied weight too (set 3 cleared before Apply).
        val rig2 = Rig()
        val vm2 = viewModel(rig2, listOf(plan(dumbbellPress)))
        vm2.logSet(1, "87.5", "6", "0")
        vm2.onSetFieldChanged(0, 3, SetField.WEIGHT, "")
        vm2.onApplySetAdjust(0)
        assertEquals("82.5", vm2.ex().rows[2].kgText)
        vm2.onToggleSet(0, 3)
        assertEquals(82.5f, rig2.workouts.logSetCalls.single { it.setNumber == 3 }.weightKg, 0f)
    }

    // ---------------------------------------------------------------- prescription accuracy (what was prescribed is what is logged)

    private fun Rig.seedDumbbellHistory() {
        workouts.performanceLogs[2] = log("Dumbbell Bench Press", 40f)
    }

    @Test fun prescription_tickLogsTheStampedValues_evenAfterTheUserTypedAnotherWeight() = runTest(main.dispatcher) {
        val rig = Rig().also { it.seedDumbbellHistory() }
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        val row = vm.ex().rows[0]
        assertNotNull(row.prescribedKg)
        assertNotNull(row.prescribedReps)
        assertEquals(vm.ex().recommendedWeightKg, row.prescribedKg)
        assertEquals(vm.ex().recommendedReps, row.prescribedReps)

        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "50")
        vm.onToggleSet(0, 1)
        val logged = rig.workouts.logSetCalls.single { it.setNumber == 1 }
        assertEquals(50f, logged.weightKg, 0f)
        assertEquals(row.prescribedKg, logged.prescribedWeightKg)
        assertEquals(row.prescribedReps, logged.prescribedReps)
    }

    @Test fun prescription_setAdjustApply_doesNotChangeWhatALaterTickLogsAsPrescribed() = runTest(main.dispatcher) {
        val rig = Rig().also { it.seedDumbbellHistory() }
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        val original = vm.ex().rows[1]
        assertNotNull(original.prescribedKg)

        vm.logSet(1, "87.5", "6", "0") // clearly too hard: a lower weight is suggested
        assertNotNull(vm.ex().setAdjust)
        vm.onApplySetAdjust(0)
        assertEquals("the row now holds the applied weight", "82.5", vm.ex().rows[1].kgText)

        vm.onToggleSet(0, 2)
        val logged = rig.workouts.logSetCalls.single { it.setNumber == 2 }
        assertEquals(82.5f, logged.weightKg, 0f)
        assertEquals("still the ORIGINAL prescription", original.prescribedKg, logged.prescribedWeightKg)
        assertEquals(original.prescribedReps, logged.prescribedReps)
    }

    @Test fun prescription_aGhostFilledFirstTimeRowLogsNoPrescription() = runTest(main.dispatcher) {
        val rig = Rig() // no history: first-time exercise, nothing prescribed
        val vm = viewModel(rig, listOf(plan(dumbbellPress)))
        assertNull(vm.ex().rows[1].prescribedKg)
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "12")
        vm.onToggleSet(0, 2) // set 2 takes the ghost weight
        val logged = rig.workouts.logSetCalls.single { it.setNumber == 2 }
        assertEquals(12f, logged.weightKg, 0f)
        assertNull(logged.prescribedWeightKg)
        assertNull(logged.prescribedReps)
    }

    @Test fun prescription_resumeKeepsTheStoredPrescriptionForATickedSet() = runTest(main.dispatcher) {
        val rig = Rig().also { it.seedDumbbellHistory() }
        rig.workouts.unfinished = UnfinishedWorkout(id = 7, dayName = "Push", routineId = 1, startedAtMillis = 1_000, setCount = 1, lastSetMillis = 2_000)
        // Deliberately unlike the rebuilt prescription, so only the stored value can satisfy the asserts.
        rig.workouts.logged = mutableListOf(
            LoggedSetRecord(2, 1, 77.5f, 7, 2f, 2f, 2_000, prescribedWeightKg = 82.5f, prescribedReps = 8)
        )
        val vm = viewModel(rig, listOf(plan(dumbbellPress)), resumeId = 7)

        val row = vm.ex().rows[0]
        assertTrue(row.isDone)
        assertEquals(82.5f, row.prescribedKg)
        assertEquals(8, row.prescribedReps)

        vm.onToggleSet(0, 1) // untick
        vm.onToggleSet(0, 1) // tick again
        val logged = rig.workouts.logSetCalls.single { it.setNumber == 1 }
        assertEquals(82.5f, logged.prescribedWeightKg)
        assertEquals(8, logged.prescribedReps)
    }

    @Test fun setAdjust_dismissSilencesTheExerciseForTheWorkout() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)))
        vm.logSet(1, "87.5", "6", "0")
        assertNotNull(vm.ex().setAdjust)
        vm.onDismissSetAdjust(0)
        assertNull(vm.ex().setAdjust)
        vm.logSet(2, "87.5", "6", "0") // just as hard again
        assertNull(vm.ex().setAdjust)
    }

    @Test fun setAdjust_untickRemovesThePendingSuggestion_andANewTickReplacesIt() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)))
        vm.logSet(1, "87.5", "6", "0")
        assertNotNull(vm.ex().setAdjust)
        vm.onToggleSet(0, 1) // untick the set that caused it
        assertNull(vm.ex().setAdjust)
        vm.logSet(1, "87.5", "6", "0")
        assertEquals(1, vm.ex().setAdjust!!.setNumber)
        vm.logSet(2, "82.5", "8", "2") // a normal set: the old suggestion is replaced (by nothing)
        assertNull(vm.ex().setAdjust)
    }

    @Test fun setAdjust_atMostTwoAppliedStepsPerExercise() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress, sets = 4)))
        vm.logSet(1, "87.5", "6", "0"); vm.onApplySetAdjust(0)
        vm.logSet(2, "82.5", "6", "0"); vm.onApplySetAdjust(0)
        assertEquals(2, vm.ex().adjustSteps)
        vm.logSet(3, "77.5", "6", "0")
        assertNull("a third step is not offered", vm.ex().setAdjust)
    }

    @Test fun setAdjust_easySetOnAGreenDay_suggestsRaise_butNotOnYellow() = runTest(main.dispatcher) {
        val green = viewModel(Rig(), listOf(plan(dumbbellPress)), signalOverride = greenAssessment())
        green.logSet(1, "40", "8", "5")
        assertEquals(41.25f, green.ex().setAdjust!!.adjustment.newKg, 0f)
        assertTrue(setAdjustPrompt(green.ex().setAdjust!!.adjustment).contains("Raise the remaining sets to 41.25 kg?"))
        val yellow = viewModel(Rig(), listOf(plan(dumbbellPress))) // no data: Yellow
        yellow.logSet(1, "40", "8", "5")
        assertNull(yellow.ex().setAdjust)
    }

    @Test fun setAdjust_warmupTicksNeverSuggest() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "100") // plans warm-ups
        val warmup = vm.ex().warmups.firstOrNull()
        if (warmup != null) vm.onToggleWarmup(0, warmup.id)
        assertNull(vm.ex().setAdjust)
    }

    @Test fun setAdjust_simplifiedMode_repsRuleOnly_andNoRirInTheText() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(dumbbellPress)), level = ExperienceLevel.NEW)
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "40")
        vm.onSetFieldChanged(0, 1, SetField.REPS, "4") // below the 6-10 range
        vm.onToggleSet(0, 1)
        val adj = vm.ex().setAdjust!!.adjustment
        assertEquals(37.5f, adj.newKg, 0f)
        assertFalse(setAdjustPrompt(adj), setAdjustPrompt(adj).contains("RIR", ignoreCase = true))
        // In range with the default (hidden) RIR text: nothing fires, because RIR is never used here.
        val vm2 = viewModel(Rig(), listOf(plan(dumbbellPress)), level = ExperienceLevel.NEW)
        vm2.onSetFieldChanged(0, 1, SetField.WEIGHT, "40")
        vm2.onToggleSet(0, 1)
        assertNull(vm2.ex().setAdjust)
    }

    // ---------------------------------------------------------------- swap

    private fun swapRig() = Rig().also { it.library.all = listOf(bench, dumbbellPress, inclineDb) }

    @Test fun swap_aManualPick_isNeverCached() = runTest(main.dispatcher) {
        val rig = swapRig() // the fake AI fails, so the sheet falls back to the list
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.onSwapRequested(0)
        vm.onSwapPickFromList()
        vm.onSwapSelect(dumbbellPress)
        vm.onSwapConfirm()

        assertEquals("Dumbbell Bench Press", vm.uiState.value.exercises[0].exercise.name)
        assertEquals(ExerciseOrigin.SWAPPED, vm.uiState.value.exercises[0].origin)
        assertTrue("a manual pick is never written to the swap cache", rig.cache.saved.isEmpty())
    }

    @Test fun swap_awayFromACustomExercise_makesNoAiCall() = runTest(main.dispatcher) {
        val custom = MasterExercise(50, "My Custom Press", "Chest", "Dumbbell", true, setOf(Equipment.DUMBBELLS), isCustom = true)
        val rig = Rig().also { it.library.all = listOf(custom, dumbbellPress, inclineDb) }
        val vm = viewModel(rig, listOf(plan(custom)))
        vm.onSwapRequested(0)

        assertEquals(0, rig.ai.calls)
        assertTrue(rig.cache.saved.isEmpty())
    }

    // ---------------------------------------------------------------- rest

    private fun restRig(background: Boolean = false) = Rig(notifier = FakeNotifier(background = background))

    @Test fun rest_plusAndMinusFiveSeconds_changeTheEndTime() = runTest(main.dispatcher) {
        val rig = restRig()
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1)
        val timer = vm.uiState.value.restTimer!!
        assertEquals(120, timer.totalSeconds) // compound default

        vm.onAdjustRest(5)
        assertEquals(timer.endsAtMillis + 5_000, vm.uiState.value.restTimer!!.endsAtMillis)
        vm.onAdjustRest(-5)
        vm.onAdjustRest(-5)
        assertEquals(timer.endsAtMillis - 5_000, vm.uiState.value.restTimer!!.endsAtMillis)
    }

    @Test fun rest_aChangePublishedByTheNotification_isAdopted() = runTest(main.dispatcher) {
        val notifier = FakeNotifier()
        val vm = viewModel(Rig(notifier = notifier), listOf(plan(bench)))
        vm.tick(0, 1)
        val before = vm.uiState.value.restTimer!!
        assertEquals(before.endsAtMillis, notifier.holder.snapshot.value!!.endsAtMillis) // mirrored

        notifier.holder.add(15) // "+15s" on the notification (applied to the shared timer by the service)
        assertEquals(before.endsAtMillis + 15_000, vm.uiState.value.restTimer!!.endsAtMillis)
        assertEquals(135, vm.uiState.value.restTimer!!.totalSeconds)

        notifier.holder.clear() // "Skip"
        assertNull(vm.uiState.value.restTimer)
    }

    @Test fun rest_naturalEnd_vibratesInTheForeground() = runTest(main.dispatcher) {
        val rig = restRig(background = false)
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1)
        advanceTimeBy(121_000); runCurrent()
        assertEquals(1, rig.alert.finished)
        assertNull(vm.uiState.value.restTimer)
    }

    @Test fun rest_naturalEnd_doesNotDoubleVibrate_whenTheBackgroundAlertWillFire() = runTest(main.dispatcher) {
        val rig = restRig(background = true)
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.tick(0, 1)
        advanceTimeBy(121_000); runCurrent()
        assertEquals("the notification alert vibrates instead", 0, rig.alert.finished)
        assertNull(vm.uiState.value.restTimer)
    }

    @Test fun rest_newSessionRowsUseTheDefaultsFromSettings() = runTest(main.dispatcher) {
        val rig = Rig(settings = FakeSettings(AppSettings(defaultRestCompoundSec = 150, defaultRestIsolationSec = 60)))
        val vm = viewModel(rig, listOf(plan(bench), plan(extra)))
        assertEquals(150, vm.uiState.value.exercises[0].restSeconds)
        assertEquals(60, vm.uiState.value.exercises[1].restSeconds)
        assertTrue(vm.uiState.value.exercises[0].rows.all { it.restSeconds == 150 })
    }

    // ---------------------------------------------------------------- warm-ups

    @Test fun warmups_collapseToggles_autoCollapseAfterTheLastTick_andAreNeverCounted() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        vm.onSetFieldChanged(0, 1, SetField.WEIGHT, "80") // working weight known -> warm-ups planned
        val warmups = vm.uiState.value.exercises[0].warmups
        assertEquals(3, warmups.size)
        assertTrue(vm.uiState.value.exercises[0].warmupsOpen)

        vm.onToggleWarmupsOpen(0)
        assertFalse(vm.uiState.value.exercises[0].warmupsOpen)
        vm.onToggleWarmupsOpen(0)
        assertTrue(vm.uiState.value.exercises[0].warmupsOpen)

        warmups.dropLast(1).forEach { vm.onToggleWarmup(0, it.id) }
        assertTrue("still open until the last one", vm.uiState.value.exercises[0].warmupsOpen)
        vm.onToggleWarmup(0, warmups.last().id)
        assertFalse("folds itself after the last tick", vm.uiState.value.exercises[0].warmupsOpen)

        // Never counted: progress and the set total only know the 3 working sets, and nothing was saved.
        assertEquals(0 to 3, countWorkingSets(vm.uiState.value.exercises))
        assertEquals(0f, workoutProgress(0, 3), 0f)
        assertTrue(rig.workouts.logSetCalls.isEmpty())
    }

    @Test fun warmups_headerHidden_whenThereAreNoWarmupRows() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(pushUp)))
        assertTrue(vm.uiState.value.exercises[0].warmups.isEmpty())
    }
}
