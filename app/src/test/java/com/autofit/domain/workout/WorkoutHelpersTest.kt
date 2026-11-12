package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutHelpersTest {

    private fun parse(kg: String, reps: String, rir: String, allowBlank: Boolean = false) =
        parseSetInput(kg, reps, rir, allowBlank)

    // ---- parseSetInput ----

    @Test fun `valid input parses`() {
        assertEquals(SetInputResult.Valid(40f, 8, 2f), parse("40", "8", "2"))
    }

    @Test fun `comma decimals are accepted for kg and rir`() {
        assertEquals(SetInputResult.Valid(42.5f, 8, 1.5f), parse("42,5", "8", "1,5"))
    }

    @Test fun `whitespace is trimmed`() {
        assertEquals(SetInputResult.Valid(40f, 8, 2f), parse(" 40 ", " 8 ", " 2 "))
    }

    @Test fun `blank kg is invalid unless blank weight allowed`() {
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("", "8", "2"))
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("   ", "8", "2"))
    }

    @Test fun `blank kg logs as zero when allowed`() {
        assertEquals(SetInputResult.Valid(0f, 8, 2f), parse("", "8", "2", allowBlank = true))
    }

    @Test fun `zero kg is invalid when blank not allowed but valid when allowed`() {
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("0", "8", "2"))
        assertEquals(SetInputResult.Valid(0f, 8, 2f), parse("0", "8", "2", allowBlank = true))
    }

    @Test fun `kg out of range is invalid`() {
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("-1", "8", "2"))
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("1000.5", "8", "2"))
        assertEquals(SetInputResult.Valid(1000f, 8, 2f), parse("1000", "8", "2"))
    }

    @Test fun `reps out of range is invalid`() {
        assertEquals(SetInputResult.Invalid(SetField.REPS), parse("40", "0", "2"))
        assertEquals(SetInputResult.Invalid(SetField.REPS), parse("40", "101", "2"))
        assertEquals(SetInputResult.Valid(40f, 100, 2f), parse("40", "100", "2"))
        assertEquals(SetInputResult.Valid(40f, 1, 2f), parse("40", "1", "2"))
    }

    @Test fun `reps must be a whole number`() {
        assertEquals(SetInputResult.Invalid(SetField.REPS), parse("40", "8.5", "2"))
        assertEquals(SetInputResult.Invalid(SetField.REPS), parse("40", "", "2"))
    }

    @Test fun `rir out of range is invalid`() {
        assertEquals(SetInputResult.Invalid(SetField.RIR), parse("40", "8", "-0.5"))
        assertEquals(SetInputResult.Invalid(SetField.RIR), parse("40", "8", "10.5"))
        assertEquals(SetInputResult.Valid(40f, 8, 0f), parse("40", "8", "0"))
        assertEquals(SetInputResult.Valid(40f, 8, 10f), parse("40", "8", "10"))
    }

    @Test fun `non numeric text reports the offending field`() {
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("abc", "8", "2"))
        assertEquals(SetInputResult.Invalid(SetField.REPS), parse("40", "abc", "2"))
        assertEquals(SetInputResult.Invalid(SetField.RIR), parse("40", "8", "abc"))
        assertEquals(SetInputResult.Invalid(SetField.RIR), parse("40", "8", ""))
    }

    @Test fun `first invalid field wins in weight reps rir order`() {
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parse("x", "x", "x"))
        assertEquals(SetInputResult.Invalid(SetField.REPS), parse("40", "x", "x"))
    }

    // ---- rest helpers ----

    @Test fun `default rest depends on compound flag`() {
        val settings = AppSettings()
        assertEquals(AutoFitConstants.DEFAULT_REST_COMPOUND_SEC, defaultRestSeconds(true, settings))
        assertEquals(AutoFitConstants.DEFAULT_REST_ISOLATION_SEC, defaultRestSeconds(false, settings))
        assertEquals(120, defaultRestSeconds(true, settings))
        assertEquals(90, defaultRestSeconds(false, settings))
    }

    @Test fun `adjustRestSeconds applies delta within bounds`() {
        assertEquals(105, adjustRestSeconds(90, 15))
        assertEquals(75, adjustRestSeconds(90, -15))
    }

    @Test fun `adjustRestSeconds clamps at min and max`() {
        assertEquals(AutoFitConstants.REST_MIN_SECONDS, adjustRestSeconds(20, -15))
        assertEquals(AutoFitConstants.REST_MIN_SECONDS, adjustRestSeconds(15, -15))
        assertEquals(AutoFitConstants.REST_MAX_SECONDS, adjustRestSeconds(595, 15))
        assertEquals(AutoFitConstants.REST_MAX_SECONDS, adjustRestSeconds(600, 15))
    }

    // ---- formatClock ----

    @Test fun `formatClock formats minutes and hours`() {
        assertEquals("0:00", formatClock(0))
        assertEquals("0:59", formatClock(59))
        assertEquals("1:05", formatClock(65))
        assertEquals("1:00:00", formatClock(3600))
        assertEquals("1:02:05", formatClock(3725))
    }

    @Test fun `formatClock treats negative as zero`() {
        assertEquals("0:00", formatClock(-5))
    }

    // ---- beginner effort: RIR not asked for ----

    @Test fun rirNotRequired_ignoresTheRirText_andReturnsNull() {
        assertEquals(SetInputResult.Valid(40f, 8, null), parseSetInput("40", "8", "", false, rirRequired = false))
        assertEquals(SetInputResult.Valid(40f, 8, null), parseSetInput("40", "8", "garbage", false, rirRequired = false))
    }

    @Test fun rirNotRequired_stillValidatesWeightAndReps() {
        assertEquals(SetInputResult.Invalid(SetField.WEIGHT), parseSetInput("", "8", "", false, rirRequired = false))
        assertEquals(SetInputResult.Invalid(SetField.REPS), parseSetInput("40", "0", "", false, rirRequired = false))
    }
}
