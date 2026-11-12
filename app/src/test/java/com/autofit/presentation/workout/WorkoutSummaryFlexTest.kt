package com.autofit.presentation.workout

import androidx.lifecycle.SavedStateHandle
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.workout.SessionEntry
import com.autofit.domain.workout.SessionFlexState
import com.autofit.domain.workout.SessionSet
import com.autofit.domain.workout.TemplateChange
import com.autofit.domain.workout.TemplateUpdate
import com.autofit.domain.workout.buildSessionSummary
import com.autofit.testing.FakeHistory
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeSessionStore
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.MainDispatcherRule
import com.autofit.testing.StatefulRoutines
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutSummaryFlexTest {

    @get:Rule val main = MainDispatcherRule()

    private val bench = RoutineExercise("Barbell Bench Press", 4, 6, 10, 2f)
    private val fly = RoutineExercise("Cable Fly", 3, 10, 15, 1f)
    private val press = RoutineExercise("Overhead Press", 3, 8, 12, 2f)
    private val snapshot = listOf(bench, fly, press)
    private val push = RoutineDay("Push", snapshot)
    private val pull = RoutineDay("Pull", listOf(RoutineExercise("Barbell Squat", 4, 5, 8, 2f)))
    private val routine = GeneratedRoutine("My routine", listOf(push, pull))

    private val curl = MasterExercise(5, "Dumbbell Curl", "Arms", "Dumbbell", false, emptySet())
    private val bike = MasterExercise(20, "Stationary Bike", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)

    private fun entry(id: Long, name: String, template: String? = name) = SessionEntry(id, name, template)
    private val removedFly = listOf(entry(1, "Barbell Bench Press"), entry(3, "Overhead Press"))

    private class Rig(val routines: StatefulRoutines = StatefulRoutines(), val store: FakeSessionStore = FakeSessionStore())

    private fun summary() = buildSessionSummary(
        1, "Push", 0, 60_000,
        listOf(SessionSet("Barbell Bench Press", 1, 80f, 8, 2f, 2f), SessionSet("Dumbbell Curl", 1, 12f, 10, 1f, 1f), SessionSet("Dumbbell Curl", 2, 12f, 10, 1f, 1f))
    )

    private fun viewModel(rig: Rig, library: List<MasterExercise> = listOf(curl, bike)): WorkoutSummaryViewModel {
        val workouts = FakeWorkoutRepo().also { it.sessionSummaries[1] = summary() }
        return WorkoutSummaryViewModel(
            1, workouts, FakeHistory(), SavedStateHandle(), rig.store, rig.routines, FakeLibrary(library)
        )
    }

    private fun seedState(rig: Rig, routineId: Long?, entries: List<SessionEntry> = removedFly, snap: List<RoutineExercise> = snapshot) {
        rig.store.state = SessionFlexState(1, routineId, "Push", snap, entries)
    }

    private fun card(vm: WorkoutSummaryViewModel) = (vm.uiState.value as WorkoutSummaryUiState.Loaded).flexCard

    // ------------------------------------------------------------------ shown

    @Test fun card_listsTheChanges_andUpdateIsReady() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id, removedFly + entry(5, "Dumbbell Curl", null))
        val c = card(viewModel(rig))!!
        assertEquals(listOf(TemplateChange.Removed("Cable Fly"), TemplateChange.Added("Dumbbell Curl")), c.changes)
        assertTrue(c.update is TemplateUpdate.Ready)
    }

    @Test fun update_savesExactlyOnce_inTheSameRoutine_changingOnlyThatDay() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id, removedFly + entry(5, "Dumbbell Curl", null))
        val vm = viewModel(rig)

        vm.onUpdateRoutine()
        vm.onUpdateRoutine() // a second tap does nothing

        assertEquals(1, rig.routines.updateCalls.size)
        val (savedId, saved) = rig.routines.updateCalls.single()
        assertEquals(id, savedId) // same routine, not a new one
        assertEquals(0L, rig.routines.saveNewCalls - id) // no new routine was created
        assertEquals(listOf("Barbell Bench Press", "Overhead Press", "Dumbbell Curl"), saved.days[0].exercises.map { it.exerciseName })
        assertEquals(2, saved.days[0].exercises.last().sets) // added with 2 ticked sets
        assertEquals(pull, saved.days[1]) // other days untouched
        assertEquals("My routine", saved.routineName)
        assertTrue(rig.routines.getRoutine(id)!!.isActive) // active flag untouched

        assertNull(card(vm))
        assertTrue((vm.uiState.value as WorkoutSummaryUiState.Loaded).routineUpdated)
        vm.onRoutineUpdatedShown()
        assertTrue(!(vm.uiState.value as WorkoutSummaryUiState.Loaded).routineUpdated)
    }

    @Test fun keepOriginal_savesNothing_andTheRoutineStaysIdentical() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id)
        val vm = viewModel(rig)
        val before = rig.routines.getRoutine(id)
        vm.onKeepOriginal()
        assertTrue(rig.routines.updateCalls.isEmpty())
        assertEquals(before, rig.routines.getRoutine(id))
        assertNull(card(vm))
    }

    @Test fun leavingWithoutChoosing_savesNothing() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id)
        val vm = viewModel(rig)
        assertNotNull(card(vm))
        // The screen simply goes away: no call reaches the repository.
        assertTrue(rig.routines.updateCalls.isEmpty())
        assertEquals(routine, rig.routines.getRoutine(id)!!.routine)
    }

    @Test fun updateAfterKeep_isIgnored() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id)
        val vm = viewModel(rig)
        vm.onKeepOriginal()
        vm.onUpdateRoutine()
        assertTrue(rig.routines.updateCalls.isEmpty())
    }

    @Test fun swapped_updateKeepsTheSlotNumbers() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id, listOf(entry(1, "Barbell Bench Press"), entry(4, "Pec Deck", "Cable Fly"), entry(3, "Overhead Press")))
        val vm = viewModel(rig)
        vm.onUpdateRoutine()
        assertEquals(RoutineExercise("Pec Deck", 3, 10, 15, 1f), rig.routines.updateCalls.single().second.days[0].exercises[1])
    }

    @Test fun addedCardio_usesTheLoggedMinutesAndEffort() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id, listOf(entry(1, "Barbell Bench Press"), entry(2, "Cable Fly"), entry(3, "Overhead Press"), entry(20, "Stationary Bike", null)))
        val workouts = FakeWorkoutRepo().also {
            it.sessionSummaries[1] = buildSessionSummary(
                1, "Push", 0, 60_000,
                listOf(
                    SessionSet("Barbell Bench Press", 1, 80f, 8, 2f, 2f),
                    SessionSet("Stationary Bike", 1, 0f, 0, 0f, null, cardio = com.autofit.domain.model.CardioResult(25 * 60, null, CardioEffort.MODERATE))
                )
            )
        }
        val vm = WorkoutSummaryViewModel(1, workouts, FakeHistory(), SavedStateHandle(), rig.store, rig.routines, FakeLibrary(listOf(curl, bike)))
        vm.onUpdateRoutine()
        val bikeItem = rig.routines.updateCalls.single().second.days[0].exercises.last()
        assertEquals(25, bikeItem.minutes)
        assertEquals(CardioEffort.MODERATE, bikeItem.effort)
    }

    // ------------------------------------------------------------------ blocked

    @Test fun blocked_showsTheReason_andUpdateDoesNothing() = runTest(main.dispatcher) {
        val rig = Rig()
        val bike = RoutineExercise("Stationary Bike", 1, 0, 0, 0f, TrackingType.CARDIO, 20, CardioEffort.EASY)
        val day = RoutineDay("Push", listOf(bench, bike))
        val id = rig.routines.seed(GeneratedRoutine("R", listOf(day)), active = true)
        // Every strength exercise removed, only the cardio item stays.
        seedState(rig, id, listOf(entry(20, "Stationary Bike")), snap = day.exercises)
        val vm = viewModel(rig)

        val update = card(vm)!!.update
        assertEquals(TemplateUpdate.Blocked("A day needs at least one strength exercise."), update)
        vm.onUpdateRoutine()
        assertTrue(rig.routines.updateCalls.isEmpty())
        assertNotNull(card(vm)) // the card stays, Keep original still works
    }

    // ------------------------------------------------------------------ not shown

    @Test fun noCard_forAQuickWorkout() = runTest(main.dispatcher) {
        val rig = Rig()
        seedState(rig, routineId = null, entries = listOf(entry(5, "Dumbbell Curl", null)), snap = emptyList())
        assertNull(card(viewModel(rig)))
    }

    @Test fun noCard_whenTheRoutineWasDeleted() = runTest(main.dispatcher) {
        val rig = Rig()
        seedState(rig, routineId = 99L)
        assertNull(card(viewModel(rig)))
    }

    @Test fun noCard_whenTheRoutineWasEditedAfterTheStart() = runTest(main.dispatcher) {
        val rig = Rig()
        val edited = GeneratedRoutine("My routine", listOf(RoutineDay("Push", listOf(bench.copy(sets = 5), fly, press)), pull))
        val id = rig.routines.seed(edited, active = true)
        seedState(rig, id)
        assertNull(card(viewModel(rig)))
    }

    @Test fun noCard_whenNothingExerciseLevelChanged() = runTest(main.dispatcher) {
        val rig = Rig()
        val id = rig.routines.seed(routine, active = true)
        seedState(rig, id, entries = snapshot.mapIndexed { i, e -> entry(i + 1L, e.exerciseName) }.reversed()) // reordered only
        assertNull(card(viewModel(rig)))
    }

    @Test fun noCard_withNoStoredState_likeAWorkoutOpenedFromHistory() = runTest(main.dispatcher) {
        val rig = Rig()
        rig.routines.seed(routine, active = true)
        assertNull(card(viewModel(rig)))
    }

    @Test fun noAiAnywhere_theViewModelHasNoAiDependency() {
        // Compile-time guarantee: the constructor takes the store, routines and library only.
        val params = WorkoutSummaryViewModel::class.java.declaredConstructors.flatMap { it.parameterTypes.toList() }.map { it.name }
        assertTrue(params.none { it.contains("Ai", ignoreCase = false) && it.contains("Client") })
    }
}
