package com.autofit.data.mapper

import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileMappersTest {

    private fun profile(
        level: ExperienceLevel = ExperienceLevel.BEGINNER,
        goal: TrainingGoal = TrainingGoal.HYPERTROPHY,
        location: TrainingLocation = TrainingLocation.GYM,
        home: Set<Equipment> = emptySet()
    ) = UserProfile(
        experienceLevel = level,
        primaryGoal = goal,
        daysPerWeek = 3,
        trainingLocation = location,
        homeEquipment = home
    )

    @Test
    fun roundTrip_preservesEveryExperienceAndGoalCombination() {
        ExperienceLevel.entries.forEach { level ->
            TrainingGoal.entries.forEach { goal ->
                val original = profile(level, goal)
                assertEquals(original, original.toEntity().toDomain())
            }
        }
    }

    @Test
    fun roundTrip_gymProfile() {
        val gym = profile(location = TrainingLocation.GYM)
        assertEquals(gym, gym.toEntity().toDomain())
    }

    @Test
    fun roundTrip_gymProfileKeepsHomeTicks() {
        // Toggling to GYM must not lose the user's home ticks.
        val gym = profile(location = TrainingLocation.GYM, home = setOf(Equipment.KETTLEBELL, Equipment.BENCH))
        assertEquals(gym, gym.toEntity().toDomain())
    }

    @Test
    fun roundTrip_homeProfileWithSeveralEquipment() {
        val home = profile(
            location = TrainingLocation.HOME,
            home = setOf(Equipment.DUMBBELLS, Equipment.BENCH, Equipment.PULL_UP_BAR, Equipment.RESISTANCE_BANDS)
        )
        assertEquals(home, home.toEntity().toDomain())
    }

    @Test
    fun roundTrip_everyHomeOption() {
        val home = profile(location = TrainingLocation.HOME, home = Equipment.HOME_OPTIONS.toSet())
        assertEquals(home, home.toEntity().toDomain())
    }

    @Test
    fun roundTrip_homeProfileWithNoEquipment() {
        val bodyweightOnly = profile(location = TrainingLocation.HOME, home = emptySet())
        assertEquals(bodyweightOnly, bodyweightOnly.toEntity().toDomain())
    }

    @Test
    fun toEntity_alwaysUsesSingleRowId() {
        val p = profile(ExperienceLevel.INTERMEDIATE, TrainingGoal.STRENGTH, TrainingLocation.HOME, setOf(Equipment.BARBELL))
        assertEquals(UserProfileEntity.SINGLE_ROW_ID, p.toEntity().id)
    }

    @Test
    fun toDomain_unknownStoredStringsFallBackToDefaults() {
        val corrupt = UserProfileEntity(
            experienceLevel = "EXPERT",
            primaryGoal = "powerlifting",
            daysPerWeek = 4,
            homeEquipment = "",
            trainingLocation = "OUTDOORS"
        )

        val domain = corrupt.toDomain()

        assertEquals(ExperienceLevel.BEGINNER, domain.experienceLevel)
        assertEquals(TrainingGoal.HYPERTROPHY, domain.primaryGoal)
        assertEquals(TrainingLocation.GYM, domain.trainingLocation)
    }

    @Test
    fun toDomain_unknownEquipmentTokensAreIgnored() {
        // Includes the retired preset format ("Dumbbell", "Bodyweight") and stray whitespace/empties.
        val entity = UserProfileEntity(
            experienceLevel = "BEGINNER",
            primaryGoal = "HYPERTROPHY",
            daysPerWeek = 4,
            homeEquipment = " DUMBBELLS , ,Dumbbell,Bodyweight,JETPACK,PULL_UP_BAR,",
            trainingLocation = "HOME"
        )

        assertEquals(setOf(Equipment.DUMBBELLS, Equipment.PULL_UP_BAR), entity.toDomain().homeEquipment)
    }
}
