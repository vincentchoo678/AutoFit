package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.CardioField
import com.autofit.domain.workout.FinishOutcome
import com.autofit.domain.workout.LoggedSetRecord
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.finishOutcome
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

@OptIn(ExperimentalCoroutinesApi::class)
class CardioWorkoutViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))
    private val bike = MasterExercise(20, "Stationary Bike", "Cardio", "Cardio", false, setOf(Equipment.STATIONARY_BIKE), trackingType = TrackingType.CARDIO)
    private val walk = MasterExercise(21, "Walking", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)

    private fun plan(ex: MasterExercise, sets: Int = 3) = PlannedExercise(ex, sets, 6, 10, 2f)
    private fun planCardio(ex: MasterExercise, minutes: Int = 20, effort: CardioEffort = CardioEffort.EASY) =
        PlannedExercise(ex, 1, 0, 0, 0f, minutes, effort)

    private class Rig(
        val workouts: FakeWorkoutRepo = FakeWorkoutRepo(),
        val readiness: FakeReadiness = FakeReadiness(),
        val library: FakeLibrary = FakeLibrary(),
        val ai: FakeSwapAi = FakeSwapAi()
    )

    private fun viewModel(rig: Rig, planned: List<PlannedExercise>, extraLibrary: List<MasterExercise> = emptyList()): WorkoutViewModel {
        rig.library.all = (rig.library.all + planned.map { it.exercise } + extraLibrary).distinctBy { it.id }
        return WorkoutViewModel(
            routineDayName = "Push", routineId = 1L, resumeWorkoutId = null, plannedExercises = planned,
            experienceLevel = ExperienceLevel.CONSISTENT, workoutRepository = rig.workouts,
            assessReadiness = AssessReadinessUseCase(FakeRhr(), rig.workouts, rig.readiness),
            finishWorkout = com.autofit.domain.workout.FinishWorkoutUseCase(rig.workouts, rig.readiness),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), rig.ai),
            masterExerciseRepository = rig.library, profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(rig.library, FakeRoutines()),
            settingsRepository = FakeSettings(), restAlert = FakeRestAlert(), restNotifier = NoRestNotifier
        )
    }

    @Test fun cardioItem_hasACardCard_noRows_noWarmups() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench), planCardio(bike)))
        val ex = vm.uiState.value.exercises[1]
        val card = ex.cardio
        assertNotNull(card)
        assertEquals("20", card!!.minutesText)
        assertEquals(CardioEffort.EASY, card.effort)
        assertTrue(ex.rows.isEmpty())
        assertTrue(ex.warmups.isEmpty())
        assertNull(vm.uiState.value.exercises[0].cardio)
    }

    @Test fun oneTick_logsOneCardioRow_withNoRestTimer() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), planCardio(bike)))
        vm.onCardioDistanceChanged(1, "3,5")
        vm.onCardioEffortChanged(1, CardioEffort.MODERATE)
        vm.onToggleCardio(1)
        val (wid, eid, result) = rig.workouts.cardioCalls.single()
        assertEquals(1L, wid)
        assertEquals(bike.id, eid)
        assertEquals(CardioResult(1200, 3500, CardioEffort.MODERATE), result)
        assertNull(vm.uiState.value.restTimer)
        assertTrue(rig.workouts.logSetCalls.isEmpty())
        assertTrue(vm.uiState.value.exercises[1].cardio!!.isDone)
    }

    @Test fun untick_removesTheRow_andAllowsEditingAgain() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(planCardio(bike)))
        vm.onToggleCardio(0)
        vm.onCardioMinutesChanged(0, "99") // ignored while ticked
        assertEquals("20", vm.uiState.value.exercises[0].cardio!!.minutesText)
        vm.onToggleCardio(0)
        assertEquals(listOf(Triple(1L, bike.id, 1)), rig.workouts.unlogCalls)
        vm.onCardioMinutesChanged(0, "25")
        assertEquals("25", vm.uiState.value.exercises[0].cardio!!.minutesText)
    }

    @Test fun invalidMinutes_isFlagged_andNothingIsSaved() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(planCardio(bike)))
        vm.onCardioMinutesChanged(0, "0")
        vm.onToggleCardio(0)
        assertEquals(CardioField.MINUTES, vm.uiState.value.exercises[0].cardio!!.errorField)
        assertTrue(rig.workouts.cardioCalls.isEmpty())
    }

    @Test fun nextSession_progresses_fromTheLastLog() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.workouts.lastCardio[bike.id] = CardioResult(1200, null, CardioEffort.EASY)
        val vm = viewModel(rig, listOf(planCardio(bike)))
        val card = vm.uiState.value.exercises[0].cardio!!
        assertEquals(22, card.targetMinutes)
        assertEquals("22", card.minutesText)
        assertEquals("Up 2 min: 22 min easy", card.callout)
    }

    @Test fun progressBar_countsACardioItemAsOneItem() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench, sets = 3), planCardio(bike)))
        assertEquals(0 to 4, countWorkingSets(vm.uiState.value.exercises))
        vm.onToggleCardio(1)
        assertEquals(1 to 4, countWorkingSets(vm.uiState.value.exercises))
    }

    @Test fun finishWithOnlyCardioTicked_stillSavesTheSession() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(planCardio(bike)))
        vm.onToggleCardio(0)
        vm.onFinishClicked()
        assertEquals(0, vm.uiState.value.finishSheetUnticked)
        val (done, total) = countWorkingSets(vm.uiState.value.exercises)
        assertEquals(FinishOutcome.FinishNow, finishOutcome(done, total))
    }

    @Test fun cardioSwap_isLocal_noAiCall() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(planCardio(bike)), extraLibrary = listOf(walk))
        vm.onSwapRequested(0)
        assertEquals(0, rig.ai.calls)
        val sheet = vm.uiState.value.swapSheet
        assertTrue("expected the local list, got $sheet", sheet is SwapSheetState.CandidateList)
    }

    @Test fun swapIsRefusedOnceCardioIsTicked() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(planCardio(bike)), extraLibrary = listOf(walk))
        vm.onToggleCardio(0)
        vm.onSwapRequested(0)
        assertEquals(SwapSheetState.Hidden, vm.uiState.value.swapSheet)
    }

    @Test fun resume_showsTheSavedCardioValuesTicked() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.workouts.unfinished = com.autofit.domain.workout.UnfinishedWorkout(1L, "Push", 1L, 0L, 1, 0L)
        rig.workouts.logged = mutableListOf(
            LoggedSetRecord(bike.id, 1, 0f, 0, 0f, null, 0L, cardio = CardioResult(1500, 4200, CardioEffort.HARD))
        )
        rig.library.all = listOf(bike)
        val vm = WorkoutViewModel(
            routineDayName = "Push", routineId = 1L, resumeWorkoutId = 1L, plannedExercises = listOf(planCardio(bike)),
            experienceLevel = ExperienceLevel.CONSISTENT, workoutRepository = rig.workouts,
            assessReadiness = AssessReadinessUseCase(FakeRhr(), rig.workouts, rig.readiness),
            finishWorkout = com.autofit.domain.workout.FinishWorkoutUseCase(rig.workouts, rig.readiness),
            suggestSwap = SuggestExerciseSwapUseCase(FakeSwapCache(), rig.ai),
            masterExerciseRepository = rig.library, profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(rig.library, FakeRoutines()),
            settingsRepository = FakeSettings(), restAlert = FakeRestAlert(), restNotifier = NoRestNotifier
        )
        val card = vm.uiState.value.exercises.single().cardio!!
        assertTrue(card.isDone)
        assertEquals("25", card.minutesText)
        assertEquals("4.2", card.distanceKmText)
        assertEquals(CardioEffort.HARD, card.effort)
    }
}
