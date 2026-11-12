package com.autofit.data.mapper

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import kotlinx.serialization.Serializable

/**
 * How a saved routine is stored in `saved_routines.routineJson`. Same shape the app always wrote, plus cardio
 * fields WITH defaults, so old JSON (no `kind`) still loads as STRENGTH. This is NOT the AI schema: the AI DTOs
 * in data/ai/dto stay strict (no defaults) and the AI never returns cardio.
 * Strength fields have no defaults on purpose: a damaged strength item must fail to load, not become 0 x 0.
 */
@Serializable
data class SavedExerciseJson(
    val exerciseName: String,
    val sets: Int,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float,
    val kind: String = "STRENGTH",
    val minutes: Int = 0,
    val effort: String = "EASY"
)

@Serializable
data class SavedDayJson(val dayName: String, val exercises: List<SavedExerciseJson>)

@Serializable
data class SavedRoutineJson(val routineName: String, val days: List<SavedDayJson>)

// Exhaustive `when` out, safe fallback in.
private fun TrackingType.toJsonText(): String = when (this) {
    TrackingType.STRENGTH -> "STRENGTH"
    TrackingType.CARDIO -> "CARDIO"
}

private fun kindFromJson(text: String): TrackingType = when (text) {
    "CARDIO" -> TrackingType.CARDIO
    else -> TrackingType.STRENGTH
}

fun SavedExerciseJson.toDomain(): RoutineExercise = RoutineExercise(
    exerciseName = exerciseName,
    sets = sets,
    repRangeLow = repRangeLow,
    repRangeHigh = repRangeHigh,
    targetRir = targetRir,
    kind = kindFromJson(kind),
    minutes = minutes,
    effort = cardioEffortFromDb(effort) ?: CardioEffort.EASY
)

fun SavedRoutineJson.toDomain(): GeneratedRoutine = GeneratedRoutine(
    routineName = routineName,
    days = days.map { d -> RoutineDay(d.dayName, d.exercises.map { it.toDomain() }) }
)

fun GeneratedRoutine.toSavedJson(): SavedRoutineJson = SavedRoutineJson(
    routineName = routineName,
    days = days.map { day ->
        SavedDayJson(
            dayName = day.dayName,
            exercises = day.exercises.map { e ->
                SavedExerciseJson(
                    exerciseName = e.exerciseName,
                    sets = e.sets,
                    repRangeLow = e.repRangeLow,
                    repRangeHigh = e.repRangeHigh,
                    targetRir = e.targetRir,
                    kind = e.kind.toJsonText(),
                    minutes = e.minutes,
                    effort = e.effort.toDbText()
                )
            }
        )
    }
)
