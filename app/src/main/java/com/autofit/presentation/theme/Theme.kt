package com.autofit.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val AutoFitColorScheme = lightColorScheme(
    primary = AutoFitColors.Ink,
    onPrimary = AutoFitColors.OnInk,
    primaryContainer = AutoFitColors.Fill,
    onPrimaryContainer = AutoFitColors.Ink,
    secondary = AutoFitColors.Ink,
    onSecondary = AutoFitColors.OnInk,
    secondaryContainer = AutoFitColors.Fill,
    onSecondaryContainer = AutoFitColors.Ink,
    tertiary = AutoFitColors.Ink,
    onTertiary = AutoFitColors.OnInk,
    background = AutoFitColors.Surface,
    onBackground = AutoFitColors.Ink,
    surface = AutoFitColors.Surface,
    onSurface = AutoFitColors.Ink,
    surfaceVariant = AutoFitColors.Fill,
    onSurfaceVariant = AutoFitColors.TextSecondary,
    surfaceTint = AutoFitColors.Surface,
    surfaceContainerLowest = AutoFitColors.Surface,
    surfaceContainerLow = AutoFitColors.Fill,
    surfaceContainer = AutoFitColors.Fill,
    surfaceContainerHigh = AutoFitColors.Fill,
    surfaceContainerHighest = AutoFitColors.Fill,
    outline = AutoFitColors.Outline,
    outlineVariant = AutoFitColors.Divider,
    error = AutoFitColors.Fatigued
)

/**
 * Light only, no dynamic colour: the mockups have no dark variant (known limitation).
 * Deliberately takes no darkTheme/dynamicColor parameters so nothing can switch them on.
 */
@Composable
fun AutoFitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AutoFitColorScheme,
        typography = AutoFitTypography,
        content = content
    )
}
