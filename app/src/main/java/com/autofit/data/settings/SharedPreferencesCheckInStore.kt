package com.autofit.data.settings

import android.content.SharedPreferences
import com.autofit.domain.model.CheckIn
import com.autofit.domain.readiness.CheckInStore
import java.time.LocalDate

/** Date + value in SharedPreferences. No Room write; the answer is copied into readiness_history when a workout finishes. */
class SharedPreferencesCheckInStore(private val prefs: SharedPreferences) : CheckInStore {

    override fun today(date: LocalDate): CheckIn? {
        if (!isAsked(date)) return null
        return when (prefs.getString(KEY_VALUE, null)) {
            VALUE_FRESH -> CheckIn.FRESH
            VALUE_TIRED -> CheckIn.TIRED
            VALUE_RUN_DOWN -> CheckIn.RUN_DOWN
            else -> null
        }
    }

    override fun isAsked(date: LocalDate): Boolean = prefs.getLong(KEY_DAY, NO_DAY) == date.toEpochDay()

    override fun set(date: LocalDate, answer: CheckIn?) {
        val stored = when (answer) {
            CheckIn.FRESH -> VALUE_FRESH
            CheckIn.TIRED -> VALUE_TIRED
            CheckIn.RUN_DOWN -> VALUE_RUN_DOWN
            null -> null
        }
        prefs.edit().putLong(KEY_DAY, date.toEpochDay()).putString(KEY_VALUE, stored).apply()
    }

    companion object {
        const val FILE_NAME = "autofit_check_in"
        private const val KEY_DAY = "check_in_day"
        private const val KEY_VALUE = "check_in_value"
        private const val NO_DAY = Long.MIN_VALUE
        private const val VALUE_FRESH = "FRESH"
        private const val VALUE_TIRED = "TIRED"
        private const val VALUE_RUN_DOWN = "RUN_DOWN"
    }
}
