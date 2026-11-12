package com.autofit.data.mapper

import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.TrackingTypeDb
import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrackingType
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardioMappersTest {

    @Test fun effort_roundTrips_andUnknownIsNull() {
        CardioEffort.entries.forEach { assertEquals(it, cardioEffortFromDb(it.toDbText())) }
        assertNull(cardioEffortFromDb(null))
        assertNull(cardioEffortFromDb("EXTREME"))
    }

    @Test fun trackingType_mapsBothWays_exhaustively() {
        TrackingType.entries.forEach { assertEquals(it, it.toDb().toDomain()) }
        TrackingTypeDb.entries.forEach { assertEquals(it, it.toDomain().toDb()) }
    }

    @Test fun trackingTypeConverter_fallsBackToStrength() {
        val c = com.autofit.data.local.converter.AutoFitTypeConverters()
        assertEquals(TrackingTypeDb.CARDIO, c.toTrackingType(c.fromTrackingType(TrackingTypeDb.CARDIO)))
        assertEquals(TrackingTypeDb.STRENGTH, c.toTrackingType("garbage"))
    }

    @Test fun masterExercise_keepsItsTrackingType() {
        val entity = MasterExerciseEntity(
            name = "Stationary Bike", primaryMuscleGroup = "Cardio", equipmentType = "Cardio",
            isCompound = false, requiredEquipment = "STATIONARY_BIKE", trackingType = TrackingTypeDb.CARDIO
        )
        val domain = entity.toDomain()
        assertTrue(domain.isCardio)
        assertEquals(setOf(Equipment.STATIONARY_BIKE), domain.requiredEquipment)
        assertEquals(entity, domain.toEntity())
    }

    @Test fun masterExerciseEntity_defaultsToStrength() {
        val e = MasterExerciseEntity(name = "X", primaryMuscleGroup = "Chest", equipmentType = "Barbell", isCompound = true)
        assertEquals(TrackingTypeDb.STRENGTH, e.trackingType)
        assertFalse(e.toDomain().isCardio)
    }

    @Test fun everyEquipmentValue_hasAToken_thatRoundTrips() {
        Equipment.entries.forEach { assertEquals(it, equipmentFromDbToken(it.toDbToken())) }
        assertEquals(
            setOf(Equipment.TREADMILL, Equipment.POOL, Equipment.JUMP_ROPE),
            parseEquipmentSet(setOf(Equipment.JUMP_ROPE, Equipment.TREADMILL, Equipment.POOL).toDbString())
        )
    }

    @Test fun newTokens_keepTheirNames_andOldOrderIsStable() {
        assertEquals(
            listOf("TREADMILL", "STATIONARY_BIKE", "ROWER", "ELLIPTICAL", "STAIR_CLIMBER", "JUMP_ROPE", "POOL"),
            Equipment.entries.drop(8).map { it.toDbToken() }
        )
        assertEquals("DUMBBELLS,BARBELL", setOf(Equipment.BARBELL, Equipment.DUMBBELLS).toDbString())
    }

    @Test fun profile_keepsThePoolTick() {
        val p = UserProfile(ExperienceLevel.SOME, TrainingGoal.GENERAL_FITNESS, 3, TrainingLocation.GYM, emptySet(), hasPool = true)
        assertTrue(p.toEntity().hasPool)
        assertEquals(p, p.toEntity().toDomain())
        val old = UserProfileEntity(experienceLevel = "BEGINNER", primaryGoal = "STRENGTH", daysPerWeek = 3, homeEquipment = "", trainingLocation = "GYM")
        assertFalse(old.toDomain().hasPool)
    }
}
