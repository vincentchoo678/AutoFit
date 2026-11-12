package com.autofit.domain.exercise

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.routine.SavedRoutine
import kotlinx.coroutines.flow.first

// Rules for exercises the USER creates. They are local-only: never sent to the AI (see RoutinePayloadBuilder and
// SuggestExerciseSwapUseCase for the two filter points) but usable everywhere else.

/** The four muscle-group values a custom exercise can use: exactly the ones the library already has. */
val MUSCLE_GROUPS: List<String> = listOf("Chest", "Back", "Shoulders", "Arms", "Legs", "Core")

sealed interface CustomNameResult {
    data class Valid(val name: String) : CustomNameResult
    data class Invalid(val message: String) : CustomNameResult
}

/**
 * Trimmed, [AutoFitConstants.CUSTOM_NAME_MIN]..[AutoFitConstants.CUSTOM_NAME_MAX] characters, and different from every
 * existing exercise name (case-insensitive), so a custom name can never collide with a library one.
 */
fun validateCustomName(raw: String, existingNames: Collection<String>): CustomNameResult {
    val name = raw.trim()
    return when {
        name.length < AutoFitConstants.CUSTOM_NAME_MIN ->
            CustomNameResult.Invalid("Use at least ${AutoFitConstants.CUSTOM_NAME_MIN} characters.")
        name.length > AutoFitConstants.CUSTOM_NAME_MAX ->
            CustomNameResult.Invalid("Use ${AutoFitConstants.CUSTOM_NAME_MAX} characters or fewer.")
        existingNames.any { it.equals(name, ignoreCase = true) } ->
            CustomNameResult.Invalid("An exercise with this name already exists.")
        else -> CustomNameResult.Valid(name)
    }
}

/** The display "equipment type" for a custom exercise, derived from what it requires (same values as the library). */
fun equipmentTypeFor(required: Set<Equipment>): String = when {
    Equipment.BARBELL in required -> "Barbell"
    Equipment.DUMBBELLS in required -> "Dumbbell"
    Equipment.KETTLEBELL in required -> "Kettlebell"
    Equipment.CABLE_STATION in required -> "Cable"
    Equipment.MACHINES in required -> "Machine"
    Equipment.RESISTANCE_BANDS in required -> "Band"
    else -> "Bodyweight" // none, or only a bench / pull-up bar (like Bench Dip and Chin-Up)
}

/** Where an exercise is used: logged history and saved routines. Routines reference exercises BY NAME. */
data class ExerciseUsage(val setCount: Int, val workoutCount: Int, val routineNames: List<String>) {
    val isUnused: Boolean get() = setCount == 0 && routineNames.isEmpty()
}

/** Names of the routines that contain the exercise in any day (case-insensitive). */
fun routinesUsing(exerciseName: String, routines: List<SavedRoutine>): List<String> =
    routines.filter { r -> r.routine.days.any { d -> d.exercises.any { it.exerciseName.equals(exerciseName, ignoreCase = true) } } }
        .map { it.name }

/** Null = may be deleted. Otherwise the reason shown in the menu. History is never cascade-deleted. */
fun deleteBlockReason(usage: ExerciseUsage): String? {
    val parts = buildList {
        if (usage.workoutCount > 0) add("Used in ${usage.workoutCount} ${if (usage.workoutCount == 1) "workout" else "workouts"}")
        if (usage.routineNames.isNotEmpty()) add("Used in ${usage.routineNames.joinToString(", ")}")
    }
    return if (parts.isEmpty()) null else parts.joinToString("; ") + ", can't be deleted"
}

sealed interface CustomExerciseResult {
    data class Saved(val exercise: MasterExercise) : CustomExerciseResult
    data class Invalid(val message: String) : CustomExerciseResult
    data object Deleted : CustomExerciseResult
    data class Blocked(val reason: String) : CustomExerciseResult
}

/** Creates, edits and deletes custom exercises on top of the library port. */
class CustomExerciseManager(
    private val library: MasterExerciseRepository,
    private val routines: RoutineRepository
) {
    suspend fun create(
        rawName: String,
        muscleGroup: String,
        required: Set<Equipment>,
        isCompound: Boolean,
        trackingType: TrackingType = TrackingType.STRENGTH
    ): CustomExerciseResult {
        val name = when (val v = validateCustomName(rawName, library.getAll().map { it.name })) {
            is CustomNameResult.Valid -> v.name
            is CustomNameResult.Invalid -> return CustomExerciseResult.Invalid(v.message)
        }
        // Cardio ignores the muscle and compound choices: it is always group "Cardio", never compound.
        val cardio = trackingType == TrackingType.CARDIO
        if (!cardio && muscleGroup !in MUSCLE_GROUPS) return CustomExerciseResult.Invalid("Choose a muscle group.")
        val draft = MasterExercise(
            id = 0, name = name,
            primaryMuscleGroup = if (cardio) AutoFitConstants.CARDIO_MUSCLE_GROUP else muscleGroup,
            equipmentType = if (cardio) AutoFitConstants.CARDIO_EQUIPMENT_TYPE else equipmentTypeFor(required),
            isCompound = isCompound && !cardio, requiredEquipment = required, isCustom = true,
            trackingType = trackingType
        )
        val id = library.insertCustom(draft)
        return CustomExerciseResult.Saved(draft.copy(id = id))
    }

    /**
     * Name is NOT editable: routines store exercises by name, so a rename would silently break them.
     * Muscle group, equipment and compound/isolation can always change.
     */
    suspend fun update(exercise: MasterExercise, muscleGroup: String, required: Set<Equipment>, isCompound: Boolean): CustomExerciseResult {
        if (!exercise.isCustom) return CustomExerciseResult.Invalid("Only your own exercises can be edited.")
        // A custom cardio exercise keeps its group and type; only its equipment can change.
        if (exercise.isCardio) {
            library.updateCustom(exercise.id, exercise.primaryMuscleGroup, exercise.equipmentType, required, false)
            return CustomExerciseResult.Saved(exercise.copy(requiredEquipment = required))
        }
        if (muscleGroup !in MUSCLE_GROUPS) return CustomExerciseResult.Invalid("Choose a muscle group.")
        library.updateCustom(exercise.id, muscleGroup, equipmentTypeFor(required), required, isCompound)
        return CustomExerciseResult.Saved(
            exercise.copy(primaryMuscleGroup = muscleGroup, equipmentType = equipmentTypeFor(required), requiredEquipment = required, isCompound = isCompound)
        )
    }

    suspend fun usage(exercise: MasterExercise): ExerciseUsage = ExerciseUsage(
        setCount = library.countLoggedSets(exercise.id),
        workoutCount = library.countLoggedWorkouts(exercise.id),
        routineNames = routinesUsing(exercise.name, routines.observeRoutines().first())
    )

    /** Only an unused custom exercise can go; used ones are blocked with the reason (never a cascade delete). */
    suspend fun delete(exercise: MasterExercise): CustomExerciseResult {
        if (!exercise.isCustom) return CustomExerciseResult.Invalid("Library exercises can't be deleted.")
        deleteBlockReason(usage(exercise))?.let { return CustomExerciseResult.Blocked(it) }
        library.deleteCustom(exercise.id)
        return CustomExerciseResult.Deleted
    }
}
