package com.autofit.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EquipmentAvailabilityTest {

    private fun exercise(name: String, vararg required: Equipment) = MasterExercise(
        id = 1,
        name = name,
        primaryMuscleGroup = "Chest",
        equipmentType = "Test",
        isCompound = true,
        requiredEquipment = required.toSet()
    )

    private fun profile(location: TrainingLocation, home: Set<Equipment>) = UserProfile(
        experienceLevel = ExperienceLevel.SOME,
        primaryGoal = TrainingGoal.HYPERTROPHY,
        daysPerWeek = 4,
        trainingLocation = location,
        homeEquipment = home
    )

    @Test
    fun bodyweightExercise_isAvailableWithNoEquipment() {
        assertTrue(exercise("Push-Up").isAvailableWith(emptySet()))
    }

    @Test
    fun dumbbellBenchPress_needsBothDumbbellsAndBench() {
        val press = exercise("Dumbbell Bench Press", Equipment.DUMBBELLS, Equipment.BENCH)

        assertFalse(press.isAvailableWith(emptySet()))
        assertFalse(press.isAvailableWith(setOf(Equipment.DUMBBELLS)))
        assertFalse(press.isAvailableWith(setOf(Equipment.BENCH)))
        assertTrue(press.isAvailableWith(setOf(Equipment.DUMBBELLS, Equipment.BENCH)))
        assertTrue(press.isAvailableWith(setOf(Equipment.DUMBBELLS, Equipment.BENCH, Equipment.KETTLEBELL)))
    }

    @Test
    fun pullUp_needsPullUpBar() {
        val pullUp = exercise("Pull-Up", Equipment.PULL_UP_BAR)

        assertFalse(pullUp.isAvailableWith(emptySet()))
        assertFalse(pullUp.isAvailableWith(setOf(Equipment.RESISTANCE_BANDS)))
        assertTrue(pullUp.isAvailableWith(setOf(Equipment.PULL_UP_BAR)))
    }

    @Test
    fun gym_availableEquipmentContainsEveryEquipmentValue() {
        // Home ticks must not narrow a GYM profile.
        val gym = profile(TrainingLocation.GYM, home = setOf(Equipment.DUMBBELLS))
        // Everything except the pool: a gym is not assumed to have one.
        assertEquals(Equipment.entries.toSet() - Equipment.POOL, gym.availableEquipment)
    }

    @Test
    fun pool_isASeparateTickForGymAndHome() {
        assertTrue(Equipment.POOL in profile(TrainingLocation.GYM, emptySet()).copy(hasPool = true).availableEquipment)
        assertTrue(Equipment.POOL in profile(TrainingLocation.HOME, emptySet()).copy(hasPool = true).availableEquipment)
        assertFalse(Equipment.POOL in profile(TrainingLocation.HOME, emptySet()).availableEquipment)
        // A stray POOL token in the home list does not count without the tick.
        assertFalse(Equipment.POOL in profile(TrainingLocation.HOME, setOf(Equipment.POOL)).availableEquipment)
    }

    @Test
    fun home_availableEquipmentIsExactlyHomeEquipment() {
        val ticked = setOf(Equipment.DUMBBELLS, Equipment.PULL_UP_BAR)
        assertEquals(ticked, profile(TrainingLocation.HOME, ticked).availableEquipment)
        assertEquals(emptySet<Equipment>(), profile(TrainingLocation.HOME, emptySet()).availableEquipment)
    }
}
