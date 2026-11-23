package com.autofit.presentation.today

import com.autofit.domain.dashboard.Insight
import com.autofit.domain.measurements.MeasurementType
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.Assessment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TodayFormatTest {

    private fun assessment(rhr: Float?, rir: Float?) =
        Assessment(ReadinessLevel.GREEN, rhr, rhr?.let { 60 }, null, rir, null, null, 0, false, emptyList())

    @Test fun measurementText() {
        assertEquals("78.4 kg", formatMeasurement(MeasurementType.WEIGHT, 78.4))
        assertEquals("18.5%", formatMeasurement(MeasurementType.BODY_FAT, 18.5))
        assertEquals("82.0 cm", formatMeasurement(MeasurementType.WAIST, 82.0))
    }

    @Test fun measurementChange_realMinusAndNoColourWords() {
        assertEquals("−1.2 kg in 30 days", formatMeasurementChange(MeasurementType.WEIGHT, -1.2, 30))
        assertEquals("+0.6 kg in 30 days", formatMeasurementChange(MeasurementType.WEIGHT, 0.6, 30))
        assertEquals("No change in 30 days", formatMeasurementChange(MeasurementType.WEIGHT, 0.04, 30))
    }

    @Test fun signalsCaption_allCases() {
        assertEquals("Resting HR +1.7%, last session RIR +0.5", readinessSignalsCaption(assessment(1.7f, 0.5f)))
        assertEquals("Last session RIR -1.0, heart rate not connected", readinessSignalsCaption(assessment(null, -1f)))
        assertEquals("Resting HR +1.7%, no recent session", readinessSignalsCaption(assessment(1.7f, null)))
        assertEquals("Not enough data yet, loads held", readinessSignalsCaption(assessment(null, null)))
    }

    @Test fun insightSentences() {
        assertEquals("After fatigued days in a row, your next session is a deload.", insightText(Insight.DeloadDue))
        assertEquals("Weekly goal reached: 3 of 3 workouts.", insightText(Insight.WeeklyGoal(3, 3)))
        assertEquals("Squat is up 12% in 4 weeks.", insightText(Insight.BestImprover("Squat", 12.4)))
        assertEquals("3 weeks in a row on target.", insightText(Insight.Streak(3)))
        assertEquals("Bench Press has stalled for 4 sessions", insightText(Insight.Stalled("Bench Press", 4)))
        assertEquals("It's been 9 days. A lighter session still counts.", insightText(Insight.Gap(9)))
    }

    @Test fun weekAndCountCaptions() {
        assertEquals("3 weeks in a row on target", weekCaption(3, 4))
        assertEquals("Goal: 4 workouts a week", weekCaption(0, 4))
        assertEquals("Goal: 1 workout a week", weekCaption(1, 1))
        assertEquals("5 exercises, 16 sets", exerciseAndSetCount(5, 16))
        assertEquals("1 exercise, 1 set", exerciseAndSetCount(1, 1))
    }

    @Test fun neverProducesNaN() {
        listOf(
            readinessSignalsCaption(assessment(null, null)), weekCaption(0, 0),
            barChartDescription(emptyList(), 0), formatMeasurementChange(MeasurementType.WAIST, 0.0, 30)
        ).forEach { assertFalse(it.contains("NaN")) }
    }

    @Test fun unfinishedWorkoutWording() {
        val start = java.time.LocalDateTime.of(2026, 11, 3, 18, 5) // a Tuesday
        assertEquals("Push A, started 18:05, 2 sets logged", inProgressSubtitle("Push A", start, 2))
        assertEquals("Push A, started 18:05, 1 set logged", inProgressSubtitle("Push A", start, 1))
        assertEquals("Unfinished workout from Tuesday", staleTitle(start))
        assertEquals("0 sets logged", setsLoggedText(0))
    }
}
