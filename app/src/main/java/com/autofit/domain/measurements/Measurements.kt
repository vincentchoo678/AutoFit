package com.autofit.domain.measurements

import com.autofit.domain.common.AutoFitConstants
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

enum class MeasurementType(val label: String, val unit: String, val min: Double, val max: Double) {
    WEIGHT("Weight", "kg", AutoFitConstants.WEIGHT_MIN_KG, AutoFitConstants.WEIGHT_MAX_KG),
    BODY_FAT("Body fat", "%", AutoFitConstants.BODY_FAT_MIN_PERCENT, AutoFitConstants.BODY_FAT_MAX_PERCENT),
    WAIST("Waist", "cm", AutoFitConstants.WAIST_MIN_CM, AutoFitConstants.WAIST_MAX_CM)
}

data class Measurement(val id: Long, val type: MeasurementType, val value: Double, val measuredAt: Instant)

/** Local only (CLAUDE.md hybrid boundary): measurements never reach the AI. */
interface MeasurementRepository {
    /** Newest first. */
    fun observe(type: MeasurementType): Flow<List<Measurement>>

    fun observeLatestAll(): Flow<Map<MeasurementType, Measurement>>

    suspend fun add(type: MeasurementType, value: Double, at: Instant)

    suspend fun delete(id: Long)
}

sealed interface MeasurementInput {
    /** [value] already rounded to one decimal place. */
    data class Valid(val value: Double) : MeasurementInput

    data class Invalid(val message: String) : MeasurementInput
}

/** Parses what the user typed (comma or dot) and checks the allowed range. One decimal place is kept. */
fun parseMeasurement(type: MeasurementType, text: String): MeasurementInput {
    val number = text.trim().replace(',', '.').toDoubleOrNull()
        ?: return MeasurementInput.Invalid("Enter a number.")
    if (!number.isFinite()) return MeasurementInput.Invalid("Enter a number.")
    val value = (number * 10).roundToLong() / 10.0
    return if (value in type.min..type.max) {
        MeasurementInput.Valid(value)
    } else {
        MeasurementInput.Invalid("Enter ${plain(type.min)} to ${plain(type.max)} ${type.unit}.")
    }
}

private fun plain(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

data class MeasurementTrend(
    val latest: Double?,
    /** Latest minus the reference value; null with fewer than two entries. */
    val change: Double?,
    /** Oldest first, only the last `days` days (for the sparkline). */
    val points: List<Pair<Instant, Double>>
)

/**
 * [entries] newest first. Change is measured against the newest entry that is at least [days] old, or the
 * oldest entry when none is that old (so a short history still shows a change).
 */
fun measurementTrend(
    entries: List<Measurement>,
    now: Instant,
    days: Int = AutoFitConstants.MEASUREMENT_TREND_DAYS
): MeasurementTrend {
    val latest = entries.firstOrNull() ?: return MeasurementTrend(null, null, emptyList())
    val cutoff = now.minus(days.toLong(), ChronoUnit.DAYS)
    val reference = entries.firstOrNull { !it.measuredAt.isAfter(cutoff) } ?: entries.last()
    val change = if (entries.size < 2) null else latest.value - reference.value
    val points = entries.filter { it.measuredAt.isAfter(cutoff) }.sortedBy { it.measuredAt }.map { it.measuredAt to it.value }
    return MeasurementTrend(latest.value, change, points)
}
