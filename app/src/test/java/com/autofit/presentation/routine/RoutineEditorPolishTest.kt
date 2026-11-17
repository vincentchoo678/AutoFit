package com.autofit.presentation.routine

import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.presentation.common.horizontalDragTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** routine-editor-polish spec: titles, reminders, picker rules, detail line, day move. */
class RoutineEditorPolishTest {

    private fun routine(vararg days: RoutineDay) = GeneratedRoutine("R", days.toList())
    private fun day(name: String, vararg ex: String) =
        RoutineDay(name, ex.map { RoutineExercise(it, 3, 8, 12, 2f) })

    // ---- 1.4 detail line ----
    @Test fun detailLine_cardioSaysCardioOnce() {
        assertEquals("Cardio", exerciseDetailLine("Cardio", "Cardio"))
        assertEquals("Cardio", exerciseDetailLine("Cardio", "cardio"))
        assertEquals("Chest, Barbell", exerciseDetailLine("Chest", "Barbell"))
        assertEquals("Chest", exerciseDetailLine("Chest", null))
        assertEquals("Barbell", exerciseDetailLine(null, "Barbell"))
        assertEquals("", exerciseDetailLine(null, null))
    }

    // ---- 1.1 / 1.2 mode ----
    @Test fun titles_perMode() {
        assertEquals("New routine", editorTitle(EditorMode.NEW))
        assertEquals("Edit routine", editorTitle(EditorMode.EDIT))
        assertEquals("Review your routine", editorTitle(EditorMode.HISTORY))
        assertTrue(RoutineEditorUiState(mode = EditorMode.HISTORY).isFromHistory)
        assertFalse(RoutineEditorUiState(mode = EditorMode.EDIT).isFromHistory)
    }

    @Test fun reminders_neverInNew_andNotForAnEmptyDraft() {
        val withExercise = routine(day("A", "Bench"))
        val empty = routine(day("A"))
        assertFalse(showGentleReminders(EditorMode.NEW, withExercise))
        assertFalse(showGentleReminders(EditorMode.EDIT, empty))
        assertFalse(showGentleReminders(EditorMode.HISTORY, routine()))
        assertTrue(showGentleReminders(EditorMode.EDIT, withExercise))
        assertTrue(showGentleReminders(EditorMode.HISTORY, withExercise))
    }

    // ---- 1.3 picker ----
    @Test fun picker_defaultsAndChipOrder() {
        assertTrue(PICKER_DEFAULT_INCLUDE_OTHER_EQUIPMENT)
        assertEquals(listOf("All", "Cardio", "Chest"), MUSCLE_FILTERS.take(3))
        assertEquals(8, MUSCLE_FILTERS.size)
    }

    @Test fun picker_typingIntoAnEmptyBoxWidensToAll_butLaterTypingKeepsTheChip() {
        assertEquals("All", groupAfterQueryChange("", "W", "Back"))
        assertEquals("Chest", groupAfterQueryChange("W", "Wa", "Chest")) // user tapped a chip after typing
        assertEquals("Back", groupAfterQueryChange("", "", "Back"))
        assertEquals("Back", groupAfterQueryChange("Walk", "", "Back"))
    }

    // ---- 1.5 day move ----
    @Test fun selectionFollowsTheMovedDay() {
        assertEquals(0, selectionAfterDayMove(from = 2, to = 0, dayCount = 3, current = 2))
        assertEquals(2, selectionAfterDayMove(from = 0, to = 2, dayCount = 3, current = 0))
    }

    @Test fun selectionShiftsWhenAnotherDayIsMovedAcrossIt() {
        assertEquals(1, selectionAfterDayMove(from = 2, to = 0, dayCount = 3, current = 0)) // Day 1 slid right
        assertEquals(0, selectionAfterDayMove(from = 0, to = 2, dayCount = 3, current = 1)) // Day 2 slid left
        assertEquals(3, selectionAfterDayMove(from = 0, to = 2, dayCount = 4, current = 3)) // untouched
    }

    @Test fun outOfRangeMove_isANoOp() {
        assertEquals(1, selectionAfterDayMove(from = 1, to = 5, dayCount = 3, current = 1))
        assertEquals(1, selectionAfterDayMove(from = -1, to = 0, dayCount = 3, current = 1))
    }

    // ---- horizontal drag target ----
    private val widths = listOf(100f, 100f, 100f)

    @Test fun dragTarget_staysUntilTheMidpointIsCrossed() {
        assertEquals(1, horizontalDragTarget(1, 0f, widths, 8f))
        assertEquals(1, horizontalDragTarget(1, 50f, widths, 8f))
    }

    @Test fun dragTarget_movesLeftAndRight() {
        assertEquals(0, horizontalDragTarget(2, -230f, widths, 8f))
        assertEquals(1, horizontalDragTarget(2, -120f, widths, 8f))
        assertEquals(2, horizontalDragTarget(0, 230f, widths, 8f))
        assertEquals(0, horizontalDragTarget(0, -500f, widths, 8f)) // cannot go before the first
        assertEquals(2, horizontalDragTarget(0, 900f, widths, 8f)) // cannot go past the last
    }
}
