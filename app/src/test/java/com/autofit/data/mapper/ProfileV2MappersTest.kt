package com.autofit.data.mapper

import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileV2MappersTest {

    @Test fun experience_allValuesBothWays() {
        ExperienceLevel.entries.forEach { level -> assertEquals(level, experienceLevelFromDb(level.toDb())) }
        assertEquals("NEW", ExperienceLevel.NEW.toDb())
        assertEquals("SOME", ExperienceLevel.SOME.toDb())
        assertEquals("RETURNING", ExperienceLevel.RETURNING.toDb())
        assertEquals("CONSISTENT", ExperienceLevel.CONSISTENT.toDb())
    }

    @Test fun experience_legacyAndUnknownText() {
        assertEquals(ExperienceLevel.SOME, experienceLevelFromDb("BEGINNER"))
        assertEquals(ExperienceLevel.CONSISTENT, experienceLevelFromDb("INTERMEDIATE"))
        assertEquals(ExperienceLevel.SOME, experienceLevelFromDb("???"))
    }

    @Test fun gender_allValuesBothWays() {
        Gender.entries.forEach { g -> assertEquals(g, genderFromDb(g.toDb())) }
        assertEquals("PREFER_NOT_TO_SAY", Gender.PREFER_NOT_TO_SAY.toDb())
        assertEquals(Gender.PREFER_NOT_TO_SAY, genderFromDb("???"))
    }

    @Test fun dailyActivity_allValuesBothWays() {
        DailyActivity.entries.forEach { a -> assertEquals(a, dailyActivityFromDb(a.toDb())) }
        assertEquals("ON_FEET", DailyActivity.ON_FEET.toDb())
        assertEquals(DailyActivity.SEDENTARY, dailyActivityFromDb("???"))
    }

    @Test fun profile_roundTripKeepsAgeGenderAndDailyActivity() {
        val p = UserProfile(
            ExperienceLevel.RETURNING, TrainingGoal.STRENGTH, 4, TrainingLocation.HOME, setOf(Equipment.DUMBBELLS),
            age = 34, gender = Gender.FEMALE, dailyActivity = DailyActivity.PHYSICAL
        )
        val entity = p.toEntity()
        assertEquals(34, entity.age)
        assertEquals("FEMALE", entity.gender)
        assertEquals("PHYSICAL", entity.dailyActivity)
        assertEquals(p, entity.toDomain())
    }

    @Test fun profile_withoutTheNewFields_staysNull_likeAMigratedUser() {
        val old = UserProfileEntity(experienceLevel = "SOME", primaryGoal = "STRENGTH", daysPerWeek = 3, homeEquipment = "", trainingLocation = "GYM")
        val domain = old.toDomain()
        assertNull(domain.age)
        assertNull(domain.gender)
        assertNull(domain.dailyActivity)
    }
}
