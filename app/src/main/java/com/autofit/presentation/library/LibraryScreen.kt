package com.autofit.presentation.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.exercise.MUSCLE_GROUPS
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.presentation.common.BackTopAppBar
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.ChoiceChip
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.common.ui.PrimaryButton
import com.autofit.presentation.common.ui.ScreenHeader
import com.autofit.presentation.common.ui.SectionDivider
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoading: Boolean = true,
    val exercises: List<MasterExercise> = emptyList(),
    /** The profile's equipment (everything if no profile yet): drives "Available to me". */
    val owned: Set<Equipment> = Equipment.entries.toSet()
)

class LibraryViewModel(
    private val library: MasterExerciseRepository,
    private val profileRepository: ProfileRepository,
    val manager: CustomExerciseManager
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            library.observeAll().collect { all -> _state.update { it.copy(isLoading = false, exercises = all) } }
        }
        viewModelScope.launch {
            profileRepository.observeProfile().collect { p ->
                _state.update { it.copy(owned = p?.availableEquipment ?: Equipment.entries.toSet()) }
            }
        }
    }

    class Factory(
        private val library: MasterExerciseRepository,
        private val profileRepository: ProfileRepository,
        private val manager: CustomExerciseManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LibraryViewModel(library, profileRepository, manager) as T
    }
}

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }

    if (creating) {
        ExerciseFormSheet(
            initialName = "",
            editing = null,
            submit = { d -> viewModel.manager.create(d.name, d.muscleGroup, d.required, d.isCompound) },
            onSaved = { creating = false; onOpenExercise(it.id) },
            onDismiss = { creating = false }
        )
    }

    Column(modifier.fillMaxSize()) {
        BackTopAppBar(title = "Library", onBack = onBack)
        LibraryContent(state, onOpenExercise, onCreate = { creating = true })
    }
}

@Composable
fun LibraryContent(
    state: LibraryUiState,
    onOpenExercise: (Long) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var availableOnly by rememberSaveable { mutableStateOf(false) }
    val shown = filterLibrary(state.exercises, query, group, availableOnly, state.owned)

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(
            title = "Exercise library",
            subtitle = plural(state.exercises.size, "exercise", "exercises"),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search") },
            singleLine = true,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = AutoFitColors.Outline, focusedBorderColor = AutoFitColors.Ink),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp)) {
            item { ChoiceChip("All", selected = group == null, onClick = { group = null }) }
            items(MUSCLE_GROUPS) { g -> ChoiceChip(g, selected = group == g, onClick = { group = g }) }
        }
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("Available to me", selected = availableOnly, onClick = { availableOnly = !availableOnly })
        }

        if (state.isLoading) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AutoFitColors.Ink, trackColor = AutoFitColors.Divider)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (shown.isEmpty()) item { Text("No exercises match.", Modifier.padding(20.dp)) }
                items(shown, key = { it.id }) { ex ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenExercise(ex.id) }.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(exerciseSubtitle(ex), style = MaterialTheme.typography.labelMedium)
                        }
                        if (ex.isCustom) InfoChip("Custom")
                    }
                    SectionDivider()
                }
            }
            PrimaryButton("Create exercise", onClick = onCreate, modifier = Modifier.padding(20.dp))
        }
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun LibraryPreview() {
    AutoFitTheme {
        LibraryContent(
            LibraryUiState(
                false,
                listOf(
                    MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH)),
                    MasterExercise(2, "Push-Up", "Chest", "Bodyweight", true, emptySet()),
                    MasterExercise(3, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
                )
            ),
            {}, {}
        )
    }
}
