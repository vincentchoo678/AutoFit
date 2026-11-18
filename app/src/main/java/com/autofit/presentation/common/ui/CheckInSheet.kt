package com.autofit.presentation.common.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.CheckIn

/** Words shown to the user. No "RIR", so it reads the same in simplified mode. */
fun checkInLabel(checkIn: CheckIn): String = when (checkIn) {
    CheckIn.FRESH -> "Fresh"
    CheckIn.TIRED -> "A bit tired"
    CheckIn.RUN_DOWN -> "Run down"
}

/** One tap before the workout. Swiping the sheet away counts as Skip, so the workout always opens. */
@Composable
fun CheckInSheet(onAnswer: (CheckIn?) -> Unit) {
    AutoFitSheet(onDismiss = { onAnswer(null) }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("How do you feel today?", style = MaterialTheme.typography.titleLarge)
            CheckIn.entries.forEach { option ->
                PrimaryButton(checkInLabel(option), onClick = { onAnswer(option) })
            }
            TextAction("Skip", onClick = { onAnswer(null) }, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** The same three answers as chips, for changing today's answer on the Readiness screen. */
@Composable
fun CheckInChips(selected: CheckIn?, onSelect: (CheckIn) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckIn.entries.forEach { option ->
            ChoiceChip(checkInLabel(option), selected = option == selected, onClick = { onSelect(option) })
        }
    }
}
