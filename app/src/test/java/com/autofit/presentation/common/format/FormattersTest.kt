package com.autofit.presentation.common.format

import java.util.Locale
import org.junit.Test
import org.junit.Assert.assertEquals

class FormattersTest {

    @Test fun formatKg_keepsOneDecimalMinimum() {
        assertEquals("84.0", formatKg(84.0))
        assertEquals("80.0", formatKg(80.0))
        assertEquals("0.0", formatKg(0.0))
    }

    @Test fun formatKg_keepsTwoDecimalsOnlyWhenNeeded() {
        assertEquals("28.75", formatKg(28.75))
        assertEquals("81.25", formatKg(81.25))
        assertEquals("42.5", formatKg(42.5f))
    }

    @Test fun formatSignedPercent_signs() {
        assertEquals("+1.7%", formatSignedPercent(1.7))
        assertEquals("-1.5%", formatSignedPercent(-1.5))
        // Zero carries no sign (chosen rule), and tiny values that round to zero don't read "-0.0%".
        assertEquals("0.0%", formatSignedPercent(0.0))
        assertEquals("0.0%", formatSignedPercent(-0.04))
    }

    @Test fun formatSignedDelta_signs() {
        assertEquals("+0.5", formatSignedDelta(0.5))
        assertEquals("-1.5", formatSignedDelta(-1.5))
        assertEquals("0.0", formatSignedDelta(0.0))
    }

    @Test fun formatVolume_groupsThousandsAndRoundsHalfUp() {
        assertEquals("2,340", formatVolume(2340.0))
        assertEquals("1,000", formatVolume(999.5))
        assertEquals("999", formatVolume(999.4))
        assertEquals("0", formatVolume(0.0))
    }

    @Test fun formatting_ignoresDeviceLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY) // decimal comma, '.' grouping
            assertEquals("84.5", formatKg(84.5))
            assertEquals("+1.7%", formatSignedPercent(1.7))
            assertEquals("2,340", formatVolume(2340.0))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test fun plural_zeroOneTwo() {
        assertEquals("0 days", plural(0, "day", "days"))
        assertEquals("1 day", plural(1, "day", "days"))
        assertEquals("2 days", plural(2, "day", "days"))
        assertEquals("1 PR", plural(1, "PR", "PRs"))
        assertEquals("12 sets", plural(12, "set", "sets"))
    }

    @Test fun plural_ignoresDeviceLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG")) // would use Arabic-Indic digits if a NumberFormat were involved
            assertEquals("2 days", plural(2, "day", "days"))
        } finally {
            Locale.setDefault(original)
        }
    }
}
