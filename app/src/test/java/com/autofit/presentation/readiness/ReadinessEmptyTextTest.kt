package com.autofit.presentation.readiness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** readiness-screen-refresh spec: which sentence an empty "Recent readiness" list shows. */
class ReadinessEmptyTextTest {

    @Test fun noRows_demoOff_showsTheFirstWorkoutSentence() =
        assertEquals(NO_READINESS_HISTORY_TEXT, readinessHistoryEmptyText(demoActive = false, hasRows = false))

    @Test fun noRows_demoOn_saysDemoResultsAreNotSaved() =
        assertEquals(
            "Demo mode results are not saved, so they do not appear here.",
            readinessHistoryEmptyText(demoActive = true, hasRows = false)
        )

    @Test fun rows_present_noEmptyText_whetherOrNotDemoIsOn() {
        assertNull(readinessHistoryEmptyText(demoActive = false, hasRows = true))
        assertNull(readinessHistoryEmptyText(demoActive = true, hasRows = true))
    }
}
