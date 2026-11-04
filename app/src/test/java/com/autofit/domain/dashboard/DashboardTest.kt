package com.autofit.domain.dashboard

import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.PrKey
import com.autofit.domain.model.RoutineDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class DashboardTest {

    // ---- nextRoutineDay ----

    private val days = listOf("Push", "Pull", "Legs").map { RoutineDay(it, emptyList()) }

    @Test fun nextRoutineDay_advancesAndWraps() {
        assertEquals("Pull", nextRoutineDay(days, "Push")!!.dayName)
        assertEquals("Push", nextRoutineDay(days, "Legs")!!.dayName) // wraps
    }

    @Test fun nextRoutineDay_unknownOrNoHistory_isFirst() {
        assertEquals("Push", nextRoutineDay(days, "Something else")!!.dayName)
        assertEquals("Push", nextRoutineDay(days, null)!!.dayName)
        assertNull(nextRoutineDay(emptyList(), "Push"))
    }

    // ---- weekProgress ----

    private val wed = LocalDate.of(2026, 11, 4) // week of Mon 2 Nov

    @Test fun weekProgress_flagsDaysAndCounts() {
        val p = weekProgress(listOf(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3), LocalDate.of(2026, 10, 30)), wed, 4)
        assertEquals(2, p.count)
        assertEquals(4, p.goal)
        assertEquals(7, p.days.size)
        assertEquals(listOf(true, true, false, false, false, false, false), p.days.map { it.done })
        assertEquals(LocalDate.of(2026, 11, 2), p.days.first().date) // Monday
        assertEquals(listOf(false, false, true, false, false, false, false), p.days.map { it.isToday })
    }

    @Test fun weekProgress_emptyIsAllZero() {
        val p = weekProgress(emptyList(), wed, 3)
        assertEquals(0, p.count)
        assertTrue(p.days.none { it.done })
    }

    // ---- goalStreakWeeks ----

    private fun week(mondayIso: String, n: Int): List<LocalDate> = List(n) { LocalDate.parse(mondayIso).plusDays(it.toLong()) }

    @Test fun streak_countsCompletedWeeks_currentPartialDoesNotBreakIt() {
        val dates = week("2026-10-19", 3) + week("2026-10-26", 3) + week("2026-11-02", 1) // goal 3; current week 1 of 3
        assertEquals(2, goalStreakWeeks(dates, wed, 3))
    }

    @Test fun streak_brokenByOneShortWeek() {
        val dates = week("2026-10-12", 3) + week("2026-10-19", 2) + week("2026-10-26", 3)
        assertEquals(1, goalStreakWeeks(dates, wed, 3)) // only the week of 26 Oct
    }

    @Test fun streak_goalMetThisWeekCounts() {
        val dates = week("2026-10-26", 3) + week("2026-11-02", 3)
        assertEquals(2, goalStreakWeeks(dates, wed, 3))
        assertEquals(0, goalStreakWeeks(emptyList(), wed, 3))
        assertEquals(0, goalStreakWeeks(dates, wed, 0))
    }

    // ---- insights ----

    private val now = Instant.parse("2026-11-04T12:00:00Z")

    private fun workout(id: Long, daysAgo: Long, exId: Long, name: String, kg: Float, reps: Int): CompletedWorkout {
        val t = now.minus(daysAgo, ChronoUnit.DAYS)
        return CompletedWorkout(id, "Day", t, t, 50, listOf(CompletedExercise(exId, name, false, listOf(LoggedSet(1, kg, reps, 2f)))))
    }

    @Test fun bestImprover_needsTwoSessionsAndAGain() {
        val one = listOf(workout(1, 3, 1, "Bench", 100f, 5))
        assertNull(bestImprover(one, now))
        val flat = listOf(workout(1, 10, 1, "Bench", 100f, 5), workout(2, 3, 1, "Bench", 100f, 5))
        assertNull(bestImprover(flat, now))
    }

    @Test fun bestImprover_picksLargestGain_ignoresOldSessions() {
        val workouts = listOf(
            workout(1, 20, 1, "Bench", 100f, 5), workout(2, 3, 1, "Bench", 105f, 5),   // +5%
            workout(3, 20, 2, "Squat", 100f, 5), workout(4, 3, 2, "Squat", 120f, 5),   // +20%
            workout(5, 60, 3, "Row", 50f, 5), workout(6, 3, 3, "Row", 80f, 5)          // first session outside 28 days -> one session only
        )
        val best = bestImprover(workouts, now)!!
        assertEquals("Squat", best.exerciseName)
        assertEquals(20.0, best.percent, 0.5)
    }

    @Test fun insights_priorityOrderAndMaxTwo() {
        val improver = Improver("Squat", 12.0)
        val all = buildInsights(true, 4, 4, improver, 3, 9)
        assertEquals(listOf(Insight.DeloadDue, Insight.WeeklyGoal(4, 4)), all)

        val noDeload = buildInsights(false, 4, 4, improver, 3, null)
        assertEquals(listOf(Insight.WeeklyGoal(4, 4), Insight.BestImprover("Squat", 12.0)), noDeload)

        assertEquals(listOf(Insight.Streak(2)), buildInsights(false, 1, 4, null, 2, 2))
        assertEquals(emptyList<Insight>(), buildInsights(false, 1, 4, null, 1, 2))
    }

    @Test fun insights_sevenDayGap() {
        assertEquals(listOf(Insight.Gap(7)), buildInsights(false, 0, 3, null, 0, 7))
        assertEquals(emptyList<Insight>(), buildInsights(false, 0, 3, null, 0, 6))
    }

    // ---- recent PRs ----

    @Test fun recentPersonalBests_windowOrderAndLimit() {
        val ws = listOf(
            workout(1, 2, 1, "A", 100f, 5), workout(2, 5, 2, "B", 100f, 5),
            workout(3, 8, 3, "C", 100f, 5), workout(4, 12, 4, "D", 100f, 5), workout(5, 30, 5, "E", 100f, 5)
        )
        val prs = ws.map { PrKey(it.id, it.exercises.single().exerciseId, 1) }.toSet()
        val recent = recentPersonalBests(ws, prs, now)
        assertEquals(listOf("A", "B", "C"), recent.map { it.exercise.name }) // limit 3, newest first
        assertEquals(listOf("A", "B", "C", "D"), recentPersonalBests(ws, prs, now, limit = 10).map { it.exercise.name }) // E is 30 days old
    }
}
