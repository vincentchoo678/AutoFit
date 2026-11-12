package com.autofit.data.mapper

import com.autofit.domain.model.RirSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RirSourceMappersTest {
    @Test fun allValuesBothWays() {
        RirSource.entries.forEach { assertEquals(it, rirSourceFromDb(it.toDb())) }
        assertEquals("LOGGED", RirSource.LOGGED.toDb())
        assertEquals("EFFORT_TAP", RirSource.EFFORT_TAP.toDb())
        assertEquals("IMPORTED_RPE", RirSource.IMPORTED_RPE.toDb())
    }

    @Test fun nullOrUnknownText_isUnknown() {
        assertNull(rirSourceFromDb(null))
        assertNull(rirSourceFromDb("???"))
    }
}
