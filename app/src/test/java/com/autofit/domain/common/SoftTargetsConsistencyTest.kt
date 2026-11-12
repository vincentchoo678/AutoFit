package com.autofit.domain.common

import org.junit.Assert.assertTrue
import org.junit.Test
import com.autofit.domain.common.AutoFitConstants as C

/** Every soft rep range the prompt (or the builder defaults) suggests must itself pass the hard rep rules. */
class SoftTargetsConsistencyTest {

    private val pairs: Map<String, Pair<Int, Int>> = mapOf(
        "HYPERTROPHY_COMPOUND_A" to (C.HYPERTROPHY_COMPOUND_REPS_A_LOW to C.HYPERTROPHY_COMPOUND_REPS_A_HIGH),
        "HYPERTROPHY_COMPOUND_B" to (C.HYPERTROPHY_COMPOUND_REPS_B_LOW to C.HYPERTROPHY_COMPOUND_REPS_B_HIGH),
        "HYPERTROPHY_ISOLATION_A" to (C.HYPERTROPHY_ISOLATION_REPS_A_LOW to C.HYPERTROPHY_ISOLATION_REPS_A_HIGH),
        "HYPERTROPHY_ISOLATION_B" to (C.HYPERTROPHY_ISOLATION_REPS_B_LOW to C.HYPERTROPHY_ISOLATION_REPS_B_HIGH),
        "STRENGTH_MAIN" to (C.STRENGTH_MAIN_REPS_LOW to C.STRENGTH_MAIN_REPS_HIGH),
        "STRENGTH_COMPOUND" to (C.STRENGTH_COMPOUND_REPS_LOW to C.STRENGTH_COMPOUND_REPS_HIGH),
        "STRENGTH_ISOLATION" to (C.STRENGTH_ISOLATION_REPS_LOW to C.STRENGTH_ISOLATION_REPS_HIGH),
        "GENERAL_COMPOUND" to (C.GENERAL_COMPOUND_REPS_LOW to C.GENERAL_COMPOUND_REPS_HIGH),
        "GENERAL_ISOLATION" to (C.GENERAL_ISOLATION_REPS_LOW to C.GENERAL_ISOLATION_REPS_HIGH),
        "BODYWEIGHT_EASY_A" to (C.BODYWEIGHT_EASY_REPS_A_LOW to C.BODYWEIGHT_EASY_REPS_A_HIGH),
        "BODYWEIGHT_EASY_B" to (C.BODYWEIGHT_EASY_REPS_B_LOW to C.BODYWEIGHT_EASY_REPS_B_HIGH),
        "BODYWEIGHT_HARD_A" to (C.BODYWEIGHT_HARD_REPS_A_LOW to C.BODYWEIGHT_HARD_REPS_A_HIGH),
        "BODYWEIGHT_HARD_B" to (C.BODYWEIGHT_HARD_REPS_B_LOW to C.BODYWEIGHT_HARD_REPS_B_HIGH),
        "BUILDER_COMPOUND" to (C.BUILDER_COMPOUND_REPS_LOW to C.BUILDER_COMPOUND_REPS_HIGH),
        "BUILDER_ISOLATION" to (C.BUILDER_ISOLATION_REPS_LOW to C.BUILDER_ISOLATION_REPS_HIGH)
    )

    @Test fun everySoftRepRange_isInsideTheHardLimits() {
        pairs.forEach { (name, range) ->
            val (low, high) = range
            val width = high - low
            assertTrue("$name low $low below ${C.ROUTINE_MIN_REPS}", low >= C.ROUTINE_MIN_REPS)
            assertTrue("$name high $high above ${C.ROUTINE_MAX_REPS}", high <= C.ROUTINE_MAX_REPS)
            assertTrue("$name width $width outside ${C.ROUTINE_MIN_REP_WIDTH}..${C.ROUTINE_MAX_REP_WIDTH}",
                width in C.ROUTINE_MIN_REP_WIDTH..C.ROUTINE_MAX_REP_WIDTH)
        }
    }
}
