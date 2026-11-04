package com.autofit.domain.swap

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.isAvailableWith

/**
 * LOCAL decides what is acceptable; the AI only chooses among these. Same muscle group, doable with
 * the user's equipment, not already in the session; sorted and capped so results are deterministic.
 * Empty is a valid outcome (thin muscle groups for no-equipment users).
 */
fun selectSwapCandidates(
    current: MasterExercise,
    library: List<MasterExercise>,
    availableEquipment: Set<Equipment>,
    exercisesInWorkout: Set<String>
): List<MasterExercise> {
    val excluded = (exercisesInWorkout + current.name).map { it.lowercase() }.toSet()
    return library
        .filter { it.primaryMuscleGroup.equals(current.primaryMuscleGroup, ignoreCase = true) }
        .filter { it.isAvailableWith(availableEquipment) } // the one existing availability rule
        .filter { it.name.lowercase() !in excluded }
        .sortedBy { it.name.lowercase() }
        .take(AutoFitConstants.MAX_SWAP_CANDIDATES)
}
