package com.autofit.data.local

import com.autofit.data.local.entity.MasterExerciseSeedData
import com.autofit.data.local.entity.TrackingTypeDb
import com.autofit.data.mapper.parseEquipmentSet
import com.autofit.data.mapper.toDomain
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.isAvailableWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val allowed = setOf("Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Cardio")
        seed.forEach { assertTrue("${it.name} has muscle '${it.primaryMuscleGroup}'", it.primaryMuscleGroup in allowed) }
    }

    @Test
    fun libraryKeepsTheOriginal84_andHasGrownToAtLeast160() {
        // Only ADD: history and routines reference exercises, and the seed sync matches by name.
        val original84 = listOf(
            "Barbell Bench Press",
            "Dumbbell Bench Press",
            "Incline Dumbbell Press",
            "Push-Up",
            "Cable Fly",
            "Barbell Row",
            "Lat Pulldown",
            "Pull-Up",
            "Seated Cable Row",
            "Deadlift",
            "Barbell Squat",
            "Leg Press",
            "Romanian Deadlift",
            "Walking Lunge",
            "Leg Extension",
            "Leg Curl",
            "Overhead Press",
            "Dumbbell Shoulder Press",
            "Lateral Raise",
            "Face Pull",
            "Barbell Curl",
            "Dumbbell Curl",
            "Triceps Pushdown",
            "Close-Grip Bench Press",
            "Plank",
            "Hanging Leg Raise",
            "Cable Crunch",
            "Bodyweight Squat",
            "Reverse Lunge",
            "Bulgarian Split Squat",
            "Glute Bridge",
            "Single-Leg Glute Bridge",
            "Standing Calf Raise",
            "Pike Push-Up",
            "Diamond Push-Up",
            "Decline Push-Up",
            "Superman",
            "Dead Bug",
            "Bicycle Crunch",
            "Mountain Climber",
            "Side Plank",
            "Lying Leg Raise",
            "Bench Dip",
            "Dumbbell Row",
            "Goblet Squat",
            "Dumbbell Romanian Deadlift",
            "Dumbbell Floor Press",
            "Dumbbell Fly",
            "Hammer Curl",
            "Overhead Triceps Extension",
            "Rear Delt Fly",
            "Dumbbell Shrug",
            "Arnold Press",
            "Dumbbell Calf Raise",
            "Dumbbell Bulgarian Split Squat",
            "Dumbbell Step-Up",
            "Dumbbell Hip Thrust",
            "Incline Dumbbell Curl",
            "Dumbbell Skull Crusher",
            "Chin-Up",
            "Hanging Knee Raise",
            "Incline Barbell Bench Press",
            "Front Squat",
            "Barbell Hip Thrust",
            "Lying Barbell Triceps Extension",
            "Band Pull-Apart",
            "Band Row",
            "Band Chest Press",
            "Band Biceps Curl",
            "Band Triceps Pushdown",
            "Kettlebell Swing",
            "Kettlebell Goblet Squat",
            "Kettlebell Overhead Press",
            "Machine Chest Press",
            "Pec Deck",
            "Machine Shoulder Press",
            "Machine Row",
            "Hack Squat",
            "Seated Calf Raise",
            "Cable Lateral Raise",
            "Cable Curl",
            "Overhead Cable Triceps Extension",
            "Straight-Arm Pulldown",
            "Cable Pull-Through"
        )
        assertEquals(original84, seed.take(84).map { it.name })
        assertTrue("library has ${seed.size} exercises", seed.size >= AutoFitConstants.LIBRARY_MIN_SIZE)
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

    // ---- Coverage per equipment profile (v8 library expansion) ----

    private val majorGroups = listOf("Chest", "Back", "Shoulders", "Arms", "Legs", "Core")
    // Biceps and triceps live under "Arms"; quads, hamstrings and glutes under "Legs".

    private fun assertCoverage(profileName: String, owned: Set<Equipment>, minimum: Int) {
        val available = domain.filter { it.isAvailableWith(owned) }
        majorGroups.forEach { group ->
            val n = available.count { it.primaryMuscleGroup == group }
            assertTrue("$profileName: $group has $n, needs $minimum", n >= minimum)
        }
    }

    @Test
    fun coverage_bodyweightOnly() =
        assertCoverage("bodyweight only", emptySet(), AutoFitConstants.MIN_EXERCISES_PER_GROUP_BODYWEIGHT)

    @Test
    fun coverage_bandsOnly() =
        assertCoverage("bands only", setOf(Equipment.RESISTANCE_BANDS), AutoFitConstants.MIN_EXERCISES_PER_GROUP_BANDS)

    @Test
    fun coverage_dumbbellsOnly() =
        assertCoverage("dumbbells only", setOf(Equipment.DUMBBELLS), AutoFitConstants.MIN_EXERCISES_PER_GROUP_DUMBBELLS)

    @Test
    fun coverage_fullGym() =
        assertCoverage("full gym", Equipment.GYM_ALL, AutoFitConstants.MIN_EXERCISES_PER_GROUP_GYM)

    // ---- Cardio ----

    private val cardioDomain get() = domain.filter { it.isCardio }

    @Test
    fun cardio_onlyCardioRowsUseTheCardioGroup_andViceVersa() {
        seed.forEach {
            val isCardioGroup = it.primaryMuscleGroup == "Cardio"
            assertEquals("${it.name}: group Cardio <=> trackingType CARDIO", isCardioGroup, it.trackingType == TrackingTypeDb.CARDIO)
        }
    }

    @Test
    fun cardio_everyProfileHasAtLeastFourOptions() {
        val profiles = mapOf(
            "no equipment" to emptySet(),
            "bands only" to setOf(Equipment.RESISTANCE_BANDS),
            "dumbbells only" to setOf(Equipment.DUMBBELLS),
            "full gym" to Equipment.GYM_ALL,
            "home with all cardio machines" to Equipment.CARDIO_OPTIONS.toSet()
        )
        profiles.forEach { (name, owned) ->
            val n = cardioDomain.count { it.isAvailableWith(owned) }
            assertTrue("$name has $n cardio options, needs ${AutoFitConstants.MIN_CARDIO_OPTIONS}", n >= AutoFitConstants.MIN_CARDIO_OPTIONS)
        }
    }

    @Test
    fun cardio_noEquipmentProfileOnlySeesOutdoorAndBodyweightCardio() {
        val names = cardioDomain.filter { it.isAvailableWith(emptySet()) }.map { it.name }.toSet()
        assertTrue("Walking" in names && "Outdoor Run" in names)
        assertFalse("Treadmill Run" in names || "Stationary Bike" in names || "Swimming" in names)
    }

    @Test
    fun cardio_gymHasMachinesButNotThePoolUnlessTicked() {
        val gym = cardioDomain.filter { it.isAvailableWith(Equipment.GYM_ALL) }.map { it.name }.toSet()
        assertTrue("Treadmill Run" in gym && "Rowing Machine" in gym)
        assertFalse("Swimming" in gym)
        assertTrue(cardioDomain.single { it.name == "Swimming" }.isAvailableWith(Equipment.GYM_ALL + Equipment.POOL))
    }

    @Test
    fun cardio_seedNamesAreUnique_andOriginalsAreNotRenamed() {
        val names = seed.map { it.name.lowercase() }
        assertEquals(names.size, names.toSet().size)
        assertTrue(seed.size >= AutoFitConstants.LIBRARY_MIN_SIZE + 22)
    }

    @Test
    fun equipmentTypesAreKnownValues() {
        val known = setOf("Barbell", "Dumbbell", "Bodyweight", "Cable", "Machine", "Band", "Kettlebell", "Cardio")
        seed.forEach { assertTrue("${it.name} has equipment type '${it.equipmentType}'", it.equipmentType in known) }
    }
}
