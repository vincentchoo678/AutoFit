package com.autofit.data.local.converter

import com.autofit.data.local.entity.ReadinessFlagDb
import com.autofit.data.local.entity.SwapSource
import org.junit.Assert.assertEquals
import org.junit.Test

/** Review L1: stored enum strings are read with exhaustive `when`; an unknown value degrades instead of throwing. */
class AutoFitTypeConvertersTest {

    private val c = AutoFitTypeConverters()

    @Test fun readinessFlag_roundTripsEveryValue() =
        ReadinessFlagDb.entries.forEach { assertEquals(it, c.toReadinessFlag(c.fromReadinessFlag(it))) }

    @Test fun readinessFlag_storedStringsAreUnchanged() =
        ReadinessFlagDb.entries.forEach { assertEquals(it.name, c.fromReadinessFlag(it)) }

    @Test fun readinessFlag_unknownValue_isYellow_neverGreen() {
        assertEquals(ReadinessFlagDb.YELLOW, c.toReadinessFlag("PURPLE"))
        assertEquals(ReadinessFlagDb.YELLOW, c.toReadinessFlag(""))
    }

    @Test fun swapSource_roundTripsEveryValue() =
        SwapSource.entries.forEach { assertEquals(it, c.toSwapSource(c.fromSwapSource(it))) }

    @Test fun swapSource_storedStringsAreUnchanged() =
        SwapSource.entries.forEach { assertEquals(it.name, c.fromSwapSource(it)) }

    @Test fun swapSource_unknownValue_isCloudAi() = assertEquals(SwapSource.CLOUD_AI, c.toSwapSource("SOMETHING_NEW"))
}
