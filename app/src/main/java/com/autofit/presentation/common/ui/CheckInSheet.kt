package com.autofit.presentation.common.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.autofit.presentation.common.TestTags
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.CheckIn

/** Words shown to the user. No "RIR", so it reads the same in simplified mode. */
fun checkInLabel(checkIn: CheckIn): String = when (checkIn) {
    CheckIn.FRESH -> "Fresh"
    CheckIn.TIRED -> "A bit tired"
    CheckIn.RUN_DOWN -> "Run down"
}

/** Test id for a check-in answer: the sheet and the Readiness screen use "checkin_*", the Today card "today_checkin_*". */
private fun checkInTag(option: CheckIn, onToday: Boolean): String = when (option) {
    CheckIn.FRESH -> if (onToday) TestTags.TODAY_CHECKIN_FRESH else TestTags.CHECKIN_FRESH
    CheckIn.TIRED -> if (onToday) TestTags.TODAY_CHECKIN_TIRED else TestTags.CHECKIN_TIRED
    CheckIn.RUN_DOWN -> if (onToday) TestTags.TODAY_CHECKIN_RUNDOWN else TestTags.CHECKIN_RUNDOWN
}

/** One tap before the workout. Swiping the sheet away counts as Skip, so the workout always opens. */
@Composable
fun CheckInSheet(onAnswer: (CheckIn?) -> Unit) {
    AutoFitSheet(onDismiss = { onAnswer(null) }) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("How do you feel today?", style = MaterialTheme.typography.titleLarge)
            CheckIn.entries.forEach { option ->
                PrimaryButton(checkInLabel(option), onClick = { onAnswer(option) }, modifier = Modifier.testTag(checkInTag(option, onToday = false)))
            }
            TextAction("Skip", onClick = { onAnswer(null) }, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** The same three answers as chips (Readiness screen and Today card). Wraps to a second line at large font scales. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckInChips(selected: CheckIn?, onSelect: (CheckIn) -> Unit, onToday: Boolean = false) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckIn.entries.forEach { option ->
            val isSelected = option == selected
            ChoiceChip(
                checkInLabel(option),
                selected = isSelected,
                onClick = { onSelect(option) },
                // TalkBack: "Fresh, selected" / "A bit tired" / "Run down".
                modifier = Modifier.testTag(checkInTag(option, onToday)).semantics { this.selected = isSelected }
            )
        }
    }
}
