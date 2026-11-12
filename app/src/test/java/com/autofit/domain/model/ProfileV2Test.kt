package com.autofit.domain.model

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.overload.CalculateProgressiveOverloadUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileV2Test {

    // ------------------------------------------------------------------ experience levels and tiers

    @Test fun progressionTier_newSomeReturning_areBeginner_consistentIsIntermediate() {
        assertEquals(ProgressionTier.BEGINNER, ExperienceLevel.NEW.progressionTier())
        assertEquals(ProgressionTier.BEGINNER, ExperienceLevel.SOME.progressionTier())
        assertEquals(ProgressionTier.BEGINNER, ExperienceLevel.RETURNING.progressionTier())
        assertEquals(ProgressionTier.INTERMEDIATE, ExperienceLevel.CONSISTENT.progressionTier())
    }

    @Test fun labelsAndDescriptions_matchThePrinciplesDocument() {
        assertEquals("New to training", ExperienceLevel.NEW.label)
        assertEquals("I have never trained regularly or been to a gym.", ExperienceLevel.NEW.description)
        assertEquals("Some experience", ExperienceLevel.SOME.label)
        assertEquals("I've played sports or tried the gym, but never consistently.", ExperienceLevel.SOME.description)
        assertEquals("Returning", ExperienceLevel.RETURNING.label)
        assertEquals("I trained consistently before, but not recently.", ExperienceLevel.RETURNING.description)
        assertEquals("Consistent", ExperienceLevel.CONSISTENT.label)
        assertEquals("I've trained regularly for 6+ months and want better tracking and progression.", ExperienceLevel.CONSISTENT.description)
        assertEquals("Mostly sitting (desk work, studying, driving)", DailyActivity.SEDENTARY.label)
        assertEquals("On my feet most of the day (retail, teaching, nursing, hospitality)", DailyActivity.ON_FEET.label)
        assertEquals("Physically demanding work (construction, warehouse, manual trades, delivery)", DailyActivity.PHYSICAL.label)
        assertEquals("Prefer not to say", Gender.PREFER_NOT_TO_SAY.label)
    }

    // ------------------------------------------------------------------ overload regression for migrated users

    private val useCase = CalculateProgressiveOverloadUseCase()

    private fun log(level: ExperienceLevel, weight: Float, rir: Float) = PerformanceLog(
        exerciseName = "Barbell Squat", lastWeightKg = weight, lastReps = 8, lastRirAchieved = rir, targetRir = 2f, experienceLevel = level
    )

    @Test fun overload_migratedSome_givesTheOldBeginnerNumbers() {
        // Before profile-v2 a Beginner at target RIR got base 5% and 100 kg became 105 kg.
        val r = useCase(log(ExperienceLevel.SOME, 100f, 2f), ReadinessLevel.GREEN)
        assertEquals(AutoFitConstants.BEGINNER_BASE_PERCENT, r.percentChange, 0.001f)
        assertEquals(105f, r.recommendedWeightKg, 0.01f)
    }

    @Test fun overload_migratedConsistent_givesTheOldIntermediateNumbers() {
        val r = useCase(log(ExperienceLevel.CONSISTENT, 80f, 2f), ReadinessLevel.GREEN)
        assertEquals(AutoFitConstants.INTERMEDIATE_BASE_PERCENT, r.percentChange, 0.001f)
    }

    @Test fun overload_everyBeginnerTierLevel_isIdentical_acrossReadinessAndRirSurplus() {
        ReadinessLevel.entries.forEach { readiness ->
            listOf(0f, 1f, 3f).forEach { surplus ->
                val some = useCase(log(ExperienceLevel.SOME, 100f, 2f + surplus), readiness)
                assertEquals(some, useCase(log(ExperienceLevel.NEW, 100f, 2f + surplus), readiness))
                assertEquals(some, useCase(log(ExperienceLevel.RETURNING, 100f, 2f + surplus), readiness))
            }
        }
    }

    @Test fun overload_rationaleText_keepsNamingTheTier_notTheNewLevel() {
        // The user sees this sentence; "some baseline" would be new, confusing wording for a migrated user.
        assertTrue("beginner baseline" in useCase(log(ExperienceLevel.SOME, 100f, 2f), ReadinessLevel.GREEN).rationale)
        assertTrue("beginner baseline" in useCase(log(ExperienceLevel.NEW, 100f, 2f), ReadinessLevel.GREEN).rationale)
        assertTrue("intermediate baseline" in useCase(log(ExperienceLevel.CONSISTENT, 100f, 2f), ReadinessLevel.GREEN).rationale)
    }

    @Test fun overload_intermediateTierDiffersFromBeginnerTier_inGreen() {
        val some = useCase(log(ExperienceLevel.SOME, 100f, 2f), ReadinessLevel.GREEN)
        val consistent = useCase(log(ExperienceLevel.CONSISTENT, 100f, 2f), ReadinessLevel.GREEN)
        assertNotEquals(some.percentChange, consistent.percentChange)
    }

    // ------------------------------------------------------------------ age validation

    @Test fun age_boundaries() {
        assertEquals(AgeCheck.Invalid(AGE_RANGE_MESSAGE), validateAge("15"))
        assertEquals(AgeCheck.Valid(16), validateAge("16"))
        assertEquals(AgeCheck.Valid(90), validateAge("90"))
        assertEquals(AgeCheck.Invalid(AGE_RANGE_MESSAGE), validateAge("91"))
    }

    @Test fun age_blankOrNotANumber_isInvalid_withTheSameMessage() {
        assertEquals(AgeCheck.Invalid("AutoFit is designed for ages 16 to 90."), validateAge(""))
        assertEquals(AgeCheck.Invalid(AGE_RANGE_MESSAGE), validateAge("   "))
        assertEquals(AgeCheck.Invalid(AGE_RANGE_MESSAGE), validateAge("abc"))
        assertEquals(AgeCheck.Invalid(AGE_RANGE_MESSAGE), validateAge("-20"))
        assertEquals(AgeCheck.Valid(30), validateAge(" 30 "))
    }

    @Test fun ageConstants() {
        assertEquals(16, AutoFitConstants.AGE_MIN)
        assertEquals(90, AutoFitConstants.AGE_MAX)
    }

    // ------------------------------------------------------------------ hint and "needs more info"

    @Test fun fewerDaysHint_onlyForNewAndSome_atFiveOrSix() {
        assertTrue(ExperienceLevel.NEW.suggestsFewerDays(5))
        assertTrue(ExperienceLevel.SOME.suggestsFewerDays(6))
        assertFalse(ExperienceLevel.NEW.suggestsFewerDays(4))
        assertFalse(ExperienceLevel.RETURNING.suggestsFewerDays(6))
        assertFalse(ExperienceLevel.CONSISTENT.suggestsFewerDays(6))
        assertEquals("Most people new to training stick with 3-4 days a week.", FEWER_DAYS_HINT)
    }

    private val base = UserProfile(ExperienceLevel.SOME, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())

    @Test fun needsMoreInfo_untilAgeAndDailyActivityAreBothKnown() {
        assertTrue(base.needsMoreInfo())
        assertTrue(base.copy(age = 30).needsMoreInfo())
        assertTrue(base.copy(dailyActivity = DailyActivity.ON_FEET).needsMoreInfo())
        assertFalse(base.copy(age = 30, dailyActivity = DailyActivity.ON_FEET).needsMoreInfo())
        assertFalse(base.copy(age = 30, dailyActivity = DailyActivity.ON_FEET, gender = null).needsMoreInfo()) // gender is never asked
    }
}
