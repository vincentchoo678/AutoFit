package com.autofit.presentation.history

import com.autofit.domain.history.CompletedExercise
import com.autofit.domain.history.LoggedSet
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth

class HistoryFormatTest {

    @Test fun duration() {
        assertEquals("50 min", formatDurationMinutes(50))
        assertEquals("1 h 22 min", formatDurationMinutes(82))
        assertEquals("1 h", formatDurationMinutes(60))
        assertEquals("0 min", formatDurationMinutes(-3))
    }

    @Test fun monthHeaderIsUppercase() {
        assertEquals("NOVEMBER 2026", monthHeader(YearMonth.of(2026, 11)))
    }

    @Test fun dateLines() {
        val start = LocalDateTime.of(2026, 11, 3, 18, 5) // a Tuesday
        assertEquals("Tuesday, 3 Nov, 18:05", cardDateLine(start))
        assertEquals("Tuesday, 3 Nov 2026, 18:05", detailSubtitle(start))
    }

    private fun ex(bodyweight: Boolean) = CompletedExercise(1, "X", bodyweight, emptyList())

    @Test fun setText_weightedBodyweightAndLoaded() {
        assertEquals("84.0 kg × 8", formatSetText(ex(false), LoggedSet(1, 84f, 8, 2f)))
        assertEquals("20 reps", formatSetText(ex(true), LoggedSet(1, 0f, 20, 2f)))
        assertEquals("+5.0 kg × 17", formatSetText(ex(true), LoggedSet(1, 5f, 17, 2f)))
    }
}
