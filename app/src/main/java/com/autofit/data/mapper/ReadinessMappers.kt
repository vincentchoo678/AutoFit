package com.autofit.data.mapper

import com.autofit.data.local.entity.ReadinessFlagDb
import com.autofit.data.local.entity.ReadinessHistoryEntity
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.DailyReadinessRecord
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessLevel
import java.time.LocalDate
import java.util.Locale

// ---- Enum bridge: data-layer ReadinessFlagDb <-> domain-layer ReadinessLevel ----
// Kept as an explicit exhaustive `when` (not .name-based valueOf mapping) so a
// future addition to either enum fails to compile here instead of silently
// mismatching at runtime.

fun ReadinessFlagDb.toDomain(): ReadinessLevel = when (this) {
    ReadinessFlagDb.GREEN -> ReadinessLevel.GREEN
    ReadinessFlagDb.YELLOW -> ReadinessLevel.YELLOW
    ReadinessFlagDb.RED -> ReadinessLevel.RED
}

fun ReadinessLevel.toDb(): ReadinessFlagDb = when (this) {
    ReadinessLevel.GREEN -> ReadinessFlagDb.GREEN
    ReadinessLevel.YELLOW -> ReadinessFlagDb.YELLOW
    ReadinessLevel.RED -> ReadinessFlagDb.RED
}

fun CheckIn.toDb(): String = when (this) {
    CheckIn.FRESH -> "FRESH"
    CheckIn.TIRED -> "TIRED"
    CheckIn.RUN_DOWN -> "RUN_DOWN"
}

/** Unknown or null stored text means no check-in (never crash on old or odd data). */
fun checkInFromDb(stored: String?): CheckIn? = when (stored) {
    "FRESH" -> CheckIn.FRESH
    "TIRED" -> CheckIn.TIRED
    "RUN_DOWN" -> CheckIn.RUN_DOWN
    else -> null
}

/**
 * Reconstructs a [DailyReadinessRecord] from persisted history.
 *
 * IMPORTANT: the entity does not store [ReadinessAssessment.reasoning]
 * verbatim (it's a UI-facing explanation string, not core domain data), so
 * this mapper regenerates a short summary from the stored numeric signals
 * rather than replaying the original text. If you later want the exact
 * original wording preserved across app restarts, add a `reasoning: String`
 * column to [ReadinessHistoryEntity] and thread it through here instead.
 */
fun ReadinessHistoryEntity.toDomain(): DailyReadinessRecord {
    val deviationPercent = if (todayRhr != null && sevenDayRhrBaselineAvg != null && sevenDayRhrBaselineAvg != 0f) {
        ((todayRhr - sevenDayRhrBaselineAvg) / sevenDayRhrBaselineAvg) * 100f
    } else {
        null
    }

    val assessment = ReadinessAssessment(
        level = evaluatedFlag.toDomain(),
        rhrDeviationPercent = deviationPercent,
        rirDelta = actualRir - targetRir,
        usedFallback = usedFallback,
        reasoning = "Restored from history: ${evaluatedFlag.name} " +
            "(RIR ${"%.1f".format(Locale.US, actualRir)} vs target ${"%.1f".format(Locale.US, targetRir)}).",
        checkIn = checkInFromDb(checkIn)
    )

    return DailyReadinessRecord(
        date = LocalDate.ofEpochDay(dateEpochDay),
        assessment = assessment,
        consecutiveRedFlags = consecutiveRedFlags
    )
}
