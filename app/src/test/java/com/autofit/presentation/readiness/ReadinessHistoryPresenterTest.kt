package com.autofit.presentation.readiness

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.testing.FakeReadiness
import com.autofit.testing.FakeRhr
import com.autofit.testing.FakeWorkoutRepo
import com.autofit.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** readiness-history spec: saved days -> display rows. */
class ReadinessHistoryPresenterTest {

    @get:Rule val main = MainDispatcherRule()

    private val today = LocalDate.of(2026, 11, 17) // a Tuesday

    private fun record(
        level: ReadinessLevel,
        daysAgo: Long = 0,
        streak: Int = 0,
        rhr: Float? = 1.7f,
        rirDelta: Float = -0.5f
    ) = DailyReadinessRecord(
        date = today.minusDays(daysAgo),
        assessment = ReadinessAssessment(level, rhr, rirDelta, usedFallback = rhr == null, reasoning = "Restored from history: RIR"),
        consecutiveRedFlags = streak
    )

    private fun rows(vararg r: DailyReadinessRecord, simplified: Boolean = false) =
        readinessHistoryRows(r.toList(), today, simplified, Locale.ENGLISH)

    @Test fun green_row() {
        val row = rows(record(ReadinessLevel.GREEN, rhr = -1.2f)).single()
        assertEquals("Today", row.dateLabel)
        assertEquals("Fully recovered", row.levelWord)
        assertEquals("Loads went up", row.effect)
        assertFalse(row.isDeload)
        assertEquals("Resting heart rate: -1.2% vs your 7-day average", row.reason)
    }

    @Test fun yellow_row() {
        val row = rows(record(ReadinessLevel.YELLOW)).single()
        assertEquals("Moderate fatigue", row.levelWord)
        assertEquals("Loads held, one more rep where possible", row.effect)
    }

    @Test fun red_row_cutsFifteenPercent() {
        val row = rows(record(ReadinessLevel.RED, streak = 1)).single()
        assertEquals("Fatigued", row.levelWord)
        assertEquals("Loads cut 15%", row.effect)
        assertFalse(row.isDeload)
    }

    @Test fun deloadTag_atStreakTwo_cutsTwentyPercent() {
        val row = rows(record(ReadinessLevel.RED, streak = AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD)).single()
        assertTrue(row.isDeload)
        assertEquals("Deload: loads cut 20%, fewer reps", row.effect)
        assertTrue(row.talkBackText().startsWith("Today, Fatigued, deload. "))
    }

    @Test fun rhrMissing_fallsBackToTheEffortSignal() {
        val row = rows(record(ReadinessLevel.YELLOW, rhr = null, rirDelta = -0.5f)).single()
        assertEquals("Last session effort: RIR -0.5 vs target", row.reason)
    }

    @Test fun simplifiedWording_neverSaysRir() {
        val all = rows(
            record(ReadinessLevel.GREEN, rhr = null, rirDelta = 1f),
            record(ReadinessLevel.YELLOW, rhr = null, rirDelta = -0.5f),
            record(ReadinessLevel.RED, rhr = null, rirDelta = -2f),
            record(ReadinessLevel.GREEN, rhr = 1f),
            simplified = true
        )
        all.forEach {
            assertFalse(it.reason, it.reason.contains("RIR", ignoreCase = true))
            assertFalse(it.talkBackText(), it.talkBackText().contains("RIR", ignoreCase = true))
        }
        assertTrue(all[0].reason.startsWith("Last session effort: "))
    }

    @Test fun dateLabels_todayYesterdayOlder() {
        val r = rows(record(ReadinessLevel.GREEN, 0), record(ReadinessLevel.GREEN, 1), record(ReadinessLevel.GREEN, 14))
        assertEquals(listOf("Today", "Yesterday", "Tue 3 Nov"), r.map { it.dateLabel })
    }

    @Test fun emptyList_givesNoRows_andTheEmptyStateSentence() {
        assertTrue(rows().isEmpty())
        assertEquals("Your readiness results will appear here after your first workout.", NO_READINESS_HISTORY_TEXT)
    }

    @Test fun orderIsKept_newestFirst() {
        val r = rows(record(ReadinessLevel.RED, 0), record(ReadinessLevel.GREEN, 3))
        assertEquals(listOf(ReadinessLevel.RED, ReadinessLevel.GREEN), r.map { it.level })
    }

    // ---- the ViewModel feeds the list from the repository (read only) ----

    @Test fun viewModel_putsRecentHistoryIntoState_andSavesNothing() = runTest(main.dispatcher) {
        val readiness = FakeReadiness().also { it.history = listOf(record(ReadinessLevel.RED, streak = 2)) }
        val rhr = FakeRhr()
        val vm = ReadinessViewModel(rhr, AssessReadinessUseCase(rhr, FakeWorkoutRepo(), readiness), readiness)
        assertEquals(1, vm.uiState.value.history.size)
        assertEquals(AutoFitConstants.READINESS_HISTORY_ROWS, readiness.lastHistoryLimit)
        assertEquals(14, readiness.lastHistoryLimit)
        assertEquals("opening never saves", 0, readiness.saves)
    }
}

/** beginner-red-hold: history rows word a self-report-only Red as held, in simplified mode only. */
class ReadinessHistoryHoldTest {
    private val today = LocalDate.of(2026, 11, 17)
    private fun rec(rhr: Float?) = DailyReadinessRecord(
        today, ReadinessAssessment(ReadinessLevel.RED, rhr, -1f, usedFallback = rhr == null, reasoning = ""), 1
    )
    private fun effect(r: DailyReadinessRecord, simplified: Boolean) =
        readinessHistoryRows(listOf(r), today, simplified, Locale.ENGLISH).single().effect

    @Test fun simplified_noRhr_isHeld() = assertEquals("Loads held (based on how you felt)", effect(rec(null), true))
    @Test fun simplified_redRhr_stillCut() = assertEquals("Loads cut 15%", effect(rec(9f), true))
    @Test fun notSimplified_noRhr_stillCut() = assertEquals("Loads cut 15%", effect(rec(null), false))
}
