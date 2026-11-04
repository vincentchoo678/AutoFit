package com.autofit.domain.swap

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapCandidateSelectorTest {
    private val current = ex(1, "Barbell Bench Press", "Chest", Equipment.BARBELL, Equipment.BENCH)
    private val dbPress = ex(2, "Dumbbell Bench Press", "Chest", Equipment.DUMBBELLS, Equipment.BENCH)
    private val pushUp = ex(3, "Push-Up", "Chest")
    private val cableFly = ex(4, "Cable Fly", "Chest", Equipment.CABLE_STATION)
    private val row = ex(5, "Dumbbell Row", "Back", Equipment.DUMBBELLS)
    private val library = listOf(current, dbPress, pushUp, cableFly, row)
    private val gym = Equipment.entries.toSet()

    @Test fun keepsOnlySameMuscleGroup() {
        val names = selectSwapCandidates(current, library, gym, setOf(current.name)).map { it.name }
        assertTrue("Dumbbell Row" !in names)
        assertEquals(listOf("Cable Fly", "Dumbbell Bench Press", "Push-Up"), names)
    }

    @Test fun muscleGroupComparedCaseInsensitively() {
        val lower = ex(9, "Svend Press", "chest", Equipment.DUMBBELLS)
        assertEquals(listOf("Svend Press"), selectSwapCandidates(current, listOf(lower), gym, emptySet()).map { it.name })
    }

    @Test fun homeProfileExcludesMissingEquipment() {
        val home = setOf(Equipment.DUMBBELLS, Equipment.BENCH)
        val names = selectSwapCandidates(current, library, home, emptySet()).map { it.name }
        assertEquals(listOf("Dumbbell Bench Press", "Push-Up"), names)
    }

    @Test fun gymProfileIncludesEverything() {
        assertEquals(3, selectSwapCandidates(current, library, gym, emptySet()).size)
    }

    @Test fun bodyweightAlwaysAvailable() {
        val names = selectSwapCandidates(current, library, emptySet(), emptySet()).map { it.name }
        assertEquals(listOf("Push-Up"), names)
    }

    @Test fun excludesCurrentAndWorkoutNamesCaseInsensitively() {
        val names = selectSwapCandidates(current, library, gym, setOf("BARBELL BENCH PRESS", "push-up")).map { it.name }
        assertEquals(listOf("Cable Fly", "Dumbbell Bench Press"), names)
    }

    @Test fun sortedByNameAndCapped() {
        val many = (1..30).map { ex(100L + it, "Press %02d".format(31 - it), "Chest") }
        val result = selectSwapCandidates(current, many, gym, emptySet())
        assertEquals(AutoFitConstants.MAX_SWAP_CANDIDATES, result.size)
        assertEquals("Press 01", result.first().name)
        assertEquals(result.map { it.name }, result.map { it.name }.sortedBy { it.lowercase() })
    }

    @Test fun emptyWhenNothingQualifies() {
        assertTrue(selectSwapCandidates(current, listOf(current, row), gym, emptySet()).isEmpty())
    }
}
