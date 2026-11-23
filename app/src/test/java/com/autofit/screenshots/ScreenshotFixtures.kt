package com.autofit.screenshots

import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.Assessment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Fixed date, zone and readiness values shared by the screenshot tests, so every render is the same on any machine. */
object ScreenshotFixtures {
    val ZONE: ZoneId = ZoneId.of("UTC")
    val TODAY: LocalDate = LocalDate.of(2026, 11, 4)
    val NOW: Instant = Instant.parse("2026-11-04T12:00:00Z")

    fun assessment(
        level: ReadinessLevel,
        rhr: Float? = null,
        baseline: Int? = null,
        rir: Float? = null,
        reds: Int = 0,
        checkIn: CheckIn? = null,
        reasons: List<String> = emptyList()
    ) = Assessment(
        level = level, rhrDeviationPct = rhr, baselineBpm = baseline, todayBpm = baseline?.let { b -> rhr?.let { (b * (1 + it / 100)).toInt() } },
        rirDelta = rir, lastSessionDate = rir?.let { TODAY.minusDays(2) }, lastSessionName = rir?.let { "Push A" },
        consecutiveReds = reds, isDeload = reds >= 2, reasons = reasons, checkIn = checkIn
    )

    val GREEN = assessment(ReadinessLevel.GREEN, rhr = 1.7f, baseline = 60, rir = 0.5f)
    val YELLOW = assessment(ReadinessLevel.YELLOW, rhr = 5.0f, baseline = 60, rir = -0.5f)
    val RED = assessment(ReadinessLevel.RED, rhr = 8.4f, baseline = 58, rir = -1.5f, reds = 1)
    val DELOAD = assessment(ReadinessLevel.RED, rhr = 8.4f, baseline = 58, rir = -1.5f, reds = 2)
    val NO_DATA = assessment(ReadinessLevel.YELLOW, reasons = listOf("Not enough data yet"))
    /** Red from the morning check-in only (heart rate normal): the beginner hold case when simplified. */
    val RED_CHECK_IN = assessment(ReadinessLevel.RED, rhr = 1.0f, baseline = 60, checkIn = CheckIn.RUN_DOWN, reds = 1)
}
