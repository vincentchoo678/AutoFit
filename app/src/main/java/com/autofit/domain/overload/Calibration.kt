package com.autofit.domain.overload

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.history.SetOutcome

/** What the recent sessions of ONE exercise say about how the prescriptions fit this user. Local only. */
enum class Calibration { NORMAL, PUSH, EASE }

/**
 * [lastTwoSessions] holds the scored outcomes of each of the last two sessions (newest first); sessions with no scored
 * set must already be left out. Fewer than two sessions is always NORMAL.
 * - PUSH: in each of the two sessions every scored set was EASY.
 * - EASE: in each of the two sessions at least half the scored sets were MISS.
 * - NORMAL: otherwise.
 */
fun calibrationFor(lastTwoSessions: List<List<SetOutcome>>): Calibration {
    val sessions = lastTwoSessions.filter { it.isNotEmpty() }.take(2)
    if (sessions.size < 2) return Calibration.NORMAL
    if (sessions.all { s -> s.all { it == SetOutcome.EASY } }) return Calibration.PUSH
    if (sessions.all { s -> s.count { it == SetOutcome.MISS } >= s.size * AutoFitConstants.CALIBRATION_EASE_MISS_SHARE }) {
        return Calibration.EASE
    }
    return Calibration.NORMAL
}
