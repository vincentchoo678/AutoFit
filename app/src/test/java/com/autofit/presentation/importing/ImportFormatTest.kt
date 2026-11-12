package com.autofit.presentation.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ImportFormatTest {

    private val utc = ZoneId.of("UTC")
    private fun millis(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(utc).toInstant().toEpochMilli()

    private val preview = ImportPreview(
        workouts = 462, firstStartMillis = millis(2024, 4, 24), lastStartMillis = millis(2026, 11, 10), sets = 6151,
        warmupsSkipped = 0, dropsSkipped = 0, cardioRows = 0, duplicates = 0, invalidRows = 0, exercisesMatched = 61, exercisesToReview = 25
    )

    @Test fun headline_matchesTheSpecExample() {
        assertEquals("462 workouts, 24 Apr 2024 - 10 Nov 2026, 6,151 sets", previewHeadline(preview, utc))
    }

    @Test fun headline_singularAndNoRange() {
        assertEquals("1 workout, 1 set", previewHeadline(preview.copy(workouts = 1, sets = 1, firstStartMillis = null, lastStartMillis = null), utc))
    }

    @Test fun skipped_listsOnlyNonZeroParts() {
        assertEquals("Nothing skipped", skippedLine(preview))
        assertEquals(
            "Skipped: 1,200 warm-ups, 1 drop set, 3 duplicate workouts, 2 invalid rows",
            skippedLine(preview.copy(warmupsSkipped = 1200, dropsSkipped = 1, duplicates = 3, invalidRows = 2))
        )
    }

    @Test fun cardio_lineOnlyWhenThereAreCardioRows() {
        assertNull(cardioLine(preview))
        assertEquals(true, cardioLine(preview.copy(cardioRows = 12))!!.startsWith("12 cardio or timed rows"))
    }

    @Test fun exercises_line() = assertEquals("Exercises: 61 matched, 25 need a decision", exercisesLine(preview))

    @Test fun result_titles() {
        assertEquals("Imported 462 workouts", resultTitle(ImportResult(462, 0, 6000, 0, 0, 0)))
        assertEquals("0 new workouts (462 duplicates)", resultTitle(ImportResult(0, 462, 0, 0, 0, 0)))
        assertEquals("Imported 1 workout", resultTitle(ImportResult(1, 0, 3, 0, 0, 0)))
    }

    @Test fun result_detail() {
        assertEquals("6,000 sets, 12 cardio logs, 3 duplicates skipped, 2 timed rows skipped", resultDetail(ImportResult(10, 3, 6000, 12, 2, 0)))
    }

    @Test fun removeConfirm_matchesTheSpecWording() {
        assertEquals("Delete 462 imported workouts? Your AutoFit workouts are kept.", removeConfirmText(462))
        assertEquals("Delete 1 imported workout? Your AutoFit workouts are kept.", removeConfirmText(1))
    }
}
