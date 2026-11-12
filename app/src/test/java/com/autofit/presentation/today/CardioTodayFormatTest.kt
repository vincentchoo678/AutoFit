package com.autofit.presentation.today

import org.junit.Assert.assertEquals
import org.junit.Test

class CardioTodayFormatTest {
    @Test fun cardioWeekText_isDoneOfPlannedMinutes() {
        assertEquals("40 of 90 min", cardioWeekText(40, 90))
        assertEquals("0 of 20 min", cardioWeekText(0, 20))
    }

    @Test fun caption_isTheSpecWording() {
        assertEquals("Small and steady counts.", CARDIO_WEEK_CAPTION)
    }
}
