package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A chosen start and end for a finished workout (epoch millis). */
data class WorkoutTimes(val startMillis: Long, val endMillis: Long)

enum class WorkoutTimesError(val message: String) {
    END_NOT_AFTER_START("The end time must be after the start time."),
    TOO_SHORT("A workout must last at least ${AutoFitConstants.MIN_WORKOUT_DURATION_MINUTES} minute."),
    TOO_LONG("A workout can last at most ${AutoFitConstants.MAX_WORKOUT_DURATION_HOURS} hours."),
    END_IN_FUTURE("The end time can't be in the future."),
    START_TOO_OLD("The start can't be more than ${AutoFitConstants.MAX_BACKDATE_DAYS} days ago.")
}

private const val MINUTE_MILLIS = 60_000L
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val DAY_MILLIS = 24 * HOUR_MILLIS

/** Null = valid. Every limit is inclusive (exactly 6 h, 1 min, 30 days, now + 1 min of skew are all allowed). */
fun validateWorkoutTimes(startMillis: Long, endMillis: Long, nowMillis: Long): WorkoutTimesError? {
    val duration = endMillis - startMillis
    return when {
        duration <= 0 -> WorkoutTimesError.END_NOT_AFTER_START
        duration < AutoFitConstants.MIN_WORKOUT_DURATION_MINUTES * MINUTE_MILLIS -> WorkoutTimesError.TOO_SHORT
        duration > AutoFitConstants.MAX_WORKOUT_DURATION_HOURS * HOUR_MILLIS -> WorkoutTimesError.TOO_LONG
        endMillis > nowMillis + AutoFitConstants.WORKOUT_CLOCK_SKEW_MINUTES * MINUTE_MILLIS -> WorkoutTimesError.END_IN_FUTURE
        startMillis < nowMillis - AutoFitConstants.MAX_BACKDATE_DAYS * DAY_MILLIS -> WorkoutTimesError.START_TOO_OLD
        else -> null
    }
}

/**
 * The readiness assessment is made TODAY, so it is only filed when the workout started today. A backdated workout
 * would otherwise put today's assessment on the wrong day (or overwrite that day's row).
 */
fun shouldSaveReadiness(times: WorkoutTimes?, today: LocalDate, zone: ZoneId): Boolean =
    times == null || Instant.ofEpochMilli(times.startMillis).atZone(zone).toLocalDate() == today

/** Joins a picked date with two times of day (minutes since midnight) in [zone]. */
fun timesFromForm(date: LocalDate, startMinuteOfDay: Int, endMinuteOfDay: Int, zone: ZoneId): WorkoutTimes {
    fun at(minute: Int) = date.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()
    return WorkoutTimes(at(startMinuteOfDay), at(endMinuteOfDay))
}
