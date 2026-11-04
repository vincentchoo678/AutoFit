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

    @Test fun sortedByNameWhenNothingElseDiffers_andNotCappedLocally() {
        val many = (1..30).map { ex(100L + it, "Press %02d".format(31 - it), "Chest") }
        val result = selectSwapCandidates(current, many, gym, emptySet())
        assertEquals(30, result.size) // the local list is never capped
        assertEquals("Press 01", result.first().name)
        assertEquals(result.map { it.name }, result.map { it.name }.sortedBy { it.lowercase() })
    }

    @Test fun ranking_sameKindFirst_thenSameEquipmentType_thenName() {
        val cur = current.copy(isCompound = true, equipmentType = "Barbell")
        val sameKindSameType = cur.copy(id = 10, name = "Zebra Press", equipmentType = "Barbell")
        val sameKindOtherType = cur.copy(id = 11, name = "Alpha Press", equipmentType = "Dumbbell")
        val otherKindSameType = cur.copy(id = 12, name = "Beta Fly", isCompound = false, equipmentType = "Barbell")
        val otherKindOtherType = cur.copy(id = 13, name = "Aardvark Fly", isCompound = false, equipmentType = "Cable")
        val sameKindSameType2 = cur.copy(id = 14, name = "Yak Press", equipmentType = "barbell") // type compared case-insensitively

        val names = selectSwapCandidates(
            cur, listOf(cur, otherKindOtherType, sameKindOtherType, otherKindSameType, sameKindSameType, sameKindSameType2),
            gym, setOf(cur.name)
        ).map { it.name }

        assertEquals(listOf("Yak Press", "Zebra Press", "Alpha Press", "Beta Fly", "Aardvark Fly"), names)
    }

    @Test fun ranking_isDeterministic() {
        val shuffled = library.shuffled(java.util.Random(7))
        assertEquals(
            selectSwapCandidates(current, library, gym, emptySet()).map { it.id },
            selectSwapCandidates(current, shuffled, gym, emptySet()).map { it.id }
        )
    }

    @Test fun capForAi_keepsTheTopRanked_dropsCustom_andCapsOnlyTheAiList() {
        val cur = current.copy(isCompound = true, equipmentType = "Barbell")
        // 25 weaker (isolation) matches that sort early by name, plus one late-alphabet strong match.
        val weak = (1..25).map { cur.copy(id = 200L + it, name = "A%02d Fly".format(it), isCompound = false, equipmentType = "Cable") }
        val strong = cur.copy(id = 300, name = "Zebra Press", equipmentType = "Barbell")
        val custom = cur.copy(id = 301, name = "A Custom Press", equipmentType = "Barbell", isCustom = true)
        val local = selectSwapCandidates(cur, weak + strong + custom + cur, gym, setOf(cur.name))

        assertEquals(27, local.size) // the local list keeps ALL of them
        val forAi = capForAi(local)
        assertEquals(AutoFitConstants.MAX_SWAP_CANDIDATES, forAi.size)
        assertTrue("Zebra Press" in forAi.map { it.name }) // would have been cut by an alphabetical cap
        assertTrue(forAi.none { it.isCustom })
    }

    @Test fun emptyWhenNothingQualifies() {
        assertTrue(selectSwapCandidates(current, listOf(current, row), gym, emptySet()).isEmpty())
    }
}
