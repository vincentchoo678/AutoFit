package com.autofit.presentation.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** set-weight-fill spec: the grey weight shown in later rows. */
class GhostWeightTest {

    private fun row(n: Int, kg: String, done: Boolean = false) =
        SetRowUiState(rowId = n.toLong(), setNumber = n, kgText = kg, repsText = "8", rirText = "2", isDone = done)

    @Test fun setOneTyped_giveSetsTwoAndThreeTheGhost() {
        val rows = listOf(row(1, "12"), row(2, ""), row(3, ""))
        assertEquals("12", ghostWeightFor(rows, 2))
        assertEquals("12", ghostWeightFor(rows, 3))
    }

    @Test fun setTwoTypedDifferently_setThreeFollowsSetTwo() {
        val rows = listOf(row(1, "12"), row(2, "14"), row(3, ""))
        assertEquals("14", ghostWeightFor(rows, 3))
        assertEquals(2, ghostSourceFor(rows, 3)?.setNumber)
    }

    @Test fun ownTextPresent_isNull() {
        assertNull(ghostWeightFor(listOf(row(1, "12"), row(2, "14")), 2))
    }

    @Test fun doneRow_isNull() {
        assertNull(ghostWeightFor(listOf(row(1, "12", done = true), row(2, "", done = true)), 2))
    }

    @Test fun tickedEarlierRowStillCounts() {
        assertEquals("12", ghostWeightFor(listOf(row(1, "12", done = true), row(2, "")), 2))
    }

    @Test fun nothingAbove_isNull() {
        assertNull(ghostWeightFor(listOf(row(1, ""), row(2, "")), 1))
        assertNull(ghostWeightFor(listOf(row(1, ""), row(2, "")), 2))
    }

    @Test fun setOneCleared_removesTheGhostsBelow() {
        assertNull(ghostWeightFor(listOf(row(1, ""), row(2, ""), row(3, "")), 3))
    }

    @Test fun unknownSet_isNull() {
        assertNull(ghostWeightFor(listOf(row(1, "12")), 5))
    }
}
