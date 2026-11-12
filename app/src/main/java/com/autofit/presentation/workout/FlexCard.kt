package com.autofit.presentation.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.autofit.domain.workout.TemplateUpdate
import com.autofit.domain.workout.text
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.theme.AutoFitTheme

/**
 * "You changed today's workout" under the summary stats. Not a dialog: logging never waits for it, and leaving the
 * screen without choosing is "Keep original". When the update would break the routine rules, the reason shows and
 * only "Keep original" is enabled.
 */
@Composable
fun FlexCard(card: FlexCardUiState, onUpdate: () -> Unit, onKeep: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("You changed today's workout", style = MaterialTheme.typography.titleMedium)
            card.changes.forEach { Text(it.text(), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody) }
            val blocked = card.update as? TemplateUpdate.Blocked
            blocked?.let { Text(it.reason, style = MaterialTheme.typography.bodySmall, color = AutoFitTheme.colors.Fatigued) }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Update routine", onClick = onUpdate, enabled = blocked == null, modifier = Modifier.weight(1f))
                SecondaryButton("Keep original", onClick = onKeep, modifier = Modifier.weight(1f))
            }
        }
    }
}
