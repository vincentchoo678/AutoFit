package com.autofit.presentation.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autofit.domain.model.MasterExercise
import com.autofit.presentation.common.userMessage

/** Material 3 bottom sheet for swapping an exercise. Confirm replaces it for THIS session only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapSheet(
    state: SwapSheetState,
    onDismiss: () -> Unit,
    onPickFromList: () -> Unit,
    onSelect: (MasterExercise) -> Unit,
    onConfirm: () -> Unit
) {
    if (state is SwapSheetState.Hidden) return
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (state) {
                SwapSheetState.Hidden -> Unit

                is SwapSheetState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.padding(4.dp))
                        Text("Finding an alternative for ${state.currentName}...", style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = onPickFromList) { Text("Pick from a list") }
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                }

                is SwapSheetState.Suggestion -> {
                    Text("Swap ${state.currentName} for", style = MaterialTheme.typography.labelLarge)
                    Text(state.suggestion.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${state.suggestion.primaryMuscleGroup} · ${state.suggestion.equipmentType}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.reason?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (state.fromCache) Text("Saved suggestion", style = MaterialTheme.typography.labelSmall)
                    ConfirmCancelRow(enabled = true, onConfirm = onConfirm, onCancel = onDismiss)
                    TextButton(onClick = onPickFromList) { Text("Pick from a list instead") }
                }

                is SwapSheetState.Failed -> {
                    Text("${state.failure.userMessage()}\nYou can pick an alternative from the list instead.")
                    CandidateList(state.candidates, state.selected, onSelect)
                    ConfirmCancelRow(enabled = state.selected != null, onConfirm = onConfirm, onCancel = onDismiss)
                }

                is SwapSheetState.CandidateList -> {
                    Text("Swap ${state.currentName} for", style = MaterialTheme.typography.titleMedium)
                    CandidateList(state.candidates, state.selected, onSelect)
                    ConfirmCancelRow(enabled = state.selected != null, onConfirm = onConfirm, onCancel = onDismiss)
                }

                is SwapSheetState.NoCandidates -> {
                    Text(
                        "No alternative for ${state.currentName} matches your equipment. " +
                            "Add equipment in your profile to see more options."
                    )
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun ConfirmCancelRow(enabled: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
        Button(onClick = onConfirm, enabled = enabled, modifier = Modifier.weight(1f)) { Text("Confirm") }
    }
}

@Composable
private fun CandidateList(candidates: List<MasterExercise>, selected: MasterExercise?, onSelect: (MasterExercise) -> Unit) {
    LazyColumn(Modifier.heightIn(max = 320.dp)) {
        items(candidates, key = { it.id }) { exercise ->
            Row(
                Modifier.fillMaxWidth().clickable { onSelect(exercise) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, fontWeight = FontWeight.SemiBold)
                    Text(
                        exercise.equipmentType,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected?.id == exercise.id) {
                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                }
            }
            HorizontalDivider()
        }
    }
}
