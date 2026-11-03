package com.autofit.data.mapper

import com.autofit.data.ai.dto.AiRoutineDayDto
import com.autofit.data.ai.dto.AiRoutineExerciseDto
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise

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
