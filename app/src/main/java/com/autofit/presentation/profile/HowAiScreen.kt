package com.autofit.presentation.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme

/** Static explanation of the hybrid architecture (also useful for the report and examiners). */
@Composable
fun HowAiScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "How AutoFit uses AI", onBack = onBack)
        HowAiContent()
    }
}

@Composable
fun HowAiContent(modifier: Modifier = Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Section(
            "What the AI does",
            "It builds your first routine, and it suggests exercise swaps from a list your phone prepares."
        )
        Section(
            "What stays on your phone",
            "All load maths, readiness, history and measurements. The app works offline for everything except " +
                "building a routine and asking for a swap."
        )
        Section(
            "What is sent",
            "Your profile, your last two workouts summarised per exercise, and the allowed exercise names. " +
                "Never your full history, your heart rate or your measurements."
        )
        Section(
            "Safety checks",
            "Every exercise the AI names must be in your exercise library, or the whole answer is rejected."
        )
    }
}

@Composable
private fun Section(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = AutoFitColors.TextBody)
    }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun HowAiPreview() {
    AutoFitTheme { HowAiContent() }
}
