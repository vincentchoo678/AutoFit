package com.autofit.domain.settings

import com.autofit.domain.common.AutoFitConstants
import kotlinx.coroutines.flow.Flow

/** User preferences. Later specs add fields here. All local; none of it is ever sent to the AI. */
data class AppSettings(
    val autoWarmups: Boolean = true,
    val barWeightKg: Double = AutoFitConstants.DEFAULT_BAR_KG,
    val availablePlatesKg: List<Double> = AutoFitConstants.DEFAULT_PLATES_KG
)

interface SettingsRepository {
    fun observe(): Flow<AppSettings>

    suspend fun current(): AppSettings

    suspend fun setAutoWarmups(enabled: Boolean)

    suspend fun setBarWeightKg(kg: Double)

    /** Callers must pass a non-empty list (see [togglePlate]); an empty list is ignored. */
    suspend fun setAvailablePlatesKg(plates: List<Double>)
}

/** Selecting or deselecting a plate; at least ONE plate must stay selected, so removing the last one is ignored. */
fun togglePlate(current: List<Double>, plate: Double): List<Double> {
    val next = if (plate in current) current - plate else current + plate
    return if (next.isEmpty()) current else next.sortedDescending()
}
