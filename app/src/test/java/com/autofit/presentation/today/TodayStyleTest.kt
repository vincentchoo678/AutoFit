package com.autofit.presentation.today

import com.autofit.domain.dashboard.Insight
import com.autofit.presentation.theme.DarkPalette
import com.autofit.presentation.theme.LightPalette
import org.junit.Assert.assertEquals
import org.junit.Test

/** profile-today-polish spec §3 row 8, and the Up next colour choice (row 11 contrast is in ThemeTest). */
class TodayStyleTest {

    @Test fun row8_insightKinds() {
        assertEquals(InsightIconKind.TREND_UP, insightIconKind(Insight.BestImprover("Squat", 12.0)))
        assertEquals(InsightIconKind.GOAL, insightIconKind(Insight.WeeklyGoal(3, 3)))
        assertEquals(InsightIconKind.GOAL, insightIconKind(Insight.Streak(4)))
        assertEquals(InsightIconKind.TIP, insightIconKind(Insight.DeloadDue))
        assertEquals(InsightIconKind.TIP, insightIconKind(Insight.Stalled("Bench", 3)))
        assertEquals(InsightIconKind.TIP, insightIconKind(Insight.Gap(9)))
    }

    @Test fun darkUpNext_isTheOldInkCard_unchanged() {
        val c = upNextColors(DarkPalette)
        assertEquals(DarkPalette.InkCard, c.card)
        assertEquals(DarkPalette.OnInkCard, c.title)
        assertEquals(DarkPalette.OnInkCardSecondary, c.secondary)
        assertEquals(DarkPalette.InkCardCaption, c.caption)
    }

    @Test fun lightUpNext_isTheTintedCardSurface_notBlack() {
        val c = upNextColors(LightPalette)
        assertEquals(LightPalette.Fill, c.card)
        assertEquals(LightPalette.Ink, c.title)
        assertEquals(LightPalette.Ink, c.button)
        assertEquals(LightPalette.OnInk, c.onButton)
    }
}
