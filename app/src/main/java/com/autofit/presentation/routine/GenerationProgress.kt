package com.autofit.presentation.routine

import com.autofit.domain.common.AutoFitConstants
import kotlin.math.exp

/**
 * Progress shown while the AI builds a routine. This is an ESTIMATE based on elapsed time only: the request gives no
 * real progress, so the bar is honest about nothing except "this usually takes about 20 seconds". It eases out to 0.90
 * at the expected time, then creeps toward 0.95 without ever reaching it; only a real success completes the bar.
 */
fun estimatedProgress(elapsedMs: Long): Float {
    val expected = AutoFitConstants.GENERATION_EXPECTED_MS.toFloat()
    val target = AutoFitConstants.GENERATION_PROGRESS_TARGET
    val ceiling = AutoFitConstants.GENERATION_PROGRESS_CEILING
    val t = elapsedMs.coerceAtLeast(0L).toFloat()
    if (t <= expected) {
        val left = 1f - t / expected
        return target * (1f - left * left) // ease-out: fast at first, slowing toward the target
    }
    val creep = target + (ceiling - target) * (1f - exp(-(t - expected) / expected))
    // Float rounding must not let a very long wait land exactly on the ceiling.
    return creep.coerceAtMost(ceiling - CEILING_MARGIN)
}

private const val CEILING_MARGIN = 0.001f

/** The line under the bar. It follows the estimate, so it is flavour text, not a report of what the AI is doing. */
fun generationStage(progress: Float): String = when {
    progress < 0.15f -> "Reading your profile"
    progress < 0.55f -> "Choosing exercises for your equipment"
    progress < 0.80f -> "Setting sets and rep ranges"
    else -> "Checking every exercise against the library"
}
