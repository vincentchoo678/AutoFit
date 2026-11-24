package com.autofit.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.autofit.presentation.common.TestTags
import com.autofit.presentation.theme.AutoFitTheme

/**
 * Debug builds only (google-signin addendum A4): the fake signed-in test user, and whether its email counts as verified
 * (off shows Verify your email). Never drawn in release: the caller passes null there.
 */
@Composable
fun DebugAccountSection(fakeUserOn: Boolean, emailVerified: Boolean, onFakeUser: (Boolean) -> Unit, onEmailVerified: (Boolean) -> Unit) {
    Column {
        Text("Debug account", style = MaterialTheme.typography.labelMedium)
        DebugSwitchRow("Fake signed-in test user", "Skips Google and Firebase. Turning it off signs out.", fakeUserOn, onFakeUser, TestTags.SETTINGS_FAKE_USER)
        DebugSwitchRow("Test user's email verified", "Off shows the Verify your email screen.", emailVerified, onEmailVerified, TestTags.SETTINGS_FAKE_USER_VERIFIED)
    }
}

@Composable
private fun DebugSwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.labelMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = AutoFitTheme.colors.Ink, checkedThumbColor = AutoFitTheme.colors.OnInk,
                uncheckedTrackColor = AutoFitTheme.colors.Fill, uncheckedThumbColor = AutoFitTheme.colors.TextDisabled,
                uncheckedBorderColor = AutoFitTheme.colors.Outline
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
