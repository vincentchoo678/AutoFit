package com.autofit.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.theme.AutoFitTheme

// Exhaustive whens (no else) so a new ReadinessLevel fails to compile here.
@Composable
@ReadOnlyComposable
fun ReadinessLevel.flagColor(): Color = when (this) {
    ReadinessLevel.GREEN -> AutoFitTheme.colors.Recovered
    ReadinessLevel.YELLOW -> AutoFitTheme.colors.Moderate
    ReadinessLevel.RED -> AutoFitTheme.colors.Fatigued
}

/** Text colour for use on a flag-tinted pill. */
@Composable
@ReadOnlyComposable
fun ReadinessLevel.flagDarkColor(): Color = when (this) {
    ReadinessLevel.GREEN -> AutoFitTheme.colors.RecoveredDark
    ReadinessLevel.YELLOW -> AutoFitTheme.colors.ModerateDark
    ReadinessLevel.RED -> AutoFitTheme.colors.FatiguedDark
}

fun ReadinessLevel.flagLabel(): String = when (this) {
    ReadinessLevel.GREEN -> "Green"
    ReadinessLevel.YELLOW -> "Yellow"
    ReadinessLevel.RED -> "Red"
}

/** Moderate tints a touch stronger so the amber stays readable. */
@Composable
@ReadOnlyComposable
fun ReadinessLevel.pillTintAlpha(): Float =
    if (this == ReadinessLevel.YELLOW) AutoFitTheme.colors.ModeratePillTintAlpha else AutoFitTheme.colors.PillTintAlpha
