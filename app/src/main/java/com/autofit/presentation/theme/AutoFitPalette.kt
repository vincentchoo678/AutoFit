package com.autofit.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Theme-aware design tokens. Screens read them as `AutoFitTheme.colors.<token>`; nothing outside this package may
 * hard-code a colour. The light values are the original mockup colours, unchanged.
 * (Token names stay capitalised on purpose: they are the v3 design-token names.)
 */
@Immutable
data class AutoFitPalette(
    val isDark: Boolean,
    /** Primary text and the primary button fill. */
    val Ink: Color,
    val OnInk: Color,
    val Surface: Color,
    val Fill: Color,
    val Divider: Color,
    val Outline: Color,
    val TextSecondary: Color,
    val TextBody: Color,
    val TextDisabled: Color,

    val Recovered: Color,
    val Moderate: Color,
    val Fatigued: Color,
    /** "Done" ticks and bars on Today: the Recovered green as a fill, with the colour of the icon drawn on it. */
    val Done: Color,
    val OnDone: Color,
    /** Text colours used on top of a flag-tinted pill or card. */
    val RecoveredDark: Color,
    val ModerateDark: Color,
    val FatiguedDark: Color,

    /** Outline of the "Unrecognized" box on the failed-generation screen. */
    val FatiguedOutline: Color,
    val SheetHandle: Color,
    /** Pressed-state Fill. */
    val FillPressed: Color,
    /** Unticked "later" set circle. */
    val LaterTickOutline: Color,
    val Scrim: Color,

    /** The prominent block ("Today's prescription"): black in light, Fill with an Outline border in dark. */
    val InkCard: Color,
    val InkCardBorder: Color,
    val OnInkCard: Color,
    val OnInkCardSecondary: Color,
    val InkCardCaption: Color,

    val CardTintAlpha: Float,
    val PillTintAlpha: Float,
    val ModeratePillTintAlpha: Float,
    val InactiveSegmentAlpha: Float
)

val LightPalette = AutoFitPalette(
    isDark = false,
    Ink = Color(0xFF000000),
    OnInk = Color(0xFFFFFFFF),
    Surface = Color(0xFFFFFFFF),
    Fill = Color(0xFFF4F4F4),
    Divider = Color(0xFFEFEFEF),
    Outline = Color(0xFFDFDFDF),
    TextSecondary = Color(0xFF767676),
    TextBody = Color(0xFF5A5A5A),
    TextDisabled = Color(0xFF9C9C9C),
    Recovered = Color(0xFF12714A),
    Moderate = Color(0xFFA8741A),
    Fatigued = Color(0xFFA8342A),
    Done = Color(0xFF12714A),
    OnDone = Color(0xFFFFFFFF),
    RecoveredDark = Color(0xFF0E5C3C),
    ModerateDark = Color(0xFF8A5E12),
    FatiguedDark = Color(0xFF8A2A22),
    FatiguedOutline = Color(0xFFE2C4C0),
    SheetHandle = Color(0xFFD8D8D8),
    FillPressed = Color(0xFFE9E9E9),
    LaterTickOutline = Color(0xFFE4E4E4),
    Scrim = Color(0x66000000), // Ink 40%, as before
    InkCard = Color(0xFF000000),
    InkCardBorder = Color.Transparent,
    OnInkCard = Color(0xFFFFFFFF),
    OnInkCardSecondary = Color(0xFFC4C4C4),
    InkCardCaption = Color(0xFF9C9C9C),
    CardTintAlpha = 0.06f,
    PillTintAlpha = 0.12f,
    ModeratePillTintAlpha = 0.14f,
    InactiveSegmentAlpha = 0.09f
)

val DarkPalette = AutoFitPalette(
    isDark = true,
    Ink = Color(0xFFFFFFFF),
    OnInk = Color(0xFF000000),
    Surface = Color(0xFF0B0B0B),
    Fill = Color(0xFF1A1A1A),
    Divider = Color(0xFF242424),
    Outline = Color(0xFF3A3A3A),
    TextSecondary = Color(0xFF9A9A9A),
    TextBody = Color(0xFFBDBDBD),
    TextDisabled = Color(0xFF5E5E5E),
    Recovered = Color(0xFF4CC38A),
    Moderate = Color(0xFFE0A940),
    Fatigued = Color(0xFFF0705F),
    Done = Color(0xFF4CC38A),
    OnDone = Color(0xFF000000),
    RecoveredDark = Color(0xFF7FE0B0),
    ModerateDark = Color(0xFFF2C875),
    FatiguedDark = Color(0xFFF7A397),
    FatiguedOutline = Color(0xFF6B3A34),
    SheetHandle = Color(0xFF4A4A4A),
    FillPressed = Color(0xFF262626),
    LaterTickOutline = Color(0xFF333333),
    Scrim = Color(0x99000000), // black 60%
    InkCard = Color(0xFF1A1A1A), // = Fill: a white card would glare
    InkCardBorder = Color(0xFF3A3A3A), // = Outline, 1 dp
    OnInkCard = Color(0xFFFFFFFF),
    OnInkCardSecondary = Color(0xFFBDBDBD),
    InkCardCaption = Color(0xFF9A9A9A),
    CardTintAlpha = 0.14f,
    PillTintAlpha = 0.22f,
    ModeratePillTintAlpha = 0.22f,
    InactiveSegmentAlpha = 0.16f
)

val LocalAutoFitPalette = staticCompositionLocalOf { LightPalette }
