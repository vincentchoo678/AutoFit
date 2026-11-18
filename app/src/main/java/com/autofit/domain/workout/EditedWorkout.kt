package com.autofit.domain.workout

import com.autofit.domain.model.CardioResult
import com.autofit.domain.model.RirSource

// Edit workout: what the edit screen hands to the repository on Save. Pure Kotlin.

/** One ticked working set. [targetRir] is kept from the original row (null for imported or new sets). */
data class EditedSet(
    val weightKg: Float,
    val reps: Int,
    val rirAchieved: Float?,
    val rirSource: RirSource?,
    val targetRir: Float?,
    /** Carried from the original row; edit mode never changes them and a set added in edit mode has null. */
    val prescribedWeightKg: Float? = null,
    val prescribedReps: Int? = null
)

/** One exercise of the edited workout, in screen order. A cardio exercise has [cardio] and no [sets]. */
data class EditedExercise(
    val exerciseId: Long,
    val sets: List<EditedSet> = emptyList(),
    val cardio: CardioResult? = null
)

const val EDIT_NEEDS_A_SET = "A workout needs at least one set. To remove it, delete the workout."

/** Exercises with nothing ticked are dropped; the rest keep their order. */
fun withContent(exercises: List<EditedExercise>): List<EditedExercise> =
    exercises.filter { it.cardio != null || it.sets.isNotEmpty() }

/** A workout needs at least one ticked working set or one cardio log, otherwise Save stays disabled. */
fun canSaveEdit(exercises: List<EditedExercise>): Boolean = withContent(exercises).isNotEmpty()
