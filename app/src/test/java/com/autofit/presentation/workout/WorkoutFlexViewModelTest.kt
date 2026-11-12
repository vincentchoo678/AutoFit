package com.autofit.presentation.workout

import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.SessionEntry
import com.autofit.domain.workout.SetField
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.presentation.workout.rest.NoRestNotifier
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRestAlert
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeRoutines
import com.autofit.testing.FakeSessionStore
import com.autofit.testing.FakeSettings
import com.autofit.testing.FakeSwapAi
import com.autofit.testing.FakeSwapCache
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutFlexViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))
    private val fly = MasterExercise(2, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION))
    private val press = MasterExercise(3, "Overhead Press", "Shoulders", "Barbell", true, setOf(Equipment.BARBELL))
    private val pecDeck = MasterExercise(4, "Pec Deck", "Chest", "Machine", false, setOf(Equipment.MACHINES))
    private val curl = MasterExercise(5, "Dumbbell Curl", "Arms", "Dumbbell", false, setOf(Equipment.DUMBBELLS))
    private val bike = MasterExercise(20, "Stationary Bike", "Cardio", "Cardio", false, setOf(Equipment.STATIONARY_BIKE), trackingType = TrackingType.CARDIO)

    private fun plan(ex: MasterExercise, sets: Int = 3) = PlannedExercise(ex, sets, 8, 12, 2f)
    private fun planCardio(ex: MasterExercise) = PlannedExercise(ex, 1, 0, 0, 0f, 20, CardioEffort.EASY)

    private class Rig(
        val workouts: FakeWorkoutRepo = FakeWorkoutRepo(),
        val readiness: FakeReadiness = FakeReadiness(),
        val library: FakeLibrary = FakeLibrary(),
        val ai: FakeSwapAi = FakeSwapAi(),
        val cache: FakeSwapCache = FakeSwapCache(),
        val store: FakeSessionStore = FakeSessionStore()
    )

    private fun viewModel(
        rig: Rig, planned: List<PlannedExercise>, routineId: Long? = 1L, resumeId: Long? = null, extra: List<MasterExercise> = emptyList()
    ): WorkoutViewModel {
        rig.library.all = (rig.library.all + planned.map { it.exercise } + extra).distinctBy { it.id }
        return WorkoutViewModel(
            routineDayName = "Push", routineId = routineId, resumeWorkoutId = resumeId, plannedExercises = planned,
            experienceLevel = ExperienceLevel.CONSISTENT, workoutRepository = rig.workouts,
            assessReadiness = AssessReadinessUseCase(FakeRhr(), rig.workouts, rig.readiness),
            finishWorkout = FinishWorkoutUseCase(rig.workouts, rig.readiness),
            suggestSwap = SuggestExerciseSwapUseCase(rig.cache, rig.ai),
            masterExerciseRepository = rig.library, profileRepository = FakeProfile(null),
            customExercises = CustomExerciseManager(rig.library, FakeRoutines()),
            settingsRepository = FakeSettings(), restAlert = FakeRestAlert(), restNotifier = NoRestNotifier,
            sessionStore = rig.store
        )
    }

    private fun WorkoutViewModel.tick(exercise: Int, set: Int, kg: String = "80") {
        onSetFieldChanged(exercise, set, SetField.WEIGHT, kg)
        onToggleSet(exercise, set)
    }

    private fun WorkoutViewModel.names() = uiState.value.exercises.map { it.exercise.name }

    // ------------------------------------------------------------------ remove, nothing ticked

    @Test fun remove_withNoTickedSets_isImmediate_andUndoRestoresPositionSetsAndRows() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), plan(fly, 4), plan(press)))
        vm.onSetFieldChanged(1, 2, SetField.REPS, "11") // a typed value must come back too
        val before = vm.uiState.value.exercises[1]

        vm.onRemoveExercise(1)
        assertEquals(listOf("Barbell Bench Press", "Overhead Press"), vm.names())
        assertNull(vm.uiState.value.removeConfirm) // no dialog
        assertEquals("Cable Fly", vm.uiState.value.lastRemoved!!.exercise.exercise.name)
        assertTrue(rig.workouts.removedExercises.isEmpty()) // nothing was saved, so nothing to delete

        vm.onUndoRemove()
        assertEquals(listOf("Barbell Bench Press", "Cable Fly", "Overhead Press"), vm.names())
        assertEquals(before, vm.uiState.value.exercises[1])
        assertEquals(4, vm.uiState.value.exercises[1].rows.size)
        assertNull(vm.uiState.value.lastRemoved)
    }

    @Test fun undo_windowExpiresAfterFiveSeconds() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench), plan(fly)))
        vm.onRemoveExercise(1)
        advanceTimeBy(AutoFitConstants.REMOVE_UNDO_MS - 1)
        assertNotNull(vm.uiState.value.lastRemoved)
        advanceTimeBy(2)
        assertNull(vm.uiState.value.lastRemoved)
        vm.onUndoRemove() // too late: nothing comes back
        assertEquals(listOf("Barbell Bench Press"), vm.names())
    }

    @Test fun aNewRemoval_replacesTheUndo_andTheOldTimerCannotClearIt() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench), plan(fly), plan(press)))
        vm.onRemoveExercise(2)
        advanceTimeBy(3000)
        vm.onRemoveExercise(1)
        advanceTimeBy(2500) // the first removal's 5 s are over, the second's are not
        assertEquals("Cable Fly", vm.uiState.value.lastRemoved?.exercise?.exercise?.name)
    }

    // ------------------------------------------------------------------ remove, ticked sets

    @Test fun remove_withTickedSets_asksFirst_thenDiscardsTheSets_noUndo() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), plan(fly)))
        vm.tick(0, 1); vm.tick(0, 2)

        vm.onRemoveExercise(0)
        assertEquals(listOf("Barbell Bench Press", "Cable Fly"), vm.names()) // not removed yet
        val confirm = vm.uiState.value.removeConfirm!!
        assertEquals("Barbell Bench Press", confirm.name)
        assertEquals(2, confirm.loggedCount)

        vm.onDismissRemove() // Cancel keeps everything
        assertEquals(2, vm.names().size)
        assertTrue(rig.workouts.removedExercises.isEmpty())

        vm.onRemoveExercise(0)
        vm.onConfirmRemove()
        assertEquals(listOf("Cable Fly"), vm.names())
        assertEquals(listOf(1L to 1L), rig.workouts.removedExercises) // rows deleted from the saved workout
        assertNull(vm.uiState.value.lastRemoved) // no undo after confirming
        assertNull(vm.uiState.value.removeConfirm)
    }

    @Test fun remove_leavesTheProgressBarTotalsAndFinishCountsWithoutIt() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench, 3), plan(fly, 3)))
        vm.tick(0, 1)
        assertEquals(1 to 6, countWorkingSets(vm.uiState.value.exercises))
        vm.onRemoveExercise(0); vm.onConfirmRemove()
        assertEquals(0 to 3, countWorkingSets(vm.uiState.value.exercises))
    }

    @Test fun remove_cancelsTheRestTimerItStarted_butKeepsAnotherExercisesTimer() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench), plan(fly), plan(press)))
        vm.tick(0, 1)
        assertEquals(0, vm.uiState.value.restTimer?.exerciseIndex)
        vm.onRemoveExercise(0); vm.onConfirmRemove()
        assertNull(vm.uiState.value.restTimer)

        // A timer of a LATER exercise follows its exercise when an earlier one disappears.
        val vm2 = viewModel(Rig(), listOf(plan(bench), plan(fly), plan(press)))
        vm2.tick(2, 1)
        assertEquals(2, vm2.uiState.value.restTimer?.exerciseIndex)
        vm2.onRemoveExercise(0)
        assertEquals(1, vm2.uiState.value.restTimer?.exerciseIndex)
    }

    @Test fun remove_aTickedCardioItem_discardsItsLog() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), planCardio(bike)))
        vm.onToggleCardio(1)
        vm.onRemoveExercise(1)
        assertTrue(vm.uiState.value.removeConfirm!!.isCardio)
        vm.onConfirmRemove()
        assertEquals(listOf("Barbell Bench Press"), vm.names())
        assertEquals(listOf(1L to 20L), rig.workouts.removedExercises)
    }

    @Test fun remove_worksForAnUntickedCardioItem_withUndo() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench), planCardio(bike)))
        vm.onRemoveExercise(1)
        assertEquals(listOf("Barbell Bench Press"), vm.names())
        vm.onUndoRemove()
        assertEquals(2, vm.names().size)
        assertNotNull(vm.uiState.value.exercises[1].cardio)
    }

    // ------------------------------------------------------------------ remove the last one

    @Test fun removingTheLastExercise_isAllowed_andFinishIsDisabled() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)))
        assertTrue(vm.uiState.value.canFinish)
        vm.onRemoveExercise(0)
        assertTrue(vm.uiState.value.exercises.isEmpty())
        assertFalse(vm.uiState.value.canFinish)
        vm.onFinishClicked() // ignored: nothing to finish
        assertNull(vm.uiState.value.finishSheetUnticked)
        assertFalse(vm.uiState.value.showEmptyFinishConfirm)
        assertTrue(rig.workouts.completed.isEmpty())
    }

    @Test fun afterRemovingEverything_addingAndTickingASet_allowsFinishAgain() = runTest(main.dispatcher) {
        val vm = viewModel(Rig(), listOf(plan(bench)), extra = listOf(curl))
        vm.onRemoveExercise(0)
        vm.addExercises(listOf(curl))
        assertTrue(vm.uiState.value.canFinish)
        vm.tick(0, 1)
        vm.onFinishClicked()
        assertEquals(2, vm.uiState.value.finishSheetUnticked) // two sets still unticked
    }

    // ------------------------------------------------------------------ persistence and resume

    @Test fun theExerciseListIsStoredAtStart_andAfterEveryStructureChange() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), plan(fly)))
        assertEquals(
            listOf(SessionEntry(1, "Barbell Bench Press", "Barbell Bench Press"), SessionEntry(2, "Cable Fly", "Cable Fly")),
            rig.store.state!!.entries
        )
        assertEquals(listOf("Barbell Bench Press", "Cable Fly"), rig.store.state!!.snapshot.map { it.exerciseName })
        vm.onRemoveExercise(1)
        assertEquals(listOf(1L), rig.store.state!!.entries.map { it.exerciseId })
        vm.onUndoRemove()
        assertEquals(listOf(1L, 2L), rig.store.state!!.entries.map { it.exerciseId })
    }

    @Test fun resume_keepsARemovedExerciseGone_evenWithNothingLoggedForIt() = runTest(main.dispatcher) {
        val rig = Rig()
        val first = viewModel(rig, listOf(plan(bench), plan(fly), plan(press)))
        first.onRemoveExercise(1)
        assertEquals(listOf("Barbell Bench Press", "Overhead Press"), first.names())

        // Process death: a NEW view model resumes the same workout from the stored state.
        rig.workouts.unfinished = UnfinishedWorkout(1L, "Push", 1L, 0L, 0, null)
        val resumed = viewModel(rig, listOf(plan(bench), plan(fly), plan(press)), resumeId = 1L)
        assertEquals(listOf("Barbell Bench Press", "Overhead Press"), resumed.names())
        // The snapshot is still the ORIGINAL day, so the summary can tell what changed.
        assertEquals(3, rig.store.state!!.snapshot.size)
    }

    @Test fun resume_afterRemovingEveryExercise_showsAnEmptySession() = runTest(main.dispatcher) {
        val rig = Rig()
        viewModel(rig, listOf(plan(bench))).onRemoveExercise(0)
        rig.workouts.unfinished = UnfinishedWorkout(1L, "Push", 1L, 0L, 0, null)
        val resumed = viewModel(rig, listOf(plan(bench)), resumeId = 1L)
        assertTrue(resumed.uiState.value.exercises.isEmpty())
        assertFalse(resumed.uiState.value.canFinish)
    }

    @Test fun resume_keepsAddedAndSwappedExercises_withTheirTemplateNames() = runTest(main.dispatcher) {
        val rig = Rig()
        val first = viewModel(rig, listOf(plan(bench), plan(fly)), extra = listOf(pecDeck, curl))
        first.addExercises(listOf(curl))
        first.onSwapRequested(1)
        first.onSwapSelect(pecDeck)
        first.onSwapConfirm()
        assertEquals(listOf("Barbell Bench Press", "Pec Deck", "Dumbbell Curl"), first.names())
        assertEquals(
            listOf(
                SessionEntry(1, "Barbell Bench Press", "Barbell Bench Press"),
                SessionEntry(4, "Pec Deck", "Cable Fly"), // fills the Cable Fly slot
                SessionEntry(5, "Dumbbell Curl", null)
            ),
            rig.store.state!!.entries
        )

        rig.workouts.unfinished = UnfinishedWorkout(1L, "Push", 1L, 0L, 0, null)
        val resumed = viewModel(rig, listOf(plan(bench), plan(fly)), resumeId = 1L, extra = listOf(pecDeck, curl))
        assertEquals(listOf("Barbell Bench Press", "Pec Deck", "Dumbbell Curl"), resumed.names())
        assertEquals(rig.store.state!!.entries, resumed.uiState.value.exercises.map { SessionEntry(it.exercise.id, it.exercise.name, it.templateName) })
    }

    @Test fun swappingAnAddedExercise_staysAdded() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench)), extra = listOf(fly, pecDeck))
        vm.addExercises(listOf(fly))
        vm.onSwapRequested(1)
        vm.onSwapSelect(pecDeck)
        vm.onSwapConfirm()
        assertEquals(SessionEntry(4, "Pec Deck", null), rig.store.state!!.entries.last())
    }

    @Test fun aQuickWorkout_removesLikeAnyOther_andStoresNoRoutine() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, emptyList(), routineId = null, extra = listOf(curl))
        vm.addExercises(listOf(curl))
        vm.onRemoveExercise(0)
        assertTrue(vm.uiState.value.exercises.isEmpty())
        assertNull(rig.store.state!!.routineId)
        assertTrue(rig.store.state!!.snapshot.isEmpty())
    }

    @Test fun reorderingIsStored_butIsNotAnExerciseLevelChange() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), plan(fly), plan(press)))
        vm.onMoveExercise(0, 2)
        assertEquals(listOf(2L, 3L, 1L), rig.store.state!!.entries.map { it.exerciseId })
        assertTrue(com.autofit.domain.workout.templateDiff(rig.store.state!!.snapshot, rig.store.state!!.entries).isEmpty())
    }

    // ------------------------------------------------------------------ local only

    @Test fun removing_neverTouchesTheAiOrTheSwapCache() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), plan(fly)))
        vm.onRemoveExercise(1)
        vm.onUndoRemove()
        vm.tick(0, 1)
        vm.onRemoveExercise(0); vm.onConfirmRemove()
        assertEquals(0, rig.ai.calls)
        assertEquals(0, rig.cache.saved.size)
    }

    @Test fun discarding_theWorkout_stopsPersistingStructure() = runTest(main.dispatcher) {
        val rig = Rig()
        val vm = viewModel(rig, listOf(plan(bench), plan(fly)))
        val saves = rig.store.saves
        vm.discardWorkout()
        vm.onRemoveExercise(0)
        assertEquals(saves, rig.store.saves)
    }
}
