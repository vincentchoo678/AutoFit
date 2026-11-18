package com.autofit.domain.workout

import java.time.LocalDate

/** Remembers the day "Not now" was tapped on the plateau note, per exercise id. No table: SharedPreferences. */
interface PlateauSnoozeStore {
    suspend fun snoozedOn(exerciseId: Long): LocalDate?
    suspend fun snooze(exerciseId: Long, date: LocalDate)
}

object NoPlateauSnoozeStore : PlateauSnoozeStore {
    override suspend fun snoozedOn(exerciseId: Long): LocalDate? = null
    override suspend fun snooze(exerciseId: Long, date: LocalDate) = Unit
}
