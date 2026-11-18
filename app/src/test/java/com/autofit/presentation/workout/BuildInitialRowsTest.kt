package com.autofit.presentation.workout

import com.autofit.domain.model.PreviousSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BuildInitialRowsTest {

    private val previous = listOf(
        PreviousSet(setNumber = 1, weightKg = 40f, reps = 10, rirAchieved = 2f),
        PreviousSet(setNumber = 2, weightKg = 42.5f, reps = 9, rirAchieved = 1f)
    )

    @Test fun `creates one row per target set numbered from one`() {
        val rows = buildInitialRows(3, null, null, 8, 2f, emptyList())
        assertEquals(listOf(1, 2, 3), rows.map { it.setNumber })
        assertFalse(rows.any { it.isDone })
    }

    @Test fun `recommended values win over previous session`() {
        val rows = buildInitialRows(2, 45f, 8, 6, 2f, previous)
        assertEquals(listOf("45", "45"), rows.map { it.kgText })
        assertEquals(listOf("8", "8"), rows.map { it.repsText })
    }

    @Test fun `falls back to previous session per set number`() {
        val rows = buildInitialRows(3, null, null, 6, 2f, previous)
        assertEquals(listOf("40", "42.5", ""), rows.map { it.kgText })
        assertEquals(listOf("10", "9", "6"), rows.map { it.repsText })
    }

    @Test fun `falls back to rep range low and blank kg without any history`() {
        val rows = buildInitialRows(2, null, null, 8, 2f, emptyList())
        assertEquals(listOf("", ""), rows.map { it.kgText })
        assertEquals(listOf("8", "8"), rows.map { it.repsText })
    }

    @Test fun `recommended weight and previous reps can mix`() {
        val rows = buildInitialRows(2, 50f, null, 6, 2f, previous)
        assertEquals(listOf("50", "50"), rows.map { it.kgText })
        assertEquals(listOf("10", "9"), rows.map { it.repsText })
    }

    @Test fun `floats have no trailing zero`() {
        val rows = buildInitialRows(1, 42.5f, 8, 8, 1.5f, emptyList())
        assertEquals("42.5", rows[0].kgText)
        assertEquals("1.5", rows[0].rirText)
        assertEquals("40", buildInitialRows(1, 40f, 8, 8, 2f, emptyList())[0].kgText)
    }

    @Test fun `rir starts at the target`() {
        val rows = buildInitialRows(2, null, null, 8, 2f, previous)
        assertEquals(listOf("2", "2"), rows.map { it.rirText })
    }

    @Test fun `previous set is attached to the matching row only`() {
        val rows = buildInitialRows(3, null, null, 8, 2f, previous)
        assertEquals(previous[0], rows[0].previous)
        assertEquals(previous[1], rows[1].previous)
        assertNull(rows[2].previous)
    }

    @Test fun `prescribed values are stamped when the app recommended something`() {
        val rows = buildInitialRows(2, 45f, 8, 6, 2f, previous)
        assertEquals(listOf<Float?>(45f, 45f), rows.map { it.prescribedKg })
        assertEquals(listOf<Int?>(8, 8), rows.map { it.prescribedReps })
    }

    @Test fun `a Previous-only prefill (first time exercise) is not a prescription`() {
        val rows = buildInitialRows(2, null, null, 6, 2f, previous)
        assertEquals(listOf<Float?>(null, null), rows.map { it.prescribedKg })
        assertEquals(listOf<Int?>(null, null), rows.map { it.prescribedReps })
    }

    @Test fun `a reps-only recommendation stamps reps and no weight when none is known`() {
        val rows = buildInitialRows(1, null, 10, 6, 2f, emptyList())
        assertNull(rows[0].prescribedKg)
        assertEquals(10, rows[0].prescribedReps)
    }
}
