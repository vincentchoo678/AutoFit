package com.autofit.data.local.converter

import androidx.room.TypeConverter
import com.autofit.data.local.entity.ReadinessFlagDb
import com.autofit.data.local.entity.SwapSource
import com.autofit.data.local.entity.TrackingTypeDb

/**
 * SQLite has no native enum type, so every enum column in the schema
 * (ReadinessHistoryEntity.evaluatedFlag, ExerciseSwapCacheEntity.source)
 * is stored as its String name and converted back on read.
 */
class AutoFitTypeConverters {

    // Exhaustive `when` (not valueOf): an unknown stored value degrades to YELLOW (rule 6: unknown is never Green)
    // instead of crashing the row read.
    @TypeConverter
    fun fromReadinessFlag(flag: ReadinessFlagDb): String = when (flag) {
        ReadinessFlagDb.GREEN -> "GREEN"
        ReadinessFlagDb.YELLOW -> "YELLOW"
        ReadinessFlagDb.RED -> "RED"
    }

    @TypeConverter
    fun toReadinessFlag(value: String): ReadinessFlagDb = when (value) {
        "GREEN" -> ReadinessFlagDb.GREEN
        "RED" -> ReadinessFlagDb.RED
        else -> ReadinessFlagDb.YELLOW
    }

    // Exhaustive `when` (not valueOf): an unknown stored value degrades to STRENGTH instead of crashing.
    @TypeConverter
    fun fromTrackingType(type: TrackingTypeDb): String = when (type) {
        TrackingTypeDb.STRENGTH -> "STRENGTH"
        TrackingTypeDb.CARDIO -> "CARDIO"
    }

    @TypeConverter
    fun toTrackingType(value: String): TrackingTypeDb = when (value) {
        "CARDIO" -> TrackingTypeDb.CARDIO
        else -> TrackingTypeDb.STRENGTH
    }

    // Exhaustive `when` (not valueOf): an unknown stored value degrades to CLOUD_AI, the only source written today.
    @TypeConverter
    fun fromSwapSource(source: SwapSource): String = when (source) {
        SwapSource.CLOUD_AI -> "CLOUD_AI"
        SwapSource.MANUAL -> "MANUAL"
        SwapSource.SEED -> "SEED"
    }

    @TypeConverter
    fun toSwapSource(value: String): SwapSource = when (value) {
        "MANUAL" -> SwapSource.MANUAL
        "SEED" -> SwapSource.SEED
        else -> SwapSource.CLOUD_AI
    }
}
