package com.autofit.presentation.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.testing.FakeCloudAi
import com.autofit.testing.FakeHistory
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeSettings
import com.autofit.testing.MainDispatcherRule
import com.autofit.testing.StatefulRoutines
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Dropping a routine card on a folder / "My routines": the move, the no-ops and Undo. Fakes only. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoutineDropViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private fun routine(name: String) = GeneratedRoutine(name, listOf(RoutineDay("Day 1", listOf(RoutineExercise("Squat", 3, 6, 10, 2f)))))

    private fun vm(store: StatefulRoutines) =
        RoutineViewModel(FakeCloudAi(com.autofit.domain.model.AiOutcome.Failure(com.autofit.domain.model.AiFailureReason.UNKNOWN, "x")), FakeLibrary(), store, FakeHistory(), FakeSettings())

    private suspend fun folderIdOf(store: StatefulRoutines, routineId: Long) = store.getRoutine(routineId)?.folderId

    @Test fun dropOnAnotherFolder_movesIt_andOffersUndo() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val id = store.seed(routine("A"), active = false)
        val folder = store.createFolder("Upper Lower")
        val vm = vm(store)

        assertTrue(vm.dropRoutine(id, folder))

        assertEquals(folder, folderIdOf(store, id))
        val move = vm.uiState.value.lastMove!!
        assertEquals("A", move.name)
        assertEquals("Upper Lower", move.targetName)
        assertNull(move.previousFolderId)
    }

    @Test fun undo_putsItBackInTheFolderItCameFrom() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val id = store.seed(routine("A"), active = false)
        val a = store.createFolder("A")
        val b = store.createFolder("B")
        store.moveRoutine(id, a)
        val vm = vm(store)

        assertTrue(vm.dropRoutine(id, b))
        assertEquals(b, folderIdOf(store, id))
        vm.undoMove()

        assertEquals(a, folderIdOf(store, id)) // back to A, not to "no folder"
        assertNull(vm.uiState.value.lastMove)
    }

    @Test fun dropOnMyRoutines_unfilesIt_andUndoRefilesIt() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val id = store.seed(routine("A"), active = false)
        val folder = store.createFolder("F")
        store.moveRoutine(id, folder)
        val vm = vm(store)

        assertTrue(vm.dropRoutine(id, null))
        assertNull(folderIdOf(store, id))
        assertEquals("My routines", vm.uiState.value.lastMove?.targetName)

        vm.undoMove()
        assertEquals(folder, folderIdOf(store, id))
    }

    @Test fun dropOnItsOwnFolder_doesNothing() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val id = store.seed(routine("A"), active = false)
        val folder = store.createFolder("F")
        store.moveRoutine(id, folder)
        val vm = vm(store)

        assertFalse(vm.dropRoutine(id, folder))

        assertEquals(folder, folderIdOf(store, id))
        assertNull(vm.uiState.value.lastMove) // no snackbar for a no-op
    }

    @Test fun dropOfAnUnfiledRoutineOnMyRoutines_doesNothing() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val id = store.seed(routine("A"), active = false)
        val vm = vm(store)
        assertFalse(vm.dropRoutine(id, null))
        assertNull(vm.uiState.value.lastMove)
    }

    @Test fun dropOfAnUnknownRoutine_doesNothing() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val folder = store.createFolder("F")
        val vm = vm(store)
        assertFalse(vm.dropRoutine(routineId = 999, targetFolderId = folder))
        assertNull(vm.uiState.value.lastMove)
    }

    @Test fun theUndoOffer_endsAfterRemoveUndoMs() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val id = store.seed(routine("A"), active = false)
        val folder = store.createFolder("F")
        val vm = vm(store)

        vm.dropRoutine(id, folder)
        assertTrue(vm.uiState.value.lastMove != null)
        advanceTimeBy(AutoFitConstants.REMOVE_UNDO_MS - 1)
        assertTrue(vm.uiState.value.lastMove != null)
        advanceTimeBy(2)
        assertNull(vm.uiState.value.lastMove)
        assertEquals(folder, folderIdOf(store, id)) // the move itself stays
    }

    @Test fun aSecondDrop_replacesTheUndoOffer_andTheOldTimerDoesNotClearTheNewOne() = runTest(main.dispatcher) {
        val store = StatefulRoutines()
        val one = store.seed(routine("One"), active = false)
        val two = store.seed(routine("Two"), active = false)
        val folder = store.createFolder("F")
        val vm = vm(store)

        vm.dropRoutine(one, folder)
        advanceTimeBy(AutoFitConstants.REMOVE_UNDO_MS - 1000)
        vm.dropRoutine(two, folder)
        advanceTimeBy(1500) // the first move's timer has run out now, the second one's has not
        assertEquals("Two", vm.uiState.value.lastMove?.name)

        vm.undoMove() // undoes the LAST move only
        assertEquals(folder, folderIdOf(store, one))
        assertNull(folderIdOf(store, two))
    }
}
