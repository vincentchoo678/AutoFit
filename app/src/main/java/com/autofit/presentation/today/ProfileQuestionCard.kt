package com.autofit.presentation.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.autofit.domain.model.AgeCheck
import com.autofit.domain.model.DailyActivity
import com.autofit.domain.model.validateAge
import com.autofit.presentation.common.ui.AgeField
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.ChoiceCard
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.theme.AutoFitTheme

/**
 * One-time card for profiles saved before profile-v2: asks for whatever is still missing (age, daily activity)
 * together. Save stays disabled until every shown question has a valid answer.
 */
@Composable
fun ProfileQuestionCard(
    missingAge: Boolean,
    missingActivity: Boolean,
    onSave: (age: Int?, activity: DailyActivity?) -> Unit,
    modifier: Modifier = Modifier
) {
    var ageText by rememberSaveable { mutableStateOf("") }
    var activityName by rememberSaveable { mutableStateOf<String?>(null) }
    val activity = DailyActivity.entries.firstOrNull { it.name == activityName }
    val check = validateAge(ageText)
    val ageOk = !missingAge || check is AgeCheck.Valid
    val activityOk = !missingActivity || activity != null
    // Quiet while empty, like the profile screen.
    val ageError = (check as? AgeCheck.Invalid)?.message?.takeIf { missingAge && ageText.isNotEmpty() }

    AppCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("One new question: how active is your day?", style = MaterialTheme.typography.titleMedium)
            Text("It helps AutoFit shape your next routine. You can change it later in your profile.", style = MaterialTheme.typography.bodySmall)
            if (missingAge) {
                AgeField(ageText, { ageText = it.filter { c -> c.isDigit() }.take(3) }, ageError)
            }
            if (missingActivity) {
                DailyActivity.entries.forEach { option ->
                    ChoiceCard(option.label, selected = option == activity, onClick = { activityName = option.name })
                }
            }
            PrimaryButton(
                "Save",
                onClick = {
                    onSave((check as? AgeCheck.Valid)?.years.takeIf { missingAge }, activity.takeIf { missingActivity })
                },
                enabled = ageOk && activityOk
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileQuestionCardPreview() {
    AutoFitTheme { ProfileQuestionCard(missingAge = true, missingActivity = true, onSave = { _, _ -> }) }
}
