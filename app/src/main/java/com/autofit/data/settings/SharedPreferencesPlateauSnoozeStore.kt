package com.autofit.data.settings

import android.content.SharedPreferences
import com.autofit.domain.workout.PlateauSnoozeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** One epoch-day per exercise id. Tiny, so no table. */
class SharedPreferencesPlateauSnoozeStore(private val prefs: SharedPreferences) : PlateauSnoozeStore {

    override suspend fun snoozedOn(exerciseId: Long): LocalDate? = withContext(Dispatchers.IO) {
        val key = key(exerciseId)
        if (prefs.contains(key)) LocalDate.ofEpochDay(prefs.getLong(key, 0L)) else null
    }

    override suspend fun snooze(exerciseId: Long, date: LocalDate) {
        withContext(Dispatchers.IO) { prefs.edit().putLong(key(exerciseId), date.toEpochDay()).apply() }
    }

    private fun key(exerciseId: Long) = "snooze_$exerciseId"

    companion object {
        const val FILE_NAME = "autofit_plateau_snooze"
    }
}
