package com.autofit.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persistence-layer mirror of the domain [com.autofit.domain.model.ReadinessLevel].
 * Kept as a SEPARATE type from the domain enum on purpose — the data layer
 * should not depend on the domain layer's types directly. Map between them
 * in the repository implementation (not included in this file).
 */
enum class ReadinessFlagDb {
    GREEN,
    YELLOW,
    RED
}

/**
 * One row per calendar day (enforced by the unique index on [dateEpochDay]).
 * [consecutiveRedFlags] is the streak value AS OF this evaluation — it is
 * computed and written once, here, by the repository when a new readiness
 * check is saved. Consumers (e.g. the overload calculator) just read the
 * latest row rather than recomputing the streak themselves.
 */
@Entity(
    tableName = "readiness_history",
    indices = [Index(value = ["dateEpochDay"], unique = true)]
)
data class ReadinessHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Days since epoch (UTC), e.g. LocalDate.toEpochDay(). One row per day. */
    val dateEpochDay: Long,
    /** Null if no Health Connect / wearable data was available that day. */
    val todayRhr: Int? = null,
    /** Null if no 7-day baseline could be computed (fallback path). */
    val sevenDayRhrBaselineAvg: Float? = null,
    val targetRir: Float,
    val actualRir: Float,
    val evaluatedFlag: ReadinessFlagDb,
    val usedFallback: Boolean,
    /**
     * Streak of consecutive RED evaluations up to and including this row.
     * Repository logic: if evaluatedFlag == RED, streak = previous streak + 1;
     * otherwise reset to 0. Feeds directly into
     * [com.autofit.domain.model.PerformanceLog.consecutiveRedFlags].
     */
    val consecutiveRedFlags: Int,
    val createdAtMillis: Long
)
