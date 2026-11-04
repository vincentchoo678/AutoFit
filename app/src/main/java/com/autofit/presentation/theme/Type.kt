package com.autofit.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Unit text next to a hero number: 25 sp Regular, TextSecondary. */
val HeroUnitSize: TextUnit = 25.sp

/**
 * Slot -> spec role. Screens use the slots, never raw sizes. Built per theme because the muted label styles carry
 * the active palette's TextSecondary.
 */
fun autoFitTypography(secondaryColor: Color): Typography {
    fun style(
        size: Float,
        weight: FontWeight,
        spacing: Float = 0f,
        lineHeight: Float = size * 1.25f,
        secondary: Boolean = false
    ) = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = spacing.sp,
        color = if (secondary) secondaryColor else Color.Unspecified
    )

    return Typography(
        displayLarge = style(74f, FontWeight.Bold, -3.4f, lineHeight = 78f),      // Hero number
        headlineLarge = style(30f, FontWeight.Bold, -1f, lineHeight = 36f),       // Screen title
        headlineMedium = style(27f, FontWeight.Bold, -0.7f, lineHeight = 32f),    // State headline, stat values
        headlineSmall = style(30f, FontWeight.Bold, -1f, lineHeight = 36f),       // legacy screens: same as title
        titleLarge = style(22f, FontWeight.Bold, -0.5f, lineHeight = 28f),        // Item title large
        titleMedium = style(17f, FontWeight.SemiBold, lineHeight = 22f),          // Section title
        titleSmall = style(15.5f, FontWeight.SemiBold, lineHeight = 20f),         // Row names
        labelLarge = style(15.5f, FontWeight.SemiBold, lineHeight = 20f),         // Button
        bodyLarge = style(14.5f, FontWeight.Normal, lineHeight = 20f),            // Body
        bodyMedium = style(14f, FontWeight.Normal, lineHeight = 20f),             // Body
        labelMedium = style(13f, FontWeight.Normal, lineHeight = 18f, secondary = true), // Label
        bodySmall = style(12.5f, FontWeight.Normal, lineHeight = 17f, secondary = true), // Label
        labelSmall = style(11.5f, FontWeight.Normal, lineHeight = 16f, secondary = true) // Caption
    )
}
