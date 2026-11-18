package com.autofit.domain.workout

import com.autofit.domain.model.CompletedWorkoutSummary
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.WorkoutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private class FakeWorkoutStore(var unfinished: UnfinishedWorkout?) : WorkoutRepository {
    val discarded = mutableListOf<Long>()
    val completedAt = mutableMapOf<Long, Long>()
    override suspend fun startWorkout(routineDayName: String, routineId: Long?) = 1L
    override suspend fun getUnfinishedWorkout() = unfinished
    override suspend fun getLoggedSets(workoutId: Long): List<LoggedSetRecord> = emptyList()
    override suspend fun completeWorkoutAt(workoutId: Long, completedAtMillis: Long) {
        completedAt[workoutId] = completedAtMillis
        unfinished = null
    }
    override suspend fun completeWorkout(workoutId: Long) = Unit
    override suspend fun completeWorkoutBetween(workoutId: Long, startedAtMillis: Long, completedAtMillis: Long) = Unit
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
    override suspend fun getRecentCompletedWorkouts(limit: Int): List<CompletedWorkoutSummary> = emptyList()
    override suspend fun getCompletedSessionsSince(sinceMillis: Long): List<com.autofit.domain.model.HistorySession> = emptyList()
    override suspend fun getWorkoutSessionSummary(workoutId: Long): WorkoutSessionSummary? = null
    override suspend fun getLastCompletedSessionSummary(): WorkoutSessionSummary? = null
    override fun observeLastDoneByDay(): Flow<Map<String, Long>> = flowOf(emptyMap())
    override suspend fun deleteSetAndRenumber(workoutId: Long, exerciseId: Long, setNumber: Int) = Unit
    override suspend fun discardWorkout(workoutId: Long) {
        discarded += workoutId
        if (unfinished?.id == workoutId) unfinished = null
    }
}

private class CountingReadiness : ReadinessRepository {
    var saves = 0
    override suspend fun saveReadinessAssessment(date: LocalDate, input: ReadinessInput, assessment: ReadinessAssessment): DailyReadinessRecord {
        saves++
        return DailyReadinessRecord(date, assessment, 0)
    }
    override suspend fun getAssessmentForDate(date: LocalDate): DailyReadinessRecord? = null
    override suspend fun getLatestAssessment(): DailyReadinessRecord? = null
    override suspend fun getConsecutiveRedFlagsStreak() = 0
    override fun observeRecentHistory(limit: Int): Flow<List<DailyReadinessRecord>> = flowOf(emptyList())
}

private object NoRhr : RhrDataSource {
    override suspend fun getAvailability() = HealthConnectAvailability.PermissionsNotGranted
    override suspend fun hasRequiredPermissions() = false
    override suspend fun getRhrSnapshot() = RhrReadinessSnapshot(null, emptyList())
}

class ResumeLogicTest {

    private val hour = 60L * 60 * 1000
    private val now = 1_000_000_000_000L

    private fun unfinished(startedHoursAgo: Long, sets: Int, lastSetHoursAgo: Long? = startedHoursAgo - 1) = UnfinishedWorkout(
        id = 5, dayName = "Push A", routineId = 1, startedAtMillis = now - startedHoursAgo * hour, setCount = sets,
        lastSetMillis = if (sets == 0) null else lastSetHoursAgo?.let { now - it * hour }
    )

    // ---- 2. detection ----

    @Test fun detection_noneRecentOldAndOldEmpty() = runBlocking {
        assertEquals(UnfinishedStatus.None, classifyUnfinished(null, now))
        assertTrue(classifyUnfinished(unfinished(2, 3), now) is UnfinishedStatus.Recent)
        assertTrue(classifyUnfinished(unfinished(12, 3), now) is UnfinishedStatus.Recent) // exactly 12 h is still resumable
        assertTrue(classifyUnfinished(unfinished(13, 3), now) is UnfinishedStatus.Stale)

        // The use case also auto-discards an old workout with 0 sets, silently.
        val store = FakeWorkoutStore(unfinished(30, 0))
        assertEquals(UnfinishedStatus.None, ResolveUnfinishedWorkoutUseCase(store)(now))
        assertEquals(listOf(5L), store.discarded)

        // An old one WITH sets is kept and offered.
        val kept = FakeWorkoutStore(unfinished(30, 4))
        assertTrue(ResolveUnfinishedWorkoutUseCase(kept)(now) is UnfinishedStatus.Stale)
        assertTrue(kept.discarded.isEmpty())
    }

    // ---- 3. Save it ----

    @Test fun saveIt_completesAtTheLastSetAndSavesOneReadinessRow() = runBlocking {
        val workout = unfinished(startedHoursAgo = 20, sets = 3, lastSetHoursAgo = 19)
        val store = FakeWorkoutStore(workout)
        val readiness = CountingReadiness()
        val assess = AssessReadinessUseCase(NoRhr, store, readiness, nowMillis = { now })

        // "today" is the day of the last set (review M4: only a same-day save files a readiness row).
        SaveUnfinishedWorkoutUseCase(store, readiness, assess)(workout, dateOf(now - 19 * hour), ZoneOffset.UTC)

        assertEquals(now - 19 * hour, store.completedAt[5L]) // time of its last logged set, not "now"
        assertEquals(1, readiness.saves)
        assertNull(store.unfinished)
    }

    private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

    // Review M4: a workout from two days ago is completed but files NO readiness row (today's assessment would land
    // on the wrong session and could grow the red streak on a rest day).
    @Test fun saveIt_workoutFromTwoDaysAgo_completesButSavesNoReadinessRow() = runBlocking {
        val workout = unfinished(startedHoursAgo = 49, sets = 3, lastSetHoursAgo = 48)
        val store = FakeWorkoutStore(workout)
        val readiness = CountingReadiness()
        val assess = AssessReadinessUseCase(NoRhr, store, readiness, nowMillis = { now })

        SaveUnfinishedWorkoutUseCase(store, readiness, assess)(workout, dateOf(now), ZoneOffset.UTC)

        assertEquals(now - 48 * hour, store.completedAt[5L])
        assertEquals(0, readiness.saves)
        assertNull(store.unfinished)
    }

    @Test fun saveIt_workoutWhoseLastSetIsToday_savesOneRowAsBefore() = runBlocking {
        // Started 14 h ago (stale), last set 1 h ago: the last set decides, and it is today.
        val workout = unfinished(startedHoursAgo = 14, sets = 3, lastSetHoursAgo = 1)
        val store = FakeWorkoutStore(workout)
        val readiness = CountingReadiness()
        val assess = AssessReadinessUseCase(NoRhr, store, readiness, nowMillis = { now })

        SaveUnfinishedWorkoutUseCase(store, readiness, assess)(workout, dateOf(now - 1 * hour), ZoneOffset.UTC)

        assertEquals(1, readiness.saves)
    }

    @Test fun discard_savesNoReadiness() = runBlocking {
        val store = FakeWorkoutStore(unfinished(20, 3))
        val readiness = CountingReadiness()
        store.discardWorkout(5)
        assertEquals(0, readiness.saves)
        assertNull(store.getUnfinishedWorkout())
    }

    // ---- 4/5. rebuild ----

    private fun set(ex: Long, n: Int, t: Long) = LoggedSetRecord(ex, n, 80f, 8, 2f, 2f, t)

    @Test fun rebuild_planWithTwoLoggedSets_keepsOrder_andAppendsExtras() {
        val planned = listOf(PlannedRef(1, 3), PlannedRef(2, 3), PlannedRef(3, 3))
        val logged = listOf(set(1, 1, 100), set(1, 2, 200), set(9, 1, 300), set(9, 2, 310)) // 9 was swapped/added earlier

        val result = planResume(planned, logged)

        assertEquals(listOf(1L, 2L, 3L, 9L), result.map { it.exerciseId })
        assertEquals(listOf(1, 2), result[0].logged.map { it.setNumber }) // exercise 1: two ticked, third stays unticked
        assertEquals(3, result[0].targetSets)
        assertTrue(result[1].logged.isEmpty() && result[2].logged.isEmpty()) // untouched
        assertFalse(result[3].isPlanned)
        assertEquals(2, result[3].targetSets) // an extra shows only its logged sets
    }

    @Test fun rebuild_extrasKeepFirstLoggedOrder() {
        val logged = listOf(set(7, 1, 500), set(8, 1, 100), set(8, 2, 120))
        assertEquals(listOf(8L, 7L), planResume(emptyList(), logged).map { it.exerciseId })
    }

    @Test fun rebuild_routineDeleted_onlyLoggedExercises() {
        val logged = listOf(set(4, 1, 100), set(5, 1, 200))
        val result = planResume(emptyList(), logged)
        assertEquals(listOf(4L, 5L), result.map { it.exerciseId })
        assertTrue(result.none { it.isPlanned })
    }

    @Test fun rebuild_loggedSetsBeyondTheTarget_stillAppear() {
        val result = planResume(listOf(PlannedRef(1, 2)), listOf(set(1, 1, 1), set(1, 2, 2), set(1, 3, 3)))
        assertEquals(3, result.single().logged.size)
    }

    // ---- 6. one unfinished workout at a time ----

    @Test fun startingANewWorkoutWhileOneIsUnfinished_isBlockedUntilResolved() {
        val u = unfinished(2, 3)
        assertEquals(StartDecision.MUST_RESOLVE_UNFINISHED, startDecision(u, isResume = false))
        assertEquals(StartDecision.START_NOW, startDecision(u, isResume = true)) // resuming is allowed
        assertEquals(StartDecision.START_NOW, startDecision(null, isResume = false))
    }
}
