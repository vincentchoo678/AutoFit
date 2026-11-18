package com.autofit.data.settings

import android.content.SharedPreferences
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.settings.AppSettings
import com.autofit.domain.settings.ThemeChoice
import com.autofit.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Settings on the platform SharedPreferences (no new dependency), behind the domain [SettingsRepository] port.
 * The current value is kept in a StateFlow that is refreshed after every write, so observers update at once.
 */
class SharedPreferencesSettingsRepository(private val prefs: SharedPreferences) : SettingsRepository {

    private val state = MutableStateFlow(read())

    override fun observe(): Flow<AppSettings> = state.asStateFlow()

    override suspend fun current(): AppSettings = state.value

    override suspend fun setAutoWarmups(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_WARMUPS, enabled).apply()
        state.value = read()
    }

    override suspend fun setBarWeightKg(kg: Double) {
        prefs.edit().putFloat(KEY_BAR_KG, kg.toFloat()).apply()
        state.value = read()
    }

    override suspend fun setAvailablePlatesKg(plates: List<Double>) {
        if (plates.isEmpty()) return // at least one plate must stay selected
        prefs.edit().putString(KEY_PLATES, plates.joinToString(",")).apply()
        state.value = read()
    }

    override suspend fun setDumbbellStepKg(kg: Float) {
        if (kg !in AutoFitConstants.DUMBBELL_STEP_OPTIONS_KG) return
        prefs.edit().putFloat(KEY_DUMBBELL_STEP, kg).apply()
        state.value = read()
    }

    override suspend fun setMachineStepKg(kg: Float) {
        if (kg !in AutoFitConstants.MACHINE_STEP_OPTIONS_KG) return
        prefs.edit().putFloat(KEY_MACHINE_STEP, kg).apply()
        state.value = read()
    }

    override suspend fun setDefaultRestCompoundSec(seconds: Int) {
        prefs.edit().putInt(KEY_REST_COMPOUND, clampRestSetting(seconds)).apply()
        state.value = read()
    }

    override suspend fun setDefaultRestIsolationSec(seconds: Int) {
        prefs.edit().putInt(KEY_REST_ISOLATION, clampRestSetting(seconds)).apply()
        state.value = read()
    }

    override suspend fun setRestNotifications(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REST_NOTIFICATIONS, enabled).apply()
        state.value = read()
    }

    override suspend fun markNotificationPermissionAsked() {
        prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
        state.value = read()
    }

    override suspend fun setTheme(choice: ThemeChoice) {
        prefs.edit().putString(KEY_THEME, themeToStored(choice)).apply()
        state.value = read()
    }

    override suspend fun setShowRirAdvanced(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_RIR, enabled).apply()
        state.value = read()
    }

    override suspend fun setMyRoutinesCollapsed(collapsed: Boolean) {
        prefs.edit().putBoolean(KEY_MY_ROUTINES_COLLAPSED, collapsed).apply()
        state.value = read()
    }

    override suspend fun setAskCheckIn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ASK_CHECK_IN, enabled).apply()
        state.value = read()
    }

    // Exhaustive whens (no valueOf): a renamed or new enum entry cannot silently break stored values.
    private fun themeToStored(choice: ThemeChoice): String = when (choice) {
        ThemeChoice.SYSTEM -> "system"
        ThemeChoice.LIGHT -> "light"
        ThemeChoice.DARK -> "dark"
    }

    private fun themeFromStored(value: String?): ThemeChoice = when (value) {
        "light" -> ThemeChoice.LIGHT
        "dark" -> ThemeChoice.DARK
        else -> ThemeChoice.SYSTEM // missing or unknown
    }

    private fun clampRestSetting(seconds: Int) =
        seconds.coerceIn(AutoFitConstants.REST_SETTING_MIN_SEC, AutoFitConstants.REST_SETTING_MAX_SEC)

    private fun read(): AppSettings {
        val defaults = AppSettings()
        val plates = prefs.getString(KEY_PLATES, null)
            ?.split(",")?.mapNotNull { it.trim().toDoubleOrNull() }?.filter { it > 0 }?.takeIf { it.isNotEmpty() }
        return AppSettings(
            autoWarmups = prefs.getBoolean(KEY_AUTO_WARMUPS, defaults.autoWarmups),
            barWeightKg = prefs.getFloat(KEY_BAR_KG, defaults.barWeightKg.toFloat()).toDouble(),
            availablePlatesKg = plates ?: defaults.availablePlatesKg,
            dumbbellStepKg = prefs.getFloat(KEY_DUMBBELL_STEP, defaults.dumbbellStepKg)
                .takeIf { it in AutoFitConstants.DUMBBELL_STEP_OPTIONS_KG } ?: defaults.dumbbellStepKg,
            machineStepKg = prefs.getFloat(KEY_MACHINE_STEP, defaults.machineStepKg)
                .takeIf { it in AutoFitConstants.MACHINE_STEP_OPTIONS_KG } ?: defaults.machineStepKg,
            defaultRestCompoundSec = clampRestSetting(prefs.getInt(KEY_REST_COMPOUND, defaults.defaultRestCompoundSec)),
            defaultRestIsolationSec = clampRestSetting(prefs.getInt(KEY_REST_ISOLATION, defaults.defaultRestIsolationSec)),
            restNotifications = prefs.getBoolean(KEY_REST_NOTIFICATIONS, defaults.restNotifications),
            notificationPermissionAsked = prefs.getBoolean(KEY_NOTIF_ASKED, defaults.notificationPermissionAsked),
            theme = themeFromStored(prefs.getString(KEY_THEME, null)),
            showRirAdvanced = prefs.getBoolean(KEY_SHOW_RIR, defaults.showRirAdvanced),
            myRoutinesCollapsed = prefs.getBoolean(KEY_MY_ROUTINES_COLLAPSED, defaults.myRoutinesCollapsed),
            askCheckIn = prefs.getBoolean(KEY_ASK_CHECK_IN, defaults.askCheckIn)
        )
    }

    companion object {
        const val FILE_NAME = "autofit_settings"
        private const val KEY_AUTO_WARMUPS = "auto_warmups"
        private const val KEY_BAR_KG = "bar_weight_kg"
        private const val KEY_PLATES = "available_plates_kg"
        private const val KEY_DUMBBELL_STEP = "dumbbell_step_kg"
        private const val KEY_MACHINE_STEP = "machine_step_kg"
        private const val KEY_REST_COMPOUND = "default_rest_compound_sec"
        private const val KEY_REST_ISOLATION = "default_rest_isolation_sec"
        private const val KEY_REST_NOTIFICATIONS = "rest_notifications"
        private const val KEY_NOTIF_ASKED = "notification_permission_asked"
        private const val KEY_THEME = "theme"
        private const val KEY_SHOW_RIR = "show_rir_advanced"
        private const val KEY_MY_ROUTINES_COLLAPSED = "my_routines_collapsed"
        private const val KEY_ASK_CHECK_IN = "ask_check_in"
    }
}
