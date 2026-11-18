package com.autofit.data.ai

import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** profile-v2: the payload carries age, gender, daily activity and the experience level, and nothing more personal. */
class RoutinePayloadProfileTest {

    private val library = FakeLibrary(listOf(MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet())))
    private val full = UserProfile(
        ExperienceLevel.RETURNING, TrainingGoal.HYPERTROPHY, 4, TrainingLocation.HOME, setOf(Equipment.DUMBBELLS),
        age = 29, gender = Gender.MALE, dailyActivity = DailyActivity.ON_FEET
    )

    private fun payload(profile: UserProfile) = runBlocking {
        RoutinePayloadBuilder(FakeWorkoutRepo(), library).buildRoutineGenerationPayload(profile)
    }

    @Test fun payload_containsAgeGenderDailyActivityAndExperience() {
        val p = payload(full).profile
        assertEquals(29, p.age)
        assertEquals("MALE", p.gender)
        assertEquals("ON_FEET", p.dailyActivity)
        assertEquals("RETURNING", p.experienceLevel)
        assertEquals("HYPERTROPHY", p.goal)
        assertEquals(4, p.daysPerWeek)
    }

    @Test fun payload_forAnExistingUserWhoHasNotAnswered_sendsNulls_andOmitsThemFromTheJson() {
        val unanswered = payload(full.copy(age = null, gender = null, dailyActivity = null))
        assertNull(unanswered.profile.age)
        assertNull(unanswered.profile.gender)
        assertNull(unanswered.profile.dailyActivity)
        val json = Json.encodeToString(unanswered)
        assertFalse("\"age\"" in json)
        assertFalse("dailyActivity" in json)
    }

    @Test fun payload_json_hasNoHeartRateMeasurementsOrBirthDate() {
        val json = Json { encodeDefaults = true }.encodeToString(payload(full)).lowercase()
        listOf("rhr", "heart", "bpm", "measurement", "bodyfat", "waist", "birth", "dob").forEach {
            assertFalse("payload must not contain '$it'", it in json)
        }
        assertTrue("\"age\":29" in json)
        assertTrue("\"dailyactivity\":\"on_feet\"" in json)
    }

    @Test fun payload_json_neverContainsTheCheckIn() {
        // The check-in is health data: it is not an input of the payload builder, so no key or value can appear.
        val json = Json { encodeDefaults = true }.encodeToString(payload(full)).lowercase()
        listOf("checkin", "check_in", "check-in", "run_down", "run down", "a bit tired", "how do you feel").forEach {
            assertFalse("payload must not contain '$it'", it in json)
        }
    }
}
