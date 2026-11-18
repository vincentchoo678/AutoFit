package com.autofit.domain.settings

import com.autofit.domain.common.AutoFitConstants
import kotlinx.coroutines.flow.Flow

/** User preferences. Later specs add fields here. All local; none of it is ever sent to the AI. */
data class AppSettings(
    val autoWarmups: Boolean = true,
    val barWeightKg: Double = AutoFitConstants.DEFAULT_BAR_KG,
    val availablePlatesKg: List<Double> = AutoFitConstants.DEFAULT_PLATES_KG,
    /** Smallest real jump (kg) on the user's dumbbells, and on machine stacks / cables. */
    val dumbbellStepKg: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
    val machineStepKg: Float = AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
    val defaultRestCompoundSec: Int = AutoFitConstants.DEFAULT_REST_COMPOUND_SEC,
    val defaultRestIsolationSec: Int = AutoFitConstants.DEFAULT_REST_ISOLATION_SEC,
    /** Ongoing rest-timer notification + "Rest over" alert. Off = in-app only, no service. */
    val restNotifications: Boolean = true,
    /** The notification permission dialog is shown at most once per install (bookkeeping, not a preference). */
    val notificationPermissionAsked: Boolean = false,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    /** "Show RIR (advanced)": NEW / SOME users who switch it on see RIR like everyone else. */
    val showRirAdvanced: Boolean = false,
    /** The "My routines" block on the Routine tab is collapsed (it has no table row, so the flag lives here). */
    val myRoutinesCollapsed: Boolean = false,
    /** Show the "How do you feel today?" sheet when a workout starts. Off only hides that sheet; chips stay elsewhere. */
    val askCheckIn: Boolean = true
)

interface SettingsRepository {
    fun observe(): Flow<AppSettings>

    suspend fun current(): AppSettings

    suspend fun setAutoWarmups(enabled: Boolean)

    suspend fun setBarWeightKg(kg: Double)

    /** Callers must pass a non-empty list (see [togglePlate]); an empty list is ignored. */
    suspend fun setAvailablePlatesKg(plates: List<Double>)

    /** Values outside the option lists in AutoFitConstants are ignored. */
    suspend fun setDumbbellStepKg(kg: Float)

    suspend fun setMachineStepKg(kg: Float)

    /** Both rest setters clamp to [AutoFitConstants.REST_SETTING_MIN_SEC]..[AutoFitConstants.REST_SETTING_MAX_SEC]. */
    suspend fun setDefaultRestCompoundSec(seconds: Int)

    suspend fun setDefaultRestIsolationSec(seconds: Int)

    suspend fun setRestNotifications(enabled: Boolean)

    suspend fun markNotificationPermissionAsked()

    suspend fun setTheme(choice: ThemeChoice)

    suspend fun setShowRirAdvanced(enabled: Boolean)

    suspend fun setMyRoutinesCollapsed(collapsed: Boolean)

    suspend fun setAskCheckIn(enabled: Boolean)
}

/** Selecting or deselecting a plate; at least ONE plate must stay selected, so removing the last one is ignored. */
fun togglePlate(current: List<Double>, plate: Double): List<Double> {
    val next = if (plate in current) current - plate else current + plate
    return if (next.isEmpty()) current else next.sortedDescending()
}
