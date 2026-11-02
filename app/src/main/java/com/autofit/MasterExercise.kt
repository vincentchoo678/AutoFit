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
    val equipmentType: String,
    val isCompound: Boolean
)
