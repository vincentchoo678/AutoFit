package com.autofit.data.local

import com.autofit.data.local.entity.MasterExerciseSeedData
import com.autofit.data.mapper.parseEquipmentSet
import com.autofit.data.mapper.toDomain
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.isAvailableWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterExerciseSeedDataTest {

    private val seed = MasterExerciseSeedData.seedExercises
    private val domain = seed.map { it.toDomain() }

    private fun requirementsOf(name: String): Set<Equipment> =
        domain.single { it.name == name }.requiredEquipment

    @Test
    fun namesAreUniqueCaseInsensitive() {
        val lower = seed.map { it.name.lowercase() }
        assertEquals("Duplicate names: ${lower.groupBy { it }.filter { it.value.size > 1 }.keys}", lower.size, lower.toSet().size)
    }

    @Test
    fun noBlankFields() {
        seed.forEach {
            assertTrue("blank name", it.name.isNotBlank())
            assertTrue("blank muscle for ${it.name}", it.primaryMuscleGroup.isNotBlank())
            assertTrue("blank equipmentType for ${it.name}", it.equipmentType.isNotBlank())
        }
    }

    @Test
    fun everyRequirementTokenIsKnown() {
        // A typo in the seed table would otherwise be silently dropped and make the exercise bodyweight.
        seed.forEach { row ->
            val tokens = row.requiredEquipment.split(",").filter { it.isNotBlank() }
            assertEquals("unknown token in ${row.name}: '${row.requiredEquipment}'",
                tokens.size, parseEquipmentSet(row.requiredEquipment).size)
        }
    }

    @Test
    fun everyMuscleGroupIsAllowed() {
        val allowed = setOf("Chest", "Back", "Legs", "Shoulders", "Arms", "Core")
        seed.forEach { assertTrue("${it.name} has muscle '${it.primaryMuscleGroup}'", it.primaryMuscleGroup in allowed) }
    }

    @Test
    fun libraryHas84ExercisesIncludingTheOriginal27() {
        assertEquals(84, seed.size)
        val original27 = listOf(
            "Barbell Bench Press", "Dumbbell Bench Press", "Incline Dumbbell Press", "Push-Up", "Cable Fly",
            "Barbell Row", "Lat Pulldown", "Pull-Up", "Seated Cable Row", "Deadlift",
            "Barbell Squat", "Leg Press", "Romanian Deadlift", "Walking Lunge", "Leg Extension", "Leg Curl",
            "Overhead Press", "Dumbbell Shoulder Press", "Lateral Raise", "Face Pull",
            "Barbell Curl", "Dumbbell Curl", "Triceps Pushdown", "Close-Grip Bench Press",
            "Plank", "Hanging Leg Raise", "Cable Crunch"
        )
        // Exact names: workout history references these rows, which are updated by name.
        assertEquals(original27, seed.take(27).map { it.name })
    }

    @Test
    fun bodyweightOnly_coversEveryMainMuscleGroup() {
        val bodyweight = domain.filter { it.isAvailableWith(emptySet()) }
        fun count(muscle: String) = bodyweight.count { it.primaryMuscleGroup == muscle }

        assertTrue("Legs: ${count("Legs")}", count("Legs") >= 3)
        assertTrue("Core: ${count("Core")}", count("Core") >= 3)
        assertTrue("Chest: ${count("Chest")}", count("Chest") >= 1)
        assertTrue("Shoulders: ${count("Shoulders")}", count("Shoulders") >= 1)
    }

    @Test
    fun seedTags_matchTheSpecForKeyExercises() {
        assertEquals(setOf(Equipment.DUMBBELLS, Equipment.BENCH), requirementsOf("Dumbbell Bench Press"))
        assertEquals(setOf(Equipment.PULL_UP_BAR), requirementsOf("Pull-Up"))
        assertEquals(emptySet<Equipment>(), requirementsOf("Push-Up"))
    }
}
