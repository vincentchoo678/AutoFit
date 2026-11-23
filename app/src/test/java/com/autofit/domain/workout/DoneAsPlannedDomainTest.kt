package com.autofit.domain.workout

import com.autofit.data.mapper.rirSourceFromDb
import com.autofit.data.mapper.toDb
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.SetOutcome
import com.autofit.domain.history.accuracySummary
import com.autofit.domain.history.outcome
import com.autofit.domain.history.prescriptionAccuracyCsv
import com.autofit.domain.model.RirSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/**
 * done-as-planned (owner decision option A): an untouched tick is stored as RirSource.PLANNED, an assumed RIR.
 * Accuracy, the session RIR delta and the session effort figure skip it; nothing else does.
 */
class DoneAsPlannedDomainTest {

    // ------------------------------------------------------------------ storage

    @Test fun planned_isStoredAsItsOwnText_andReadBack() {
        assertEquals("PLANNED", RirSource.PLANNED.toDb())
        assertEquals(RirSource.PLANNED, rirSourceFromDb("PLANNED"))
    }

    // ------------------------------------------------------------------ prescription accuracy (spec §3 row 5)

    private fun logged(n: Int, rir: Float, source: RirSource?) =
        LoggedSet(n, 60f, 8, rir, rirSource = source, prescribedWeightKg = 60f, prescribedReps = 8, targetRir = 2f)

    @Test fun aPlannedSet_isNotScored() {
        assertNull(logged(1, 2f, RirSource.PLANNED).outcome())
        assertEquals(SetOutcome.HIT, logged(1, 2f, RirSource.LOGGED).outcome())
    }

    @Test fun threePlannedAndOneTyped_accuracyScoresOnlyTheTypedSet() {
        val now = Instant.parse("2026-11-23T12:00:00Z")
        val sets = listOf(
            logged(1, 2f, RirSource.PLANNED), logged(2, 2f, RirSource.PLANNED), logged(3, 2f, RirSource.PLANNED),
            logged(4, 0f, RirSource.LOGGED) // typed RIR 0 vs target 2: too hard
        )
        val workout = CompletedWorkout(1, "A", now, now, 30, listOf(CompletedExercise(7, "Bench", false, sets)))
        val summary = accuracySummary(listOf(workout), now.toEpochMilli())
        assertEquals(1, summary.scored)
        assertEquals(1, summary.miss)
        // The evaluation CSV follows the same rule: one scored row.
        assertEquals(2, prescriptionAccuracyCsv(listOf(workout), ZoneOffset.UTC).trim().lines().size)
    }

    // ------------------------------------------------------------------ readiness RIR delta and session effort (spec §3 row 5)

    private fun session(n: Int, rir: Float, source: RirSource?) = SessionSet("Bench", n, 60f, 8, rir, 2f, rirSource = source)

    @Test fun threePlannedAndOneTyped_sessionRirDeltaUsesOnlyTheTypedSet() {
        val sets = listOf(
            session(1, 2f, RirSource.PLANNED), session(2, 2f, RirSource.PLANNED), session(3, 2f, RirSource.PLANNED),
            session(4, 1f, RirSource.LOGGED)
        )
        assertEquals(-1.0, sessionRirDelta(sets)!!, 1e-9) // not -0.25: the assumed sets carry no evidence
        val effort = buildSessionSummary(1, "Push", 0L, 60_000L, sets).effort!!
        assertEquals(1f, effort.avgAchievedRir, 1e-6f)
        assertEquals(-1f, effort.delta, 1e-6f)
    }

    @Test fun anAllPlannedSession_hasNoRirSignal() {
        // Consequence of the decision: no typed RIR = no effort figure, so readiness gets no RIR signal from it.
        val sets = listOf(session(1, 2f, RirSource.PLANNED), session(2, 2f, RirSource.PLANNED))
        assertNull(sessionRirDelta(sets))
        assertNull(buildSessionSummary(1, "Push", 0L, 60_000L, sets).effort)
        // Volume and set counts still include them: the sets were really done.
        assertEquals(2, buildSessionSummary(1, "Push", 0L, 60_000L, sets).totalSets)
    }
}
