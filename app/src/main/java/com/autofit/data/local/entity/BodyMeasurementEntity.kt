package com.autofit.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Data-layer measurement kind, stored as TEXT. Kept separate from the domain enum; see data/mapper/MeasurementMappers.kt. */
enum class MeasurementTypeDb { WEIGHT, BODY_FAT, WAIST }

/** One body measurement (schema v6). Local only; never part of any AI payload. */
@Entity(
    tableName = "body_measurements",
    indices = [Index(value = ["type", "measuredAt"])] // generates index_body_measurements_type_measuredAt
)
data class BodyMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: MeasurementTypeDb,
    val value: Double,
    val measuredAt: Long
)
