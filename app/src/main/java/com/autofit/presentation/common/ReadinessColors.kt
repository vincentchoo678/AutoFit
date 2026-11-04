package com.autofit.presentation.common

import androidx.compose.ui.graphics.Color
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.theme.AutoFitColors

// Exhaustive whens (no else) so a new ReadinessLevel fails to compile here.
fun ReadinessLevel.flagColor(): Color = when (this) {
    ReadinessLevel.GREEN -> AutoFitColors.Recovered
    ReadinessLevel.YELLOW -> AutoFitColors.Moderate
    ReadinessLevel.RED -> AutoFitColors.Fatigued
}

/** Text colour for use on a flag-tinted pill. */
fun ReadinessLevel.flagDarkColor(): Color = when (this) {
    ReadinessLevel.GREEN -> AutoFitColors.RecoveredDark
    ReadinessLevel.YELLOW -> AutoFitColors.ModerateDark
    ReadinessLevel.RED -> AutoFitColors.FatiguedDark
}

fun ReadinessLevel.flagLabel(): String = when (this) {
    ReadinessLevel.GREEN -> "Green"
    ReadinessLevel.YELLOW -> "Yellow"
    ReadinessLevel.RED -> "Red"
}

/** Moderate tints a touch stronger so the amber stays readable. */
fun ReadinessLevel.pillTintAlpha(): Float =
    if (this == ReadinessLevel.YELLOW) AutoFitColors.MODERATE_PILL_TINT_ALPHA else AutoFitColors.PILL_TINT_ALPHA
