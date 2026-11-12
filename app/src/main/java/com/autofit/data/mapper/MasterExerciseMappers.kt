package com.autofit.data.mapper

import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.TrackingTypeDb
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType

fun TrackingType.toDb(): TrackingTypeDb = when (this) {
    TrackingType.STRENGTH -> TrackingTypeDb.STRENGTH
    TrackingType.CARDIO -> TrackingTypeDb.CARDIO
}

fun TrackingTypeDb.toDomain(): TrackingType = when (this) {
    TrackingTypeDb.STRENGTH -> TrackingType.STRENGTH
    TrackingTypeDb.CARDIO -> TrackingType.CARDIO
}

fun MasterExerciseEntity.toDomain(): MasterExercise = MasterExercise(
    id = id,
    name = name,
    primaryMuscleGroup = primaryMuscleGroup,
    equipmentType = equipmentType,
    isCompound = isCompound,
    requiredEquipment = parseEquipmentSet(requiredEquipment),
    isCustom = isCustom,
    trackingType = trackingType.toDomain()
)

fun MasterExercise.toEntity(): MasterExerciseEntity = MasterExerciseEntity(
    id = id,
    name = name,
    primaryMuscleGroup = primaryMuscleGroup,
    equipmentType = equipmentType,
    isCompound = isCompound,
    requiredEquipment = requiredEquipment.toDbString(),
    isCustom = isCustom,
    trackingType = trackingType.toDb()
)
