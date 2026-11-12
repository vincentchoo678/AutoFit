package com.autofit.domain.swap

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.isAvailableWith

/**
 * LOCAL decides what is acceptable; the AI only chooses among these. Same muscle group, doable with
 * the user's equipment, not already in the session. Empty is a valid outcome (thin muscle groups for
 * no-equipment users).
 *
 * The result is NOT capped: the local "Pick from a list" shows every candidate. It is ranked, so the list is
 * deterministic and the best matches come first: same compound/isolation kind as [current], then the same
 * equipment type, then name (case-insensitive). Use [capForAi] for the (shorter) list that is sent to the AI.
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
        // Ranked BEFORE any cap, so a good match late in the alphabet is never dropped.
        .sortedWith(
            compareByDescending<MasterExercise> { it.isCompound == current.isCompound }
                .thenByDescending { it.equipmentType.equals(current.equipmentType, ignoreCase = true) }
                .thenBy { it.name.lowercase() }
        )
}

/**
 * The list the AI may choose from: the ranked candidates without custom exercises (user-typed text never goes to
 * the AI), capped at [AutoFitConstants.MAX_SWAP_CANDIDATES] to keep the prompt small. The cap applies ONLY here.
 */
fun capForAi(rankedCandidates: List<MasterExercise>): List<MasterExercise> =
    rankedCandidates.filter { !it.isCustom && !it.isCardio }.take(AutoFitConstants.MAX_SWAP_CANDIDATES)
