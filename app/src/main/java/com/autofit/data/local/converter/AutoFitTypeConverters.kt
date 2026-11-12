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

    @TypeConverter
    fun fromReadinessFlag(flag: ReadinessFlagDb): String = flag.name

    @TypeConverter
    fun toReadinessFlag(value: String): ReadinessFlagDb = ReadinessFlagDb.valueOf(value)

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

    @TypeConverter
    fun fromSwapSource(source: SwapSource): String = source.name

    @TypeConverter
    fun toSwapSource(value: String): SwapSource = SwapSource.valueOf(value)
}
