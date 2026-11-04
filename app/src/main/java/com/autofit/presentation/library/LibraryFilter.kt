package com.autofit.presentation.library

import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.isAvailableWith

// Pure list logic for the Exercise library screen (no Android imports, JVM-tested).

/** "All" (null group) or one muscle group; "Available to me" uses the SAME availability rule as everywhere else. */
fun filterLibrary(
    exercises: List<MasterExercise>,
    query: String,
    group: String?,
    availableOnly: Boolean,
    owned: Set<Equipment>
): List<MasterExercise> = exercises
    .filter { group == null || it.primaryMuscleGroup.equals(group, ignoreCase = true) }
    .filter { !availableOnly || it.isAvailableWith(owned) }
    .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    .sortedBy { it.name.lowercase() }

/** "Chest, Barbell" (the secondary line of a row). */
fun exerciseSubtitle(exercise: MasterExercise): String = "${exercise.primaryMuscleGroup}, ${exercise.equipmentType}"

/** "Compound" / "Isolation". */
fun kindLabel(exercise: MasterExercise): String = if (exercise.isCompound) "Compound" else "Isolation"

/** "Not available with your current equipment" caption, or null when the exercise is doable. */
fun availabilityCaption(exercise: MasterExercise, owned: Set<Equipment>): String? =
    if (exercise.isAvailableWith(owned)) null else "Not available with your current equipment"
