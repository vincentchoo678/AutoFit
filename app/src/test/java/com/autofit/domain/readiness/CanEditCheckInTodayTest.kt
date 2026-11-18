package com.autofit.domain.readiness

import org.junit.Assert.assertEquals
import org.junit.Test

class CanEditCheckInTodayTest {
    @Test fun allEightCombinations() {
        for (store in listOf(false, true)) for (demo in listOf(false, true)) for (finished in listOf(false, true)) {
            val expected = store && !demo && !finished
            assertEquals("store=$store demo=$demo finished=$finished", expected, canEditCheckInToday(store, demo, finished))
        }
    }
}
