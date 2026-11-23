package com.autofit.domain.model

import com.autofit.domain.common.AutoFitConstants
import kotlin.math.abs

/**
 * The one-tap "How did that feel?" answer a beginner gives after an exercise. It is stored as an ESTIMATED RIR
 * (see [estimatedRir]) on every working set of that exercise, so readiness can use it like a typed RIR.
 */
enum class EffortTap(val label: String, val estimatedRir: Float) {
    EASY("Easy", AutoFitConstants.EFFORT_EASY_RIR),
    GOOD("Good", AutoFitConstants.EFFORT_GOOD_RIR),
    HARD("Hard", AutoFitConstants.EFFORT_HARD_RIR)
}

/**
 * Where a stored RIR came from, so measured effort and estimated effort can be told apart. Null in the DB = unknown.
 * PLANNED: a non-beginner ticked the prefilled row without touching weight, reps or RIR, so the RIR is the target, assumed.
 */
enum class RirSource { LOGGED, EFFORT_TAP, IMPORTED_RPE, PLANNED }

/** The tap that would have produced [rir]; only meaningful when [source] is [RirSource.EFFORT_TAP], otherwise null. */
fun effortFromRir(rir: Float?, source: RirSource?): EffortTap? {
    if (rir == null || source != RirSource.EFFORT_TAP) return null
    return EffortTap.entries.minByOrNull { abs(it.estimatedRir - rir) }
}

/** The most common tap among [taps] (ties go to the harder one, so the safer reading wins); null when none. */
fun mostlyEffort(taps: List<EffortTap>): EffortTap? =
    taps.groupingBy { it }.eachCount().entries
        .maxWithOrNull(compareBy({ it.value }, { it.key.ordinal }))?.key

/** Experience levels that get the simplified (no RIR) experience unless the user switches "Show RIR (advanced)" on. */
val SIMPLIFIED_LEVELS: Set<ExperienceLevel> = setOf(ExperienceLevel.NEW, ExperienceLevel.SOME)

/**
 * Beginners never see or type RIR: they log sets and reps, then optionally tap Easy / Good / Hard.
 * RETURNING / CONSISTENT always see RIR; anyone can opt in with the Settings switch.
 */
fun isSimplifiedMode(level: ExperienceLevel, showRirAdvanced: Boolean): Boolean =
    level in SIMPLIFIED_LEVELS && !showRirAdvanced
