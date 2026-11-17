package com.autofit.domain.overload

import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class WeightStepForTest {

    private val custom = AppSettings(dumbbellStepKg = 2f, machineStepKg = 5f)

    private fun ex(type: String, vararg eq: Equipment, isCustom: Boolean = false) =
        MasterExercise(1, "X", "Chest", type, true, eq.toSet(), isCustom)

    @Test fun barbell_keepsTheDefaultStep() =
        assertEquals(1.25f, weightStepFor(ex("Barbell", Equipment.BARBELL, Equipment.BENCH), custom), 0f)

    @Test fun dumbbell_usesTheDumbbellStep() =
        assertEquals(2f, weightStepFor(ex("Dumbbell", Equipment.DUMBBELLS, Equipment.BENCH), custom), 0f)

    @Test fun machine_usesTheMachineStep() =
        assertEquals(5f, weightStepFor(ex("Machine", Equipment.MACHINES), custom), 0f)

    @Test fun cable_usesTheMachineStep() =
        assertEquals(5f, weightStepFor(ex("Cable", Equipment.CABLE_STATION), custom), 0f)

    @Test fun customExercise_followsTheSameRule() {
        assertEquals(2f, weightStepFor(ex("Dumbbell", Equipment.DUMBBELLS, isCustom = true), custom), 0f)
        assertEquals(5f, weightStepFor(ex("Machine", Equipment.MACHINES, isCustom = true), custom), 0f)
    }

    @Test fun kettlebellBandsAndBodyweight_useTheDefaultStep() {
        assertEquals(1.25f, weightStepFor(ex("Kettlebell", Equipment.KETTLEBELL), custom), 0f)
        assertEquals(1.25f, weightStepFor(ex("Band", Equipment.RESISTANCE_BANDS), custom), 0f)
        assertEquals(1.25f, weightStepFor(ex("Bodyweight"), custom), 0f)
    }

    @Test fun defaultSettings_giveTheDefaultStepEverywhere() {
        val d = AppSettings()
        assertEquals(1.25f, weightStepFor(ex("Dumbbell", Equipment.DUMBBELLS), d), 0f)
        assertEquals(1.25f, weightStepFor(ex("Machine", Equipment.MACHINES), d), 0f)
    }
}
