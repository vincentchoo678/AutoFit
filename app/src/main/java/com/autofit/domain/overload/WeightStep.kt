package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.settings.AppSettings

/**
 * The smallest weight jump the user can really load for [exercise]. WHY: only barbells snap to plates; dumbbells and
 * machine stacks come in the user's own steps. Decided from requiredEquipment (the same for seeded and custom
 * exercises), barbell first so "Dumbbell + Barbell" style sets stay on the plate path.
 *  - barbell: the plate path owns rounding, so the default step is returned (unchanged behaviour)
 *  - dumbbells: the dumbbell step; cable or machine: the machine step
 *  - anything else (kettlebell, bands, bodyweight): the default step
 */
fun weightStepFor(exercise: MasterExercise, settings: AppSettings): Float {
    val equipment = exercise.requiredEquipment
    return when {
        Equipment.BARBELL in equipment -> AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG
        Equipment.DUMBBELLS in equipment -> settings.dumbbellStepKg
        Equipment.CABLE_STATION in equipment || Equipment.MACHINES in equipment -> settings.machineStepKg
        else -> AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG
    }
}
