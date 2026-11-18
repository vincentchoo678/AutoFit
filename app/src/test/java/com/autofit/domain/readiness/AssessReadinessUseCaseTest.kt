package com.autofit.domain.readiness

import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.FinishWorkoutUseCase
import com.autofit.domain.workout.SessionEffort
import com.autofit.domain.workout.SessionSet
import com.autofit.domain.workout.WorkoutSessionSummary
import com.autofit.domain.workout.buildSessionSummary
import com.autofit.domain.workout.sessionRirDelta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// ---------------------------------------------------------------- fakes

private class FakeRhr(
    private val snapshot: RhrReadinessSnapshot = RhrReadinessSnapshot(null, emptyList()),
    private val fail: Boolean = false
) : RhrDataSource {
    override suspend fun getAvailability() = HealthConnectAvailability.Available
    override suspend fun hasRequiredPermissions() = true
    override suspend fun getRhrSnapshot(): RhrReadinessSnapshot {
        if (fail) throw IllegalStateException("Health Connect down")
        return snapshot
    }
}

private class FakeWorkouts(var last: WorkoutSessionSummary? = null) : WorkoutRepository {
    var completed = mutableListOf<Long>()
    var discarded = mutableListOf<Long>()
    override suspend fun startWorkout(routineDayName: String, routineId: Long?) = 1L
    override suspend fun completeWorkout(workoutId: Long) { completed += workoutId }
    val between = mutableListOf<Triple<Long, Long, Long>>()
    override suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long) { between += Triple(workoutId, startedAtMillis, completedAtMillis) }
    override suspend fun getUnfinishedWorkout(): com.autofit.domain.workout.UnfinishedWorkout? = null
    override suspend fun getLoggedSets(workoutId: Long): List<com.autofit.domain.workout.LoggedSetRecord> = emptyList()
    override suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long) { completed += workoutId }
    override suspend fun logSet(workoutId: Long, exerciseId: Long, setNumber: Int, weightKg: Float, reps: Int, rirAchieved: Float?, targetRir: Float, rirSource: com.autofit.domain.model.RirSource?, prescribedWeightKg: Float?, prescribedReps: Int?) = Unit
    override suspend fun setExerciseEffort(workoutId: Long, exerciseId: Long, tap: com.autofit.domain.model.EffortTap?) = Unit
    override suspend fun getPreviousSessionSetsBefore(exerciseId: Long, excludeWorkoutId: Long, beforeMillis: Long): List<com.autofit.domain.model.PreviousSet> = emptyList()
    override suspend fun replaceWorkout(workoutId: Long, exercises: List<com.autofit.domain.workout.EditedExercise>, times: com.autofit.domain.workout.WorkoutTimes?) = Unit
    override suspend fun logCardio(workoutId: Long, exerciseId: Long, result: com.autofit.domain.model.CardioResult) = Unit
    override suspend fun getLastCardioResult(exerciseId: Long): com.autofit.domain.model.CardioResult? = null
    override suspend fun removeExerciseFromWorkout(workoutId: Long, exerciseId: Long) = Unit
    override suspend fun unlogSet(workoutId: Long, exerciseId: Long, setNumber: Int) = Unit
    override suspend fun getPreviousSessionSets(exerciseId: Long, excludeWorkoutId: Long): List<PreviousSet> = emptyList()
    override suspend fun buildPerformanceLogForExercise(exerciseId: Long, exerciseName: String, targetRir: Float, experienceLevel: ExperienceLevel): PerformanceLog? = null
    override suspend fun getCompletedSessionsSince(sinceMillis: Long): List<com.autofit.domain.model.HistorySession> = emptyList()
    override suspend fun getRecentCompletedWorkouts(limit: Int): List<CompletedWorkoutSummary> = emptyList()
    override suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary? = null
    override suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary? = last
    override fun observeLastDoneByDay(): Flow<Map<String, Long>> = flowOf(emptyMap())
    override suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int) = Unit
    override suspend fun discardWorkout(workoutId: Long) { discarded += workoutId }
}

/** Mirrors the real repository's streak rule: RED = latest streak + 1, otherwise 0. */
private class FakeReadiness(var streak: Int = 0) : ReadinessRepository {
    var saves = 0
    override suspend fun saveReadinessAssessment(date: LocalDate, input: ReadinessInput, assessment: ReadinessAssessment): DailyReadinessRecord {
        saves++
        streak = if (assessment.level == ReadinessLevel.RED) streak + 1 else 0
        return DailyReadinessRecord(date, assessment, streak)
    }
    override suspend fun getAssessmentForDate(date: LocalDate): DailyReadinessRecord? = null
    override suspend fun getLatestAssessment(): DailyReadinessRecord? = null
    override suspend fun getConsecutiveRedFlagsStreak() = streak
    override fun observeRecentHistory(limit: Int): Flow<List<DailyReadinessRecord>> = flowOf(emptyList())
}

class AssessReadinessUseCaseTest {

    private val now = 1_000_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun session(delta: Float, daysAgo: Long, name: String = "Push A") = WorkoutSessionSummary(
        workoutId = 1, routineDayName = name, completedAtMillis = now - daysAgo * day, durationSeconds = 3000,
        totalSets = 3, totalVolumeKg = 100f, exercises = emptyList(),
        effort = SessionEffort(2f, 2f + delta, delta, ReadinessLevel.GREEN)
    )

    /** Baseline 60; today's reading chooses the RHR class: 61 GREEN, 63 YELLOW, 65 RED. */
    private fun rhr(today: Int) = RhrReadinessSnapshot(today, List(7) { 60 })

    private fun usecase(rhr: RhrDataSource, workouts: FakeWorkouts, readiness: FakeReadiness) =
        AssessReadinessUseCase(rhr, workouts, readiness, nowMillis = { now })

    private fun assess(
        rhr: RhrDataSource = FakeRhr(),
        last: WorkoutSessionSummary? = null,
        streak: Int = 0
    ) = runBlocking { usecase(rhr, FakeWorkouts(last), FakeReadiness(streak))() }

    // ---- 1. sessionRirDelta ----

    private fun set(achieved: Float, target: Float?) = SessionSet("X", 1, 50f, 8, achieved, target)

    @Test fun sessionRirDelta_meanOverSetsWithBothValues() {
        // (2.5-2) = +0.5, (1-2) = -1.0 -> mean -0.25; the set without a target is excluded.
        val delta = sessionRirDelta(listOf(set(2.5f, 2f), set(1f, 2f), set(0f, null)))
        assertEquals(-0.25, delta!!, 1e-9)
    }

    @Test fun sessionRirDelta_nullWhenNoSetHasATarget() {
        assertNull(sessionRirDelta(listOf(set(2f, null))))
        assertNull(sessionRirDelta(emptyList()))
    }

    @Test fun summaryEffortUsesSessionRirDelta() {
        val sets = listOf(set(2.5f, 2f), set(1f, 2f), set(0f, null))
        val summary = buildSessionSummary(1, "Push A", 0L, 60_000L, sets)
        assertEquals(sessionRirDelta(sets)!!.toFloat(), summary.effort!!.delta, 1e-6f)
    }

    // ---- 2-6 signals and fusion ----

    @Test fun bothSignals_worstWins() {
        val a = assess(FakeRhr(rhr(61)), session(-2f, 1)) // GREEN rhr + RED rir
        assertEquals(ReadinessLevel.RED, a.level)
        assertNotNull(a.rhrDeviationPct)
        assertEquals(-2f, a.rirDelta!!, 0f)
    }

    @Test fun rhrOnly_usesRhrClassification() {
        assertEquals(ReadinessLevel.GREEN, assess(FakeRhr(rhr(61))).level)
        assertEquals(ReadinessLevel.YELLOW, assess(FakeRhr(rhr(63))).level)
        val red = assess(FakeRhr(rhr(65)))
        assertEquals(ReadinessLevel.RED, red.level)
        assertNull(red.rirDelta)
        assertEquals(60, red.baselineBpm)
    }

    @Test fun rirOnly_whenHealthConnectNotGranted() {
        val a = assess(FakeRhr(), session(-0.5f, 2)) // empty snapshot = not granted
        assertEquals(ReadinessLevel.YELLOW, a.level)
        assertNull(a.rhrDeviationPct)
        assertEquals(ReadinessLevel.RED, assess(FakeRhr(), session(-2f, 2)).level)
    }

    @Test fun healthConnectFailure_behavesLikeNotGranted() {
        val failed = assess(FakeRhr(fail = true), session(-2f, 2))
        val notGranted = assess(FakeRhr(), session(-2f, 2))
        assertEquals(notGranted.level, failed.level)
        assertNull(failed.rhrDeviationPct)
    }

    @Test fun lastWorkoutEightDaysOld_rirIsAbsent() {
        val old = assess(FakeRhr(rhr(61)), session(-2f, 8))
        assertNull(old.rirDelta)
        assertEquals(ReadinessLevel.GREEN, old.level) // RHR alone
        assertNotNull(assess(FakeRhr(rhr(61)), session(-2f, 7)).rirDelta) // exactly 7 days still counts
    }

    @Test fun noSignals_isYellowNotEnoughData() {
        val a = assess()
        assertEquals(ReadinessLevel.YELLOW, a.level)
        assertFalse(a.hasData)
        assertEquals(listOf("Not enough data yet"), a.reasons)
    }

    // ---- 7. streak ----

    @Test fun streak_savedRedPlusCurrentRed_isDeload() {
        val a = assess(FakeRhr(rhr(65)), streak = 1)
        assertEquals(2, a.consecutiveReds)
        assertTrue(a.isDeload)
    }

    @Test fun streak_afterGreenResets_soCurrentRedIsOne() {
        // saved history [Red, Green] -> latest row's streak is 0
        val a = assess(FakeRhr(rhr(65)), streak = 0)
        assertEquals(1, a.consecutiveReds)
        assertFalse(a.isDeload)
    }

    @Test fun nonRedAssessment_doesNotAddToTheStreak() {
        val a = assess(FakeRhr(rhr(61)), streak = 1)
        assertEquals(1, a.consecutiveReds)
        assertFalse(a.isDeload)
    }

    // ---- 8-9 saving ----

    @Test fun assessing_neverSaves() {
        val readiness = FakeReadiness()
        val uc = usecase(FakeRhr(rhr(65)), FakeWorkouts(session(-2f, 1)), readiness)
        runBlocking { uc(); uc() }
        assertEquals(0, readiness.saves)
    }

    @Test fun finishing_savesExactlyOneRow_discardingSavesNone() {
        val readiness = FakeReadiness()
        val workouts = FakeWorkouts(session(-2f, 1))
        val assessment = runBlocking { usecase(FakeRhr(rhr(65)), workouts, readiness)() }
        val finish = FinishWorkoutUseCase(workouts, readiness)

        runBlocking { finish(42L, assessment, LocalDate.of(2026, 9, 17)) }
        assertEquals(1, readiness.saves)
        assertEquals(listOf(42L), workouts.completed)
        assertEquals(1, readiness.streak)

        // A discarded workout goes straight to discardWorkout and never reaches FinishWorkoutUseCase.
        runBlocking { workouts.discardWorkout(43L) }
        assertEquals(1, readiness.saves)
        assertEquals(listOf(43L), workouts.discarded)
    }

    private val utc = java.time.ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 9, 17)
    private fun millis(date: LocalDate, hour: Int) = date.atStartOfDay(utc).plusHours(hour.toLong()).toInstant().toEpochMilli()

    @Test fun backdatedFinish_savesNoReadinessRow_butStillCompletesWithTheChosenTimes() {
        val readiness = FakeReadiness()
        val workouts = FakeWorkouts(session(-2f, 1))
        val assessment = runBlocking { usecase(FakeRhr(rhr(65)), workouts, readiness)() }
        val yesterday = today.minusDays(1)
        val times = com.autofit.domain.workout.WorkoutTimes(millis(yesterday, 18), millis(yesterday, 19))

        runBlocking { FinishWorkoutUseCase(workouts, readiness)(42L, assessment, today, times, utc) }

        assertEquals(0, readiness.saves)
        assertEquals(listOf(Triple(42L, times.startMillis, times.endMillis)), workouts.between)
        assertTrue(workouts.completed.isEmpty()) // the automatic path (completed = now) was not used
    }

    @Test fun sameDayManualFinish_savesOneReadinessRow() {
        val readiness = FakeReadiness()
        val workouts = FakeWorkouts(session(-2f, 1))
        val assessment = runBlocking { usecase(FakeRhr(rhr(65)), workouts, readiness)() }
        val times = com.autofit.domain.workout.WorkoutTimes(millis(today, 8), millis(today, 9))

        runBlocking { FinishWorkoutUseCase(workouts, readiness)(42L, assessment, today, times, utc) }

        assertEquals(1, readiness.saves)
        assertEquals(1, workouts.between.size)
    }

    @Test fun openingReadinessThreeTimesOnARedDay_doesNotCreateADeload() {
        val readiness = FakeReadiness(streak = 0)
        val uc = usecase(FakeRhr(rhr(65)), FakeWorkouts(session(-2f, 1)), readiness)
        val results = runBlocking { List(3) { uc() } }
        results.forEach {
            assertEquals(1, it.consecutiveReds)
            assertFalse(it.isDeload)
        }
        assertEquals(0, readiness.saves)
        assertEquals(0, readiness.streak)
    }

    @Test fun redSessionFinishedThenRedAgain_nextAssessmentIsDeload() {
        val readiness = FakeReadiness()
        val workouts = FakeWorkouts(session(-2f, 1))
        val uc = usecase(FakeRhr(), workouts, readiness)
        val first = runBlocking { uc() }
        assertFalse(first.isDeload)
        runBlocking { FinishWorkoutUseCase(workouts, readiness)(1L, first, LocalDate.of(2026, 9, 17)) }
        assertTrue(runBlocking { uc() }.isDeload) // saved Red + current Red
    }

    // ---- beginner effort: no tap means no RIR signal ----

    private fun sessionWithoutEffort(daysAgo: Long) = WorkoutSessionSummary(
        workoutId = 1, routineDayName = "Push A", completedAtMillis = now - daysAgo * day, durationSeconds = 3000,
        totalSets = 3, totalVolumeKg = 100f, exercises = emptyList(), effort = null
    )

    @Test fun beginnerSessionWithNoTaps_isNotARirSignal_soReadinessIsYellowNotEnoughData() {
        val a = assess(FakeRhr(), sessionWithoutEffort(1))
        assertNull(a.rirDelta)
        assertFalse(a.hasData)
        assertEquals(ReadinessLevel.YELLOW, a.level)
    }

    @Test fun beginnerSessionWithNoTaps_leavesTheHeartRateSignalAlone() {
        val a = assess(FakeRhr(rhr(61)), sessionWithoutEffort(1))
        assertNull(a.rirDelta)
        assertEquals(ReadinessLevel.GREEN, a.level)
        assertTrue(a.hasData)
    }

    @Test fun lastEffort_comesFromTheMostRecentSession() {
        val rated = session(0f, 1).copy(mostlyEffort = com.autofit.domain.model.EffortTap.GOOD)
        assertEquals(com.autofit.domain.model.EffortTap.GOOD, assess(FakeRhr(), rated).lastEffort)
        assertNull(assess(FakeRhr(), session(0f, 1)).lastEffort)
    }
}
