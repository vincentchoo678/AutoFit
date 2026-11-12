package com.autofit.presentation.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.domain.routine.Reminder
import com.autofit.domain.routine.ReminderKind
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.theme.AutoFitTheme

/** At most this many reminders are shown (the routine itself stays the focus). */
const val MAX_REMINDER_LINES = 3

const val REMINDERS_TITLE = "A few gentle reminders"

/**
 * "A few gentle reminders": the soft training targets (docs/training-principles.md [S]) the routine misses. Collapsed by
 * default, at most [MAX_REMINDER_LINES] lines when open, nothing at all when every target is met. It never blocks anything.
 */
@Composable
fun GentleRemindersCard(reminders: List<Reminder>, modifier: Modifier = Modifier) {
    if (reminders.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    AppCard(modifier.fillMaxWidth(), onClick = { open = !open }) {
        Row(Modifier.fillMaxWidth()) {
            Text(REMINDERS_TITLE, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (open) "Hide" else reminders.size.toString(), style = MaterialTheme.typography.labelMedium)
        }
        if (open) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                reminders.take(MAX_REMINDER_LINES).forEach { Text("• ${it.message}", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GentleRemindersPreview() {
    AutoFitTheme {
        GentleRemindersCard(
            listOf(
                Reminder(ReminderKind.LOW_VOLUME, "Low weekly sets: Arms (2, aim for 6-12)."),
                Reminder(ReminderKind.PULL_VS_PUSH, "Back sets (6) are fewer than chest and shoulder sets (10).")
            )
        )
    }
}
