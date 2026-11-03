package com.autofit.presentation.common

import androidx.compose.ui.graphics.Color
import com.autofit.domain.model.ReadinessLevel

// The design palette's three flag colours, kept in one place.
val ReadinessGreen = Color(0xFF12714A)
val ReadinessYellow = Color(0xFFA8741A)
val ReadinessRed = Color(0xFFA8342A)

fun ReadinessLevel.flagColor(): Color = when (this) {
    ReadinessLevel.GREEN -> ReadinessGreen
    ReadinessLevel.YELLOW -> ReadinessYellow
    ReadinessLevel.RED -> ReadinessRed
}
