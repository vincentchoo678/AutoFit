package com.autofit.domain.model

/**
 * Domain-layer mirror of the data-layer MasterExerciseEntity. Kept
 * separate so domain use cases (validation, swap logic) never import Room
 * types directly — see [com.autofit.domain.repository.MasterExerciseRepository].
 */
data class MasterExercise(
    val id: Long,
    val name: String,
    val primaryMuscleGroup: String,
    /** Display label only (e.g. "Dumbbell"); availability is decided by [requiredEquipment]. */
    val equipmentType: String,
    val isCompound: Boolean,
    /** Everything the exercise needs; empty = bodyweight, always available. */
    val requiredEquipment: Set<Equipment>,
    /** User-created. Never sent to the AI (not in the allowed list, not a swap candidate for the AI). */
    val isCustom: Boolean = false,
    val trackingType: TrackingType = TrackingType.STRENGTH
) {
    val isCardio: Boolean get() = trackingType == TrackingType.CARDIO
}

/** True only if the user has EVERY piece of equipment the exercise requires. */
fun MasterExercise.isAvailableWith(owned: Set<Equipment>): Boolean = requiredEquipment.all { it in owned }
