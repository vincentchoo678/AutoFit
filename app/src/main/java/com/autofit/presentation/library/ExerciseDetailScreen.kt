package com.autofit.presentation.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.CustomExerciseResult
import com.autofit.domain.exercise.deleteBlockReason
import com.autofit.domain.history.ExerciseSession
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.history.bestSet
import com.autofit.domain.history.setScore
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SecondaryButton
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.history.formatSetText
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseDetailUiState(
    val isLoading: Boolean = true,
    val exercise: MasterExercise? = null,
    val owned: Set<Equipment> = Equipment.entries.toSet(),
    val sessionCount: Int = 0,
    val bestSetText: String? = null,
    /** Custom exercises only: why Delete is unavailable (null = it may be deleted). */
    val deleteBlock: String? = null,
    val deleted: Boolean = false
)

class ExerciseDetailViewModel(
    private val exerciseId: Long,
    private val library: MasterExerciseRepository,
    private val profileRepository: ProfileRepository,
    private val historyRepository: HistoryRepository,
    val manager: CustomExerciseManager
) : ViewModel() {
    private val _state = MutableStateFlow(ExerciseDetailUiState())
    val state: StateFlow<ExerciseDetailUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            profileRepository.observeProfile().collect { p ->
                _state.update { it.copy(owned = p?.availableEquipment ?: Equipment.entries.toSet()) }
            }
        }
        viewModelScope.launch {
            // Re-reads when the library OR the history changes (e.g. after editing, or after logging a set).
            library.observeAll().collect { all -> refresh(all.firstOrNull { it.id == exerciseId }) }
        }
        viewModelScope.launch {
            historyRepository.observeExerciseHistory(exerciseId).collect { sessions ->
                _state.update { it.copy(sessionCount = sessions.size, bestSetText = bestText(sessions)) }
                _state.value.exercise?.let { refresh(it) }
            }
        }
    }

    private suspend fun refresh(exercise: MasterExercise?) {
        val block = if (exercise?.isCustom == true) deleteBlockReason(manager.usage(exercise)) else null
        _state.update { it.copy(isLoading = false, exercise = exercise, deleteBlock = block) }
    }

    /** The best set over all sessions (same scoring as personal records). */
    private fun bestText(sessions: List<ExerciseSession>): String? =
        sessions.mapNotNull { s -> bestSet(s.exercise)?.let { set -> Triple(s.exercise, set, setScore(s.exercise, set) ?: 0.0) } }
            .maxByOrNull { it.third }
            ?.let { (ex, set, _) -> formatSetText(ex, set) }

    fun delete() {
        val exercise = _state.value.exercise ?: return
        viewModelScope.launch {
            if (manager.delete(exercise) == CustomExerciseResult.Deleted) _state.update { it.copy(deleted = true) }
        }
    }

    class Factory(
        private val exerciseId: Long,
        private val library: MasterExerciseRepository,
        private val profileRepository: ProfileRepository,
        private val historyRepository: HistoryRepository,
        private val manager: CustomExerciseManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ExerciseDetailViewModel(exerciseId, library, profileRepository, historyRepository, manager) as T
    }
}

@Composable
fun ExerciseDetailScreen(
    viewModel: ExerciseDetailViewModel,
    onBack: () -> Unit,
    onOpenProgress: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }

    val exercise = state.exercise
    if (editing && exercise != null) {
        ExerciseFormSheet(
            initialName = exercise.name,
            editing = exercise,
            submit = { d -> viewModel.manager.update(exercise, d.muscleGroup, d.required, d.isCompound) },
            onSaved = { editing = false },
            onDismiss = { editing = false }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = AutoFitColors.Surface,
            title = { Text("Delete ${exercise?.name ?: "this exercise"}?") },
            confirmButton = { TextAction("Delete", color = AutoFitColors.Fatigued, onClick = { confirmDelete = false; viewModel.delete() }) },
            dismissButton = { TextAction("Cancel", onClick = { confirmDelete = false }) }
        )
    }

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Exercise", onBack = onBack)
        if (state.isLoading || exercise == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitColors.Ink, trackColor = AutoFitColors.Divider)
            }
        } else {
            ExerciseDetailContent(
                state = state,
                exercise = exercise,
                onOpenProgress = { onOpenProgress(exercise.id) },
                onEdit = { editing = true },
                onDelete = { confirmDelete = true }
            )
        }
    }
}

@Composable
fun ExerciseDetailContent(
    state: ExerciseDetailUiState,
    exercise: MasterExercise,
    onOpenProgress: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenHeader(title = exercise.name, subtitle = exerciseSubtitle(exercise))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoChip(kindLabel(exercise))
            if (exercise.isCustom) InfoChip("Custom")
        }
        availabilityCaption(exercise, state.owned)?.let { Text(it, style = MaterialTheme.typography.labelMedium) }

        AppCard {
            Text("Your history", style = MaterialTheme.typography.titleMedium)
            if (state.sessionCount == 0) {
                Text("Not logged yet.", style = MaterialTheme.typography.bodyMedium, color = AutoFitColors.TextBody, modifier = Modifier.padding(top = 4.dp))
            } else {
                Text(plural(state.sessionCount, "session", "sessions"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                state.bestSetText?.let { Text("Best set: $it", style = MaterialTheme.typography.bodyMedium, color = AutoFitColors.TextBody) }
            }
        }
        if (state.sessionCount > 0) SecondaryButton("Open progress", onClick = onOpenProgress)

        if (exercise.isCustom) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextAction("Edit", onClick = onEdit)
                if (state.deleteBlock == null) TextAction("Delete", color = AutoFitColors.Fatigued, onClick = onDelete)
            }
            // Never cascade-delete history: a used exercise just explains why it can't go.
            state.deleteBlock?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun ExerciseDetailPreview() {
    val ring = MasterExercise(3, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
    AutoFitTheme {
        ExerciseDetailContent(
            ExerciseDetailUiState(false, ring, emptySet(), sessionCount = 2, bestSetText = "20 reps", deleteBlock = "Used in 2 workouts, can't be deleted"),
            ring, {}, {}, {}
        )
    }
}
