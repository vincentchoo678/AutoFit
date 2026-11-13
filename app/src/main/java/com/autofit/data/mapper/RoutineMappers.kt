package com.autofit.data.mapper

import com.autofit.data.ai.dto.AiRoutineExerciseDto
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import com.autofit.data.local.entity.RoutineSourceDb
import com.autofit.data.local.entity.RoutineFolderEntity
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.domain.routine.RoutineFolder
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import kotlinx.serialization.json.Json

/**
 * Converts the 0 / NONE convention of the AI schema back to the domain model: a STRENGTH item keeps sets, reps and RIR
 * (minutes and effort are ignored); a CARDIO item keeps minutes and effort and becomes sets = 1, reps 0, RIR 0, the
 * shape cardio items have everywhere else in the app. Null for an unknown kind, or a cardio effort that is not
 * EASY, MODERATE or HARD (the caller reports INVALID_RESPONSE: malformed output is never partially accepted).
 */
fun AiRoutineExerciseDto.toDomainOrNull(): RoutineExercise? = when (kind.trim().uppercase()) {
    "STRENGTH" -> RoutineExercise(
        exerciseName = exerciseName, sets = sets, repRangeLow = repRangeLow, repRangeHigh = repRangeHigh, targetRir = targetRir
    )
    "CARDIO" -> cardioEffortFromAi(effort)?.let { e ->
        RoutineExercise(
            exerciseName = exerciseName, sets = 1, repRangeLow = 0, repRangeHigh = 0, targetRir = 0f,
            kind = TrackingType.CARDIO, minutes = minutes, effort = e
        )
    }
    else -> null
}

/** Exhaustive over the three real efforts; "NONE" (the strength placeholder) is not a cardio effort. */
private fun cardioEffortFromAi(text: String): CardioEffort? = when (text.trim().uppercase()) {
    "EASY" -> CardioEffort.EASY
    "MODERATE" -> CardioEffort.MODERATE
    "HARD" -> CardioEffort.HARD
    else -> null
}

/** Null when any item cannot be converted, so the whole routine is rejected. */
fun AiRoutineResponseDto.toDomainOrNull(): GeneratedRoutine? {
    val mappedDays = days.map { day ->
        val items = day.exercises.map { it.toDomainOrNull() ?: return null }
        RoutineDay(dayName = day.dayName, exercises = items)
    }
    return GeneratedRoutine(routineName = routineName, days = mappedDays)
}

// Exhaustive whens (never valueOf): a new enum entry fails to compile here instead of mismatching at runtime.

fun RoutineSourceDb.toDomain(): RoutineSource = when (this) {
    RoutineSourceDb.AI -> RoutineSource.AI
    RoutineSourceDb.CUSTOM -> RoutineSource.CUSTOM
    RoutineSourceDb.UNKNOWN -> RoutineSource.UNKNOWN
}

fun RoutineSource.toDb(): RoutineSourceDb = when (this) {
    RoutineSource.AI -> RoutineSourceDb.AI
    RoutineSource.CUSTOM -> RoutineSourceDb.CUSTOM
    RoutineSource.UNKNOWN -> RoutineSourceDb.UNKNOWN
}

fun RoutineFolderEntity.toDomain(): RoutineFolder = RoutineFolder(id = id, name = name, position = position, collapsed = collapsed)

/** Null when the stored JSON no longer decodes (the caller treats that row as missing). */
fun SavedRoutineEntity.toSavedRoutine(json: Json): SavedRoutine? = try {
    SavedRoutine(
        id = id,
        routine = json.decodeFromString(SavedRoutineJson.serializer(), routineJson).toDomain().copy(routineName = routineName),
        source = source.toDomain(),
        createdAtMillis = createdAtMillis,
        isActive = isActive,
        folderId = folderId
    )
} catch (e: IllegalArgumentException) { // SerializationException extends this
    null
}
