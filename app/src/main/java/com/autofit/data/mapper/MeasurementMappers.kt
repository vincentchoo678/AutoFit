package com.autofit.data.mapper

import com.autofit.data.local.entity.BodyMeasurementEntity
import com.autofit.data.local.entity.MeasurementTypeDb
import com.autofit.domain.measurements.Measurement
import com.autofit.domain.measurements.MeasurementType
import java.time.Instant

// Exhaustive `when`s (never valueOf): a new enum entry fails to compile here instead of mismatching at runtime.

fun MeasurementTypeDb.toDomain(): MeasurementType = when (this) {
    MeasurementTypeDb.WEIGHT -> MeasurementType.WEIGHT
    MeasurementTypeDb.BODY_FAT -> MeasurementType.BODY_FAT
    MeasurementTypeDb.WAIST -> MeasurementType.WAIST
}

fun MeasurementType.toDb(): MeasurementTypeDb = when (this) {
    MeasurementType.WEIGHT -> MeasurementTypeDb.WEIGHT
    MeasurementType.BODY_FAT -> MeasurementTypeDb.BODY_FAT
    MeasurementType.WAIST -> MeasurementTypeDb.WAIST
}

fun BodyMeasurementEntity.toDomain(): Measurement =
    Measurement(id = id, type = type.toDomain(), value = value, measuredAt = Instant.ofEpochMilli(measuredAt))
