package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.settings.AppSettings

/** How a lift is loaded. Decided from requiredEquipment, never from the display label `equipmentType`. */
enum class EquipmentClass { BARBELL, DUMBBELLS, CABLE_OR_MACHINE, OTHER }

/**
 * The one place that decides the equipment class (shared by [weightStepFor] and the starting-weight "related lifts").
 * Barbell first, so "Dumbbell + Barbell" style sets stay on the plate path. Kettlebell, bands and bodyweight are OTHER.
 */
fun equipmentClassOf(exercise: MasterExercise): EquipmentClass {
    val equipment = exercise.requiredEquipment
    return when {
        Equipment.BARBELL in equipment -> EquipmentClass.BARBELL
        Equipment.DUMBBELLS in equipment -> EquipmentClass.DUMBBELLS
        Equipment.CABLE_STATION in equipment || Equipment.MACHINES in equipment -> EquipmentClass.CABLE_OR_MACHINE
        else -> EquipmentClass.OTHER
    }
}

/**
 * The smallest weight jump the user can really load for [exercise]. WHY: only barbells snap to plates; dumbbells and
 * machine stacks come in the user's own steps.
 *  - barbell: the plate path owns rounding, so the default step is returned (unchanged behaviour)
 *  - dumbbells: the dumbbell step; cable or machine: the machine step
 *  - anything else (kettlebell, bands, bodyweight): the default step
 */
fun weightStepFor(exercise: MasterExercise, settings: AppSettings): Float = when (equipmentClassOf(exercise)) {
    EquipmentClass.BARBELL -> AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG
    EquipmentClass.DUMBBELLS -> settings.dumbbellStepKg
    EquipmentClass.CABLE_OR_MACHINE -> settings.machineStepKg
    EquipmentClass.OTHER -> AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG
}
