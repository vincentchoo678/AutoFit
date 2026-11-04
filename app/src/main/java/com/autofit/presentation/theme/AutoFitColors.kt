package com.autofit.presentation.theme

import androidx.compose.ui.graphics.Color

// Design tokens from the v3 mockups. Colour carries meaning only for readiness (and destructive red).
object AutoFitColors {
    val Ink = Color(0xFF000000)
    val OnInk = Color(0xFFFFFFFF)
    val Surface = Color(0xFFFFFFFF)
    val Fill = Color(0xFFF4F4F4)
    val Divider = Color(0xFFEFEFEF)
    val Outline = Color(0xFFDFDFDF)
    val TextSecondary = Color(0xFF767676)
    val TextBody = Color(0xFF5A5A5A)
    val TextDisabled = Color(0xFF9C9C9C)

    val Recovered = Color(0xFF12714A)
    val Moderate = Color(0xFFA8741A)
    val Fatigued = Color(0xFFA8342A)

    // Text colours used on top of a flag-tinted pill.
    val RecoveredDark = Color(0xFF0E5C3C)
    val ModerateDark = Color(0xFF8A5E12)
    val FatiguedDark = Color(0xFF8A2A22)

    /** Outline of the "Unrecognized" box on the failed-generation screen. */
    val FatiguedOutline = Color(0xFFE2C4C0)
    val SheetHandle = Color(0xFFD8D8D8)

    const val CARD_TINT_ALPHA = 0.06f
    const val PILL_TINT_ALPHA = 0.12f
    const val MODERATE_PILL_TINT_ALPHA = 0.14f
    const val INACTIVE_SEGMENT_ALPHA = 0.09f
}
