package com.autofit.data.mapper

import com.autofit.data.ai.dto.AiRoutineDayDto
import com.autofit.data.ai.dto.AiRoutineExerciseDto
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.data.local.entity.RoutineSourceDb
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import kotlinx.serialization.json.Json

fun AiRoutineExerciseDto.toDomain(): RoutineExercise = RoutineExercise(
    exerciseName = exerciseName,
    sets = sets,
    repRangeLow = repRangeLow,
    repRangeHigh = repRangeHigh,
    targetRir = targetRir
)

fun AiRoutineResponseDto.toDomain(): GeneratedRoutine = GeneratedRoutine(
    routineName = routineName,
    days = days.map { day ->
        RoutineDay(
            dayName = day.dayName,
            exercises = day.exercises.map { it.toDomain() }
        )
    }
)

fun GeneratedRoutine.toDto(): AiRoutineResponseDto = AiRoutineResponseDto(
    routineName = routineName,
    days = days.map { day ->
        AiRoutineDayDto(
            dayName = day.dayName,
            exercises = day.exercises.map { e ->
                AiRoutineExerciseDto(
                    exerciseName = e.exerciseName,
                    sets = e.sets,
                    repRangeLow = e.repRangeLow,
                    repRangeHigh = e.repRangeHigh,
                    targetRir = e.targetRir
                )
            }
        )
    }
)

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

/** Null when the stored JSON no longer decodes (the caller treats that row as missing). */
fun SavedRoutineEntity.toSavedRoutine(json: Json): SavedRoutine? = try {
    SavedRoutine(
        id = id,
        routine = json.decodeFromString(AiRoutineResponseDto.serializer(), routineJson).toDomain().copy(routineName = routineName),
        source = source.toDomain(),
        createdAtMillis = createdAtMillis,
        isActive = isActive
    )
} catch (e: IllegalArgumentException) { // SerializationException extends this
    null
}
