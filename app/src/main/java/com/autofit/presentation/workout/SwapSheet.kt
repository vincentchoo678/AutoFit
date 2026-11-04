package com.autofit.presentation.workout

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.ReadinessLevel
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.AutoFitSheet
import com.autofit.presentation.common.ui.FlagCard
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.common.ui.StatusDotLine
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.common.userMessage
import com.autofit.presentation.theme.AutoFitTheme

/** Bottom sheet for swapping an exercise. Confirm replaces it for THIS session only. */
@Composable
fun SwapSheet(
    state: SwapSheetState,
    onDismiss: () -> Unit,
    onPickFromList: () -> Unit,
    onSelect: (MasterExercise) -> Unit,
    onConfirm: () -> Unit
) {
    if (state is SwapSheetState.Hidden) return
    AutoFitSheet(onDismiss = onDismiss) {
        SwapSheetContent(state, onDismiss, onPickFromList, onSelect, onConfirm)
    }
}

/** Stateless body of the sheet; previews render each of the five states with it. */
@Composable
fun SwapSheetContent(
    state: SwapSheetState,
    onDismiss: () -> Unit,
    onPickFromList: () -> Unit,
    onSelect: (MasterExercise) -> Unit,
    onConfirm: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (state) {
            SwapSheetState.Hidden -> Unit

            is SwapSheetState.Loading -> {
                SheetHeader(state.candidates)
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = AutoFitTheme.colors.Ink, trackColor = AutoFitTheme.colors.Divider)
                    Text("Finding an alternative for ${state.currentName}...", style = MaterialTheme.typography.titleMedium)
                }
                TextAction("Pick from a list", onClick = onPickFromList, modifier = Modifier.align(Alignment.CenterHorizontally))
                SecondaryButton("Keep original", onClick = onDismiss)
            }

            is SwapSheetState.Suggestion -> {
                SheetHeader(state.candidates)
                // Cached answers need no AI call; fresh ones were checked against the library before showing.
                if (state.fromCache) {
                    SourcePill("Saved suggestion", AutoFitTheme.colors.Recovered)
                } else {
                    SourcePill("Suggested by AI", AutoFitTheme.colors.Ink)
                }
                Column {
                    Text(state.suggestion.name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp))
                    Text(equipmentLine(state.suggestion), style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextSecondary)
                }
                state.reason?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AutoFitTheme.colors.TextBody,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    if (state.fromCache) "No AI call needed for this swap" else "Checked against your exercise library",
                    style = MaterialTheme.typography.labelSmall
                )
                SectionDivider()
                Text("Replacing ${state.currentName}", style = MaterialTheme.typography.labelSmall)
                TextAction("Pick from a list instead", onClick = onPickFromList, modifier = Modifier.align(Alignment.CenterHorizontally))
                ButtonsRow(confirmEnabled = true, onConfirm = onConfirm, onKeep = onDismiss)
            }

            is SwapSheetState.Failed -> {
                SheetHeader(state.candidates)
                FlagCard(ReadinessLevel.RED) {
                    StatusDotLine("AI unavailable", AutoFitTheme.colors.Fatigued, textColor = AutoFitTheme.colors.FatiguedDark, bold = true)
                    Text(
                        "${state.failure.userMessage()}\nYou can pick an alternative from the list instead.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AutoFitTheme.colors.TextBody,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                CandidateList(state.candidates, state.selected, onSelect)
                PickFooter(state.currentName, state.selected, onConfirm, onDismiss)
            }

            is SwapSheetState.CandidateList -> {
                SheetHeader(state.candidates)
                CandidateList(state.candidates, state.selected, onSelect)
                PickFooter(state.currentName, state.selected, onConfirm, onDismiss)
            }

            is SwapSheetState.NoCandidates -> {
                SheetHeader(emptyList())
                AppCard {
                    Text(
                        "No alternative for ${state.currentName} matches your equipment. " +
                            "Add equipment in your profile to see more options.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                PrimaryButton("Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun SheetHeader(candidates: List<MasterExercise>) {
    Column {
        Text("Swap exercise", style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp))
        val group = candidates.firstOrNull()?.primaryMuscleGroup
        Text(
            if (group != null) "$group, same target muscle group" else "Same target muscle group",
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/** Fill pill (24 dp) with an 8 dp dot saying where the suggestion came from. */
@Composable
private fun SourcePill(label: String, dot: Color) {
    Row(
        Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AutoFitTheme.colors.Fill)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = AutoFitTheme.colors.Ink)
    }
}

/** After a manual pick: shows "Your pick" with the chosen name above the buttons. */
@Composable
private fun PickFooter(currentName: String, selected: MasterExercise?, onConfirm: () -> Unit, onKeep: () -> Unit) {
    if (selected != null) {
        SourcePill("Your pick", AutoFitTheme.colors.Ink)
        Text(selected.name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp))
    }
    Text("Replacing $currentName", style = MaterialTheme.typography.labelSmall)
    ButtonsRow(confirmEnabled = selected != null, onConfirm = onConfirm, onKeep = onKeep)
}

@Composable
private fun ButtonsRow(confirmEnabled: Boolean, onConfirm: () -> Unit, onKeep: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton("Keep original", onClick = onKeep, modifier = Modifier.weight(1f))
        PrimaryButton("Confirm swap", onClick = onConfirm, enabled = confirmEnabled, modifier = Modifier.weight(1f))
    }
}

private fun equipmentLine(exercise: MasterExercise): String =
    "${exercise.equipmentType}, ${if (exercise.isCompound) "compound" else "isolation"}"

/** Rows like the routine preview list; the selected row gets a Fill background and an Ink check. */
@Composable
private fun CandidateList(candidates: List<MasterExercise>, selected: MasterExercise?, onSelect: (MasterExercise) -> Unit) {
    LazyColumn(Modifier.heightIn(max = 280.dp)) {
        items(candidates, key = { it.id }) { exercise ->
            val isSelected = selected?.id == exercise.id
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) AutoFitTheme.colors.Fill else Color.Transparent)
                    .clickable { onSelect(exercise) }
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                    Text(exercise.equipmentType, style = MaterialTheme.typography.labelMedium)
                }
                if (isSelected) {
                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = AutoFitTheme.colors.Ink)
                }
            }
            SectionDivider()
        }
    }
}

// ---- Previews: the five states, plus cache vs AI ----

private val FlyEx = MasterExercise(10, "Cable Fly", "Chest", "Cable", false, emptySet())
private val DbPress = MasterExercise(11, "Dumbbell Bench Press", "Chest", "Dumbbell", true, emptySet())
private val Candidates = listOf(DbPress, FlyEx, MasterExercise(12, "Machine Chest Press", "Chest", "Machine", true, emptySet()))

@Composable
private fun SwapPreviewHost(state: SwapSheetState) {
    AutoFitTheme {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            SwapSheetContent(state, {}, {}, {}, {})
        }
    }
}

@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0B0B0B, uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 560)
@Preview(showBackground = true, heightDp = 560)
@Composable
private fun SwapSuggestionAiPreview() = SwapPreviewHost(
    SwapSheetState.Suggestion(1, "Barbell Bench Press", DbPress, "Same pressing pattern with a longer range of motion.", false, Candidates)
)

@Preview(showBackground = true, heightDp = 560)
@Composable
private fun SwapSuggestionCachePreview() = SwapPreviewHost(
    SwapSheetState.Suggestion(1, "Barbell Bench Press", DbPress, null, true, Candidates)
)

@Preview(showBackground = true, heightDp = 400)
@Composable
private fun SwapLoadingPreview() = SwapPreviewHost(SwapSheetState.Loading(1, "Barbell Bench Press", Candidates))

@Preview(showBackground = true, heightDp = 760)
@Composable
private fun SwapFailedPreview() = SwapPreviewHost(
    SwapSheetState.Failed(1, "Barbell Bench Press", AiFailureReason.NETWORK, Candidates, selected = FlyEx)
)

@Preview(showBackground = true, heightDp = 560)
@Composable
private fun SwapCandidateListPreview() = SwapPreviewHost(
    SwapSheetState.CandidateList(1, "Barbell Bench Press", Candidates, selected = DbPress)
)

@Preview(showBackground = true, heightDp = 360)
@Composable
private fun SwapNoCandidatesPreview() = SwapPreviewHost(SwapSheetState.NoCandidates("Barbell Bench Press"))
