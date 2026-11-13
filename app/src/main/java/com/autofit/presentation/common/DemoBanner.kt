package com.autofit.presentation.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.autofit.presentation.theme.AutoFitTheme

/**
 * The active demo scenario's label, or null. Provided once in MainActivity; always null in release builds (the store
 * does not exist there) and in previews/tests.
 */
val LocalDemoLabel = compositionLocalOf<String?> { null }

/** Thin "Demo mode: <Scenario>" line so sample values are never mistaken for real data. Draws nothing when off. */
@Composable
fun DemoBanner(modifier: Modifier = Modifier) {
    val label = LocalDemoLabel.current ?: return
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Demo mode: $label", style = MaterialTheme.typography.titleSmall, color = AutoFitTheme.colors.Fatigued)
    }
}
