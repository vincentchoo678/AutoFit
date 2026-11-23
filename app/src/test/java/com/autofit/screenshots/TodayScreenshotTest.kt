package com.autofit.screenshots

import com.autofit.domain.dashboard.DayFlag
import com.autofit.domain.dashboard.Insight
import com.autofit.domain.dashboard.RecentPr
import com.autofit.domain.dashboard.WeekProgress
import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.LoggedSet
import com.autofit.domain.history.WeekCount
import com.autofit.domain.measurements.MeasurementTrend
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.readiness.Assessment
import com.autofit.presentation.today.TodayContent
import com.autofit.presentation.today.TodayUiState
import com.autofit.presentation.today.UpNext
import com.autofit.screenshots.ScreenshotFixtures.TODAY
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Today: one image per readiness state (Green / Yellow / Red / deload / no data), light and dark. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class TodayScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    private fun state(assessment: Assessment) = TodayUiState(
        isLoading = false, today = TODAY, assessment = assessment,
        healthConnect = HealthConnectAvailability.Available,
        hasRoutine = true,
        upNext = UpNext(RoutineDay("Pull A", listOf(RoutineExercise("Barbell Row", 4, 6, 10, 2f))), "Barbell Row, Lat Pulldown, Face Pull", 5, 16),
        week = WeekProgress((0L..6L).map { DayFlag(TODAY.minusDays(2).plusDays(it), done = it == 0L || it == 1L, isToday = it == 2L) }, 2, 4),
        streakWeeks = 3,
        insights = listOf(Insight.WeeklyGoal(4, 4), Insight.BestImprover("Squat", 12.0)),
        weeklyBars = (0..7).map { WeekCount(TODAY.minusWeeks((7 - it).toLong()), listOf(2, 3, 4, 3, 0, 4, 3, 2)[it]) },
        goalPerWeek = 4,
        weight = MeasurementTrend(78.4, -1.2, emptyList()),
        latestBodyFat = 18.5,
        recentPrs = listOf(
            RecentPr(1, CompletedExercise(1, "Barbell Bench Press", false, emptyList()), LoggedSet(1, 105f, 8, 2f), java.time.Instant.parse("2026-11-02T10:00:00Z"))
        ),
        nowMillis = ScreenshotFixtures.NOW.toEpochMilli()
    )

    private fun today(name: String, assessment: Assessment) = snap("today_$name") {
        TodayContent(state(assessment), ScreenshotFixtures.ZONE, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun green() = today("green", ScreenshotFixtures.GREEN)
    @Test fun yellow() = today("yellow", ScreenshotFixtures.YELLOW)
    @Test fun red() = today("red", ScreenshotFixtures.RED)
    @Test fun deload() = today("deload", ScreenshotFixtures.DELOAD)
    @Test fun noData() = today("no_data", ScreenshotFixtures.NO_DATA)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}
