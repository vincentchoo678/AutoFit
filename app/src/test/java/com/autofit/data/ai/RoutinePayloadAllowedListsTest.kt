package com.autofit.data.ai

import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.Gender
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** routine-prompt: the payload's new fields, and the strength / cardio split of the allowed lists. */
class RoutinePayloadAllowedListsTest {

    private val library = listOf(
        MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet()),
        MasterExercise(2, "Dumbbell Row", "Back", "Dumbbell", true, setOf(Equipment.DUMBBELLS)),
        MasterExercise(3, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION)),
        MasterExercise(4, "Brisk Walk", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO),
        MasterExercise(5, "Treadmill Run", "Cardio", "Cardio", false, setOf(Equipment.TREADMILL), trackingType = TrackingType.CARDIO),
        MasterExercise(6, "Home Intervals", "Cardio", "Cardio", false, emptySet(), isCustom = true, trackingType = TrackingType.CARDIO),
        MasterExercise(7, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
    )

    private val home = UserProfile(
        ExperienceLevel.NEW, TrainingGoal.GENERAL_FITNESS, 3, TrainingLocation.HOME, setOf(Equipment.DUMBBELLS),
        age = 41, gender = Gender.FEMALE, dailyActivity = DailyActivity.PHYSICAL
    )

    private fun payload(profile: UserProfile = home) = runBlocking {
        RoutinePayloadBuilder(FakeWorkoutRepo(), FakeLibrary(library)).buildRoutineGenerationPayload(profile)
    }

    @Test fun strengthAndCardioAreSeparateLists() {
        val p = payload()
        assertEquals(listOf("Push-Up", "Dumbbell Row"), p.allowedExercises)
        assertEquals(listOf("Brisk Walk"), p.allowedCardio) // no treadmill at home
    }

    @Test fun cardioMachinesAreOffered_onlyWhenTheUserHasThem() {
        val withTreadmill = payload(home.copy(homeEquipment = setOf(Equipment.DUMBBELLS, Equipment.TREADMILL)))
        assertEquals(listOf("Brisk Walk", "Treadmill Run"), withTreadmill.allowedCardio)
        val gym = payload(home.copy(trainingLocation = TrainingLocation.GYM))
        assertTrue("Treadmill Run" in gym.allowedCardio && "Cable Fly" in gym.allowedExercises)
    }

    @Test fun customExercises_areInNeitherList() {
        val p = payload(home.copy(trainingLocation = TrainingLocation.GYM))
        assertFalse("Ring Row" in p.allowedExercises || "Ring Row" in p.allowedCardio)
        assertFalse("Home Intervals" in p.allowedCardio || "Home Intervals" in p.allowedExercises)
    }

    @Test fun noCardioExerciseIsInTheStrengthList_andViceVersa() {
        val p = payload(home.copy(trainingLocation = TrainingLocation.GYM))
        assertTrue(p.allowedExercises.none { it in p.allowedCardio })
        assertTrue(p.allowedCardio.all { name -> library.first { it.name == name }.isCardio })
        assertTrue(p.allowedExercises.all { name -> !library.first { it.name == name }.isCardio })
    }

    @Test fun profile_hasTheNewFields() {
        val profile = payload().profile
        assertEquals("NEW", profile.experienceLevel)
        assertEquals(ExperienceLevel.NEW.description, profile.experienceDescription)
        assertEquals("HOME", profile.trainingLocation)
        assertEquals("PHYSICAL", profile.dailyActivity)
        assertEquals(41, profile.age)
        assertEquals("FEMALE", profile.gender)
        assertEquals("GENERAL_FITNESS", profile.goal)
        assertEquals(3, profile.daysPerWeek)
    }

    @Test fun missingAnswers_areNull() {
        val profile = payload(home.copy(age = null, gender = null, dailyActivity = null)).profile
        assertNull(profile.age)
        assertNull(profile.gender)
        assertNull(profile.dailyActivity) // the prompt treats null as SEDENTARY
    }

    @Test fun neverCarriesHeartRateOrMeasurements_orFreeText() {
        val text = kotlinx.serialization.json.Json { encodeDefaults = true }
            .encodeToString(RoutineGenerationRequestPayloadSerializerHolder.serializer, payload()).lowercase()
        listOf("rhr", "heart", "bpm", "measurement", "bodyfat", "waist", "notes").forEach { assertFalse(it, it in text) }
    }

    private object RoutineGenerationRequestPayloadSerializerHolder {
        val serializer = com.autofit.data.ai.dto.RoutineGenerationRequestPayload.serializer()
    }
}
