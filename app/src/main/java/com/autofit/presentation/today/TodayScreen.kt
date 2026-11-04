package com.autofit.presentation.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.readiness.AssessReadinessUseCase
import com.autofit.domain.readiness.Assessment
import com.autofit.presentation.common.flagColor
import com.autofit.presentation.common.ui.CardShape
import com.autofit.presentation.common.ui.FlagCard
import com.autofit.presentation.common.ui.FlagPill
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SegmentedFlagBar
import com.autofit.presentation.readiness.stateBody
import com.autofit.presentation.readiness.stateHeadline
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Placeholder Today tab: today's automatic readiness flag and a way into the routine (built out in a later spec). */
class TodayViewModel(private val assessReadiness: AssessReadinessUseCase) : ViewModel() {
    private val _assessment = MutableStateFlow<Assessment?>(null)
    val assessment: StateFlow<Assessment?> = _assessment.asStateFlow()

    /** Assessing is free (it saves nothing), so it is simply redone whenever the tab is shown. */
    fun refresh() {
        viewModelScope.launch { _assessment.value = assessReadiness() }
    }

    class Factory(private val assessReadiness: AssessReadinessUseCase) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = TodayViewModel(assessReadiness) as T
    }
}

private val OverlineFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenReadiness: () -> Unit,
    onGoToRoutine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val assessment by viewModel.assessment.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    TodayContent(assessment, LocalDate.now(), onOpenReadiness, onGoToRoutine, modifier)
}

@Composable
fun TodayContent(
    assessment: Assessment?,
    today: LocalDate,
    onOpenReadiness: () -> Unit,
    onGoToRoutine: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        ScreenHeader(title = "Today", overline = today.format(OverlineFormat))

        if (assessment == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitColors.Ink, trackColor = AutoFitColors.Divider)
            }
        } else {
            val level = assessment.level
            FlagCard(level, Modifier.clip(CardShape).clickable(onClick = onOpenReadiness)) {
                Text("Readiness", style = MaterialTheme.typography.labelMedium)
                SegmentedFlagBar(level, Modifier.padding(top = 10.dp))
                Text(
                    stateHeadline(level),
                    style = MaterialTheme.typography.headlineMedium,
                    color = level.flagColor(),
                    modifier = Modifier.padding(top = 14.dp)
                )
                Text(
                    stateBody(level),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AutoFitColors.TextBody,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text("Tap to see why", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 12.dp))
            }
        }

        PrimaryButton("Go to your routine", onClick = onGoToRoutine)
    }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun TodayPreview() {
    AutoFitTheme {
        TodayContent(
            Assessment(ReadinessLevel.GREEN, 1.7f, 60, 61, 0.5f, null, null, 0, false, emptyList()),
            LocalDate.of(2026, 11, 4), {}, {}
        )
    }
}
