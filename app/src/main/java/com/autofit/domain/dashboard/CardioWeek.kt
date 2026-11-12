package com.autofit.domain.dashboard

import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.weekStart
import com.autofit.domain.model.GeneratedRoutine
import java.time.LocalDate
import java.time.ZoneId

/** Cardio minutes logged in the current week (Mon-Sun), by the workout's start date. */
fun cardioMinutesThisWeek(workouts: List<CompletedWorkout>, today: LocalDate, zone: ZoneId): Int {
    val start = weekStart(today)
    return workouts
        .filter { weekStart(it.startedAt.atZone(zone).toLocalDate()) == start }
        .sumOf { it.cardioMinutes }
}

/** What the active routine plans per week: every day is done once, so the sum of its cardio items' minutes. */
fun plannedWeeklyCardioMinutes(routine: GeneratedRoutine?): Int =
    routine?.days.orEmpty().sumOf { day -> day.exercises.filter { it.isCardio }.sumOf { it.minutes } }
