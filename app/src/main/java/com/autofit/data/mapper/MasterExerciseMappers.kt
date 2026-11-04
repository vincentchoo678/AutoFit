package com.autofit.data.mapper

import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.domain.model.MasterExercise

fun MasterExerciseEntity.toDomain(): MasterExercise = MasterExercise(
    id = id,
    name = name,
    primaryMuscleGroup = primaryMuscleGroup,
    equipmentType = equipmentType,
    isCompound = isCompound,
    requiredEquipment = parseEquipmentSet(requiredEquipment),
    isCustom = isCustom
)

fun MasterExercise.toEntity(): MasterExerciseEntity = MasterExerciseEntity(
    id = id,
    name = name,
    primaryMuscleGroup = primaryMuscleGroup,
    equipmentType = equipmentType,
    isCompound = isCompound,
    requiredEquipment = requiredEquipment.toDbString(),
    isCustom = isCustom
)
