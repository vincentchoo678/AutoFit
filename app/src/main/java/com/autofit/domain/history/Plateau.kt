package com.autofit.domain.history

import com.autofit.domain.common.AutoFitConstants
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Plateau note: pure, local maths. It only informs the user; no prescription ever reads it.

/** [flatSessions] newest sessions did not beat the [earlierBest] score (best of them = [recentBest]). */
data class Plateau(val flatSessions: Int, val recentBest: Double, val earlierBest: Double)

/**
 * [sessionScores] are one score per session, oldest to newest. A plateau needs
 * [AutoFitConstants.PLATEAU_MIN_HISTORY] scores, and the best of the newest [AutoFitConstants.PLATEAU_SESSIONS] must be
 * less than [AutoFitConstants.PLATEAU_MIN_GAIN_PERCENT] above the best of everything earlier (exactly that gain is
 * progress, not a plateau).
 */
fun detectPlateau(sessionScores: List<Double>): Plateau? {
    val window = AutoFitConstants.PLATEAU_SESSIONS
    if (sessionScores.size < AutoFitConstants.PLATEAU_MIN_HISTORY || sessionScores.size <= window) return null
    val earlierBest = sessionScores.dropLast(window).max()
    val recentBest = sessionScores.takeLast(window).max()
    if (earlierBest <= 0.0) return null
    val gainPercent = (recentBest - earlierBest) / earlierBest * 100.0
    // Small epsilon: a gain of exactly the minimum must not be called flat because of floating point.
    return if (gainPercent < AutoFitConstants.PLATEAU_MIN_GAIN_PERCENT - 1e-9) Plateau(window, recentBest, earlierBest) else null
}

/**
 * Plateau of one exercise from its sessions (any order). Score per session = best [setScore] of it; sessions with no
 * score (cardio, long weighted sets) are skipped; only the last [AutoFitConstants.PLATEAU_LOOKBACK_DAYS] days count.
 * No plateau when the last session is older than [AutoFitConstants.LAYOFF_HOLD_DAYS]: that is a break, not a stall.
 */
fun detectExercisePlateau(sessions: List<ExerciseSession>, now: Instant): Plateau? {
    val cutoff = now.minus(AutoFitConstants.PLATEAU_LOOKBACK_DAYS.toLong(), ChronoUnit.DAYS)
    val scored = sessions
        .filter { it.finishedAt.isAfter(cutoff) && !it.exercise.isCardio }
        .sortedBy { it.finishedAt }
        .mapNotNull { s -> s.exercise.sets.mapNotNull { setScore(s.exercise, it) }.maxOrNull()?.let { s.finishedAt to it } }
    val last = scored.lastOrNull() ?: return null
    if (Duration.between(last.first, now).toDays() > AutoFitConstants.LAYOFF_HOLD_DAYS) return null
    return detectPlateau(scored.map { it.second })
}

/** The "Not now" snooze: hidden for [AutoFitConstants.PLATEAU_SNOOZE_DAYS] days from the day it was tapped. */
fun isPlateauSnoozed(snoozedOn: LocalDate?, today: LocalDate): Boolean =
    snoozedOn != null && ChronoUnit.DAYS.between(snoozedOn, today) < AutoFitConstants.PLATEAU_SNOOZE_DAYS
