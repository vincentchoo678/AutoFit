package com.autofit.data.ai

import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrackingType
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeWorkoutRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cardio is local-only: the routine-generation payload never offers a cardio exercise or a cardio token. */
class RoutinePayloadCardioTest {

    private val library = listOf(
        MasterExercise(1, "Push-Up", "Chest", "Bodyweight", true, emptySet()),
        MasterExercise(2, "Walking", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO),
        MasterExercise(3, "Treadmill Run", "Cardio", "Cardio", false, setOf(Equipment.TREADMILL), trackingType = TrackingType.CARDIO)
    )
    private val gymWithPool = UserProfile(ExperienceLevel.SOME, TrainingGoal.GENERAL_FITNESS, 3, TrainingLocation.GYM, emptySet(), hasPool = true)

    private fun payload() = runBlocking {
        RoutinePayloadBuilder(FakeWorkoutRepo(), FakeLibrary(library)).buildRoutineGenerationPayload(gymWithPool)
    }

    @Test fun allowedList_hasNoCardio() {
        val allowed = payload().allowedExercises
        assertTrue("Push-Up" in allowed)
        assertFalse("Walking" in allowed || "Treadmill Run" in allowed)
    }

    @Test fun equipmentTokens_haveNoCardioMachinesOrPool() {
        val tokens = payload().profile.equipmentAccess
        assertTrue("BARBELL" in tokens)
        assertFalse(tokens.any { it in setOf("TREADMILL", "STATIONARY_BIKE", "ROWER", "ELLIPTICAL", "STAIR_CLIMBER", "JUMP_ROPE", "POOL") })
    }
}
