package com.autofit.data.mapper

import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import org.junit.Assert.assertEquals
import org.junit.Test

class MasterExerciseMappersTest {

    private fun exercise(vararg required: Equipment) = MasterExercise(
        id = 42,
        name = "Test Exercise",
        primaryMuscleGroup = "Legs",
        equipmentType = "Dumbbell",
        isCompound = true,
        requiredEquipment = required.toSet()
    )

    @Test
    fun roundTrip_noRequirements() {
        val bodyweight = exercise()
        assertEquals("", bodyweight.toEntity().requiredEquipment)
        assertEquals(bodyweight, bodyweight.toEntity().toDomain())
    }

    @Test
    fun roundTrip_oneRequirement() {
        val oneTag = exercise(Equipment.KETTLEBELL)
        assertEquals(oneTag, oneTag.toEntity().toDomain())
    }

    @Test
    fun roundTrip_twoRequirements() {
        val twoTags = exercise(Equipment.DUMBBELLS, Equipment.BENCH)
        assertEquals(twoTags, twoTags.toEntity().toDomain())
    }

    @Test
    fun toEntity_isDeterministicRegardlessOfSetOrder() {
        val a = exercise(Equipment.BENCH, Equipment.DUMBBELLS).toEntity().requiredEquipment
        val b = exercise(Equipment.DUMBBELLS, Equipment.BENCH).toEntity().requiredEquipment
        assertEquals(a, b)
    }

    @Test
    fun toDomain_unknownTokensAreIgnored() {
        val entity = MasterExerciseEntity(
            id = 7,
            name = "Odd Row",
            primaryMuscleGroup = "Back",
            equipmentType = "Mixed",
            isCompound = true,
            requiredEquipment = "BARBELL, ,TRX,barbell,BENCH,"
        )

        // Tokens are exact enum names; "TRX" and lowercase "barbell" are unknown and skipped.
        assertEquals(setOf(Equipment.BARBELL, Equipment.BENCH), entity.toDomain().requiredEquipment)
    }
}
