package com.autofit.presentation.history

import com.autofit.domain.history.Change
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.CompletedWorkout
import com.autofit.domain.history.CustomRangeCheck
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.ProgressRange
import com.autofit.domain.history.showPlainDots
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import com.autofit.testing.FakeLibrary
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseProgressViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val today = LocalDate.of(2026, 11, 10)
    private val zone = ZoneOffset.UTC
    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, emptySet())

    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atTime(10, 0).toInstant(ZoneOffset.UTC)

    private fun session(id: Long, instant: Instant, kg: Float, reps: Int = 8) = ExerciseSession(
        id, instant, CompletedExercise(1, "Barbell Bench Press", false, listOf(LoggedSet(1, kg, reps, 2f)))
    )

    private class History(private val newestFirst: List<ExerciseSession>) : HistoryRepository {
        override fun observeCompletedWorkouts(): Flow<List<CompletedWorkout>> = flowOf(emptyList())
        override fun observeCompletedWorkout(id: Long): Flow<CompletedWorkout?> = flowOf(null)
        override fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSession>> = flowOf(newestFirst)
        override suspend fun deleteWorkout(id: Long) = Unit
        override suspend fun updateWorkoutTimes(id: Long, startedAtMillis: Long, completedAtMillis: Long) = Unit
    }

    // 60 -> 80 -> 100 -> 120 kg, oldest first. With today = 10 Nov: 3M starts 10 Aug, 1M starts 10 Oct, 6M starts 10 May.
    private val sessions = listOf(
        session(1, at(2026, 5, 15), 60f),
        session(2, at(2026, 9, 1), 80f),
        session(3, at(2026, 10, 15), 100f),
        session(4, at(2026, 11, 5), 120f)
    )

    private fun vm(list: List<ExerciseSession> = sessions) = ExerciseProgressViewModel(
        1L, History(list.sortedByDescending { it.finishedAt }), FakeLibrary(listOf(bench)), zone, { today }
    )

    private val ExerciseProgressViewModel.s get() = state.value
    private fun ExerciseProgressViewModel.percent() = (s.view!!.change as Change.Value).percent

    @Test fun opensOnEst1RmAndThreeMonths() = runTest(main.dispatcher) {
        val vm = vm()
        assertEquals(ProgressMetric.EST_1RM, vm.s.view!!.metric)
        assertEquals(ProgressRange.THREE_MONTHS, vm.s.view!!.range)
        assertEquals(LocalDate.of(2026, 8, 10), vm.s.view!!.bounds.start)
        assertEquals(today, vm.s.view!!.bounds.end)
    }

    @Test fun threeMonths_scopesChartAndStats_andChangeIsFirstToLastInRange() = runTest(main.dispatcher) {
        val vm = vm()
        val v = vm.s.view!!
        assertEquals(listOf(80.0, 100.0, 120.0).map { it * (1 + 8 / 30.0) }, v.dots.map { it.value })
        assertEquals(120.0 * (1 + 8 / 30.0), v.best!!, 1e-9)
        assertTrue(v.bestIsPr)
        assertEquals(3, v.sessionsInRange)
        val c = v.change as Change.Value
        assertEquals(50.0, c.percent, 1e-9)
        assertEquals(LocalDate.of(2026, 9, 1), c.from)
        assertEquals(LocalDate.of(2026, 11, 5), c.to)
    }

    @Test fun changingRange_updatesStatsAndChartTogether_andTheSessionListStaysFull() = runTest(main.dispatcher) {
        val vm = vm()
        val allSessions = vm.s.sessions

        vm.onRange(ProgressRange.ONE_MONTH)
        assertEquals(2, vm.s.view!!.dots.size)
        assertEquals(2, vm.s.view!!.sessionsInRange)
        assertEquals(20.0, vm.percent(), 1e-9)

        vm.onRange(ProgressRange.SIX_MONTHS)
        assertEquals(4, vm.s.view!!.dots.size)
        assertEquals(100.0, vm.percent(), 1e-9) // the 60 -> 120 example

        vm.onRange(ProgressRange.ALL)
        assertEquals(4, vm.s.view!!.dots.size)
        assertEquals(at(2026, 5, 15).atZone(zone).toLocalDate(), vm.s.view!!.bounds.start)

        assertEquals(allSessions, vm.s.sessions) // the log below the chart never follows the range
        assertEquals(4, vm.s.sessions.size)
    }

    @Test fun est1Rm_isTheOnlyMetric_withItsOwnBestChangeAndReadout() = runTest(main.dispatcher) {
        val vm = vm()
        val v = vm.s.view!!
        assertEquals(ProgressMetric.EST_1RM, v.metric)
        assertEquals(ProgressRange.THREE_MONTHS, v.range) // the range is kept
        assertEquals(120.0 * (1 + 8 / 30.0), v.best!!, 1e-6)
        assertEquals(50.0, vm.percent(), 1e-6) // e1RM has its own change, same ratio here
        assertEquals("152.0 kg e1RM", v.dots.last().detail)
    }

    @Test fun oneSessionInRange_orFirstZero_isNotEnoughSessions() = runTest(main.dispatcher) {
        val vm = vm()
        assertEquals(CustomRangeCheck.Ok::class, vm.onCustomRange(LocalDate.of(2026, 8, 20), LocalDate.of(2026, 9, 10))::class)
        assertEquals(ProgressRange.CUSTOM, vm.s.view!!.range)
        assertEquals(1, vm.s.view!!.dots.size)
        assertEquals(Change.NotEnoughSessions, vm.s.view!!.change)
        // Empty range: nothing to show, no division.
        vm.onCustomRange(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30))
        assertTrue(vm.s.view!!.dots.isEmpty())
        assertNull(vm.s.view!!.best)
        assertEquals(Change.NotEnoughSessions, vm.s.view!!.change)
    }

    @Test fun customRange_rejectsTheFuture_andFromAfterTo_keepingTheState() = runTest(main.dispatcher) {
        val vm = vm()
        val before = vm.s
        assertEquals(CustomRangeCheck.FutureDate, vm.onCustomRange(LocalDate.of(2026, 11, 1), today.plusDays(1)))
        assertEquals(CustomRangeCheck.FromAfterTo, vm.onCustomRange(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 1)))
        assertEquals(before, vm.s)
        vm.onRange(ProgressRange.CUSTOM) // nothing chosen yet: ignored
        assertEquals(ProgressRange.THREE_MONTHS, vm.s.range)
    }

    @Test fun customBoundsAreInclusive() = runTest(main.dispatcher) {
        val vm = vm()
        vm.onCustomRange(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 15))
        assertEquals(listOf(2L, 3L), vm.s.view!!.dots.map { it.workoutId }) // both end days are inside
    }

    @Test fun theChoiceIsNotPersisted_aNewScreenOpensOnTheDefaults() = runTest(main.dispatcher) {
        val first = vm()
        first.onRange(ProgressRange.ALL)
        val reopened = vm()
        assertEquals(ProgressMetric.EST_1RM, reopened.s.view!!.metric)
        assertEquals(ProgressRange.THREE_MONTHS, reopened.s.view!!.range)
    }

    @Test fun readoutDetail_isTheE1rm_withoutTheYear() = runTest(main.dispatcher) {
        val vm = vm(listOf(session(1, at(2026, 11, 10), 120f, reps = 10)))
        val dot = vm.s.view!!.dots.single()
        assertEquals("160.0 kg e1RM", dot.detail) // 120 x 10: 120 x (1 + 10 / 30)
        assertFalse(dot.detail.contains("2026")) // the year is added by the readout, not by the detail
    }

    @Test fun hundredTwentyEightSessions_keepEveryPr_whileDotsAreHidden() = runTest(main.dispatcher) {
        // 128 daily sessions ending today: weights rise, so every one is a PR except the first.
        val many = (0 until 128).map { i -> session(i + 1L, today.minusDays(127L - i).atTime(10, 0).toInstant(ZoneOffset.UTC), 50f + i) }
        val vm = vm(many)
        vm.onRange(ProgressRange.ALL)
        val v = vm.s.view!!
        assertEquals(128, v.dots.size)
        assertFalse(showPlainDots(v.dots.size)) // plain dots are hidden above 60
        assertEquals(127, v.dots.count { it.isPr }) // the rings stay
    }

    @Test fun cardio_keepsItsMinutesMetric() = runTest(main.dispatcher) {
        val run = MasterExercise(2, "Running", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO)
        fun cardio(id: Long, day: Int, sec: Int) = ExerciseSession(
            id, at(2026, 11, day),
            CompletedExercise(2, "Running", false, listOf(LoggedSet(1, 0f, 0, null, durationSec = sec)), isCardio = true)
        )
        val vm = ExerciseProgressViewModel(
            2L, History(listOf(cardio(2, 8, 1800), cardio(1, 1, 1200))), FakeLibrary(listOf(run)), zone, { today }
        )
        assertEquals(ProgressMetric.MINUTES, vm.s.view!!.metric)
        assertEquals(50.0, vm.percent(), 1e-9)
    }
}
