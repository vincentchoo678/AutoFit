package com.autofit.domain.dashboard

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.detectExercisePlateau
import com.autofit.domain.history.isPlateauSnoozed
import com.autofit.domain.history.PrKey
import com.autofit.domain.history.bestSet
import com.autofit.domain.history.setScore
import com.autofit.domain.history.weekStart
import com.autofit.domain.model.RoutineDay
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Pure, local helpers for the Today dashboard. Nothing here touches the AI.

/** The day after the last completed one in routine order (wrapping). No history or an unknown name -> first day. */
fun nextRoutineDay(routineDays: List<RoutineDay>, lastCompletedDayName: String?): RoutineDay? {
    if (routineDays.isEmpty()) return null
    val last = routineDays.indexOfFirst { it.dayName == lastCompletedDayName }
    return if (last < 0) routineDays.first() else routineDays[(last + 1) % routineDays.size]
}

data class DayFlag(val date: LocalDate, val done: Boolean, val isToday: Boolean)

data class WeekProgress(val days: List<DayFlag>, val count: Int, val goal: Int)

/** This week (Mon-Sun): which days had a workout, how many workouts, and the goal. */
fun weekProgress(workoutDates: List<LocalDate>, today: LocalDate, goalPerWeek: Int): WeekProgress {
    val start = weekStart(today)
    val inWeek = workoutDates.filter { weekStart(it) == start }
    val doneDays = inWeek.toSet()
    val days = (0L..6L).map { offset ->
        val d = start.plusDays(offset)
        DayFlag(d, done = d in doneDays, isToday = d == today)
    }
    return WeekProgress(days, count = inWeek.size, goal = goalPerWeek)
}

/**
 * Consecutive weeks with count >= goal. The current week counts only if it already meets the goal;
 * otherwise the streak is read from the last COMPLETED weeks backwards.
 */
fun goalStreakWeeks(workoutDates: List<LocalDate>, today: LocalDate, goalPerWeek: Int): Int {
    if (goalPerWeek <= 0) return 0
    val perWeek = workoutDates.groupingBy { weekStart(it) }.eachCount()
    val thisWeek = weekStart(today)
    var streak = if ((perWeek[thisWeek] ?: 0) >= goalPerWeek) 1 else 0
    var week = thisWeek.minusWeeks(1)
    while ((perWeek[week] ?: 0) >= goalPerWeek) {
        streak++
        week = week.minusWeeks(1)
    }
    return streak
}

data class Improver(val exerciseName: String, val percent: Double)

/**
 * The exercise with the largest score increase (e1RM, or reps for unloaded bodyweight) between its first and
 * last session in the last [days] days. Needs at least two sessions and a gain above zero.
 */
fun bestImprover(
    workouts: List<CompletedWorkout>,
    now: Instant,
    days: Int = AutoFitConstants.INSIGHT_IMPROVER_DAYS
): Improver? {
    val cutoff = now.minus(days.toLong(), ChronoUnit.DAYS)
    val recent = workouts.filter { it.finishedAt.isAfter(cutoff) }.sortedBy { it.finishedAt }
    val byExercise = mutableMapOf<Long, MutableList<Pair<CompletedExercise, Double>>>()
    for (w in recent) {
        for (ex in w.exercises) {
            val best = bestSet(ex) ?: continue
            val score = setScore(ex, best) ?: continue
            byExercise.getOrPut(ex.exerciseId) { mutableListOf() } += ex to score
        }
    }
    return byExercise.values
        .filter { it.size >= 2 }
        .mapNotNull { sessions ->
            val first = sessions.first().second
            val last = sessions.last().second
            if (first > 0 && last > first) Improver(sessions.last().first.name, (last - first) / first * 100.0) else null
        }
        .maxByOrNull { it.percent }
}

/**
 * Dashboard insights are TEMPLATE sentences filled with locally computed numbers; no AI and no generated text.
 * Rendered to wording in presentation.
 */
sealed interface Insight {
    data object DeloadDue : Insight
    data class WeeklyGoal(val count: Int, val goal: Int) : Insight
    data class BestImprover(val exerciseName: String, val percent: Double) : Insight
    data class Streak(val weeks: Int) : Insight
    data class Gap(val days: Int) : Insight
    data class Stalled(val exerciseName: String, val sessions: Int) : Insight
}

/** The most stalled exercise (see [stalledExercise]). */
data class StalledExercise(val exerciseName: String, val sessions: Int)

/**
 * The exercise that has stalled for the most sessions (ties: the one trained most recently), using the same plateau rule
 * as the Workout note. An exercise whose "Not now" snooze is still running is skipped ([snoozedOn] gives its snooze day).
 */
fun stalledExercise(
    workouts: List<CompletedWorkout>,
    now: Instant,
    today: LocalDate,
    snoozedOn: Map<Long, LocalDate> = emptyMap()
): StalledExercise? {
    val sessions = workouts.flatMap { w -> w.exercises.map { ExerciseSession(w.id, w.finishedAt, it) } }
    return sessions.groupBy { it.exercise.exerciseId }.entries
        .filterNot { (id, _) -> isPlateauSnoozed(snoozedOn[id], today) }
        .map { it.value }
        .mapNotNull { list ->
            detectExercisePlateau(list, now)?.let { p -> Triple(list.maxBy { it.finishedAt }, p.flatSessions, list.maxOf { it.finishedAt }) }
        }
        .maxWithOrNull(compareBy<Triple<ExerciseSession, Int, Instant>> { it.second }.thenBy { it.third })
        ?.let { StalledExercise(it.first.exercise.name, it.second) }
}

/** At most two insights, in this priority order: deload due, weekly goal, best improver, stalled, streak, gap. */
fun buildInsights(
    deloadDue: Boolean,
    weekCount: Int,
    goalPerWeek: Int,
    improver: Improver?,
    streakWeeks: Int,
    daysSinceLastWorkout: Int?,
    stalled: StalledExercise? = null
): List<Insight> = buildList {
    if (deloadDue) add(Insight.DeloadDue)
    if (goalPerWeek > 0 && weekCount >= goalPerWeek) add(Insight.WeeklyGoal(weekCount, goalPerWeek))
    if (improver != null) add(Insight.BestImprover(improver.exerciseName, improver.percent))
    if (stalled != null) add(Insight.Stalled(stalled.exerciseName, stalled.sessions))
    if (streakWeeks >= AutoFitConstants.INSIGHT_MIN_STREAK_WEEKS) add(Insight.Streak(streakWeeks))
    if (daysSinceLastWorkout != null && daysSinceLastWorkout >= AutoFitConstants.INSIGHT_GAP_DAYS) {
        add(Insight.Gap(daysSinceLastWorkout))
    }
}.take(2)

data class RecentPr(
    val workoutId: Long,
    val exercise: CompletedExercise,
    val set: LoggedSet,
    val finishedAt: Instant
)

/** Personal bests from the last [days] days, newest first, at most [limit]. */
fun recentPersonalBests(
    workouts: List<CompletedWorkout>,
    prs: Set<PrKey>,
    now: Instant,
    days: Int = AutoFitConstants.RECENT_PR_DAYS,
    limit: Int = AutoFitConstants.RECENT_PR_LIMIT
): List<RecentPr> {
    val cutoff = now.minus(days.toLong(), ChronoUnit.DAYS)
    return workouts
        .filter { it.finishedAt.isAfter(cutoff) }
        .flatMap { w ->
            w.exercises.mapNotNull { ex ->
                val set = ex.sets.firstOrNull { PrKey(w.id, ex.exerciseId, it.setNumber) in prs } ?: return@mapNotNull null
                RecentPr(w.id, ex, set, w.finishedAt)
            }
        }
        .sortedByDescending { it.finishedAt }
        .take(limit)
}
