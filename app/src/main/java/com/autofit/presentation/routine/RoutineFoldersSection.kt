package com.autofit.presentation.routine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.domain.routine.RoutineFolder
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import com.autofit.domain.routine.relativeDateText
import com.autofit.domain.routine.summarizeExercises
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.theme.AutoFitTheme
import java.time.ZoneId

/**
 * "Your routines" (Strong-style): a block per folder in position order, then "My routines" for routines in no folder.
 * Stateless: every change goes through [actions]. Collapsing a folder is stored with the folder (table), collapsing
 * "My routines" is stored in settings, so both survive a restart.
 */
@Composable
fun YourRoutinesSection(
    state: RoutineUiState,
    zone: ZoneId,
    actions: RoutineTabActions,
    nowMillis: Long = System.currentTimeMillis()
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Your routines", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = actions.onNewFolder) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = "New folder")
            }
        }
        state.folders.forEach { folder ->
            FolderBlock(folder, state.routinesIn(folder.id), state, zone, nowMillis, actions)
        }
        val unfiled = state.unfiledRoutines
        // Hidden when empty and at least one folder exists (everything is filed).
        if (unfiled.isNotEmpty() || state.folders.isEmpty()) {
            MyRoutinesBlock(unfiled, state, zone, nowMillis, actions)
        }
    }
}

@Composable
private fun FolderBlock(
    folder: RoutineFolder,
    routines: List<SavedRoutine>,
    state: RoutineUiState,
    zone: ZoneId,
    nowMillis: Long,
    actions: RoutineTabActions
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockHeader(
            title = "${folder.name} (${routines.size})",
            onToggle = { actions.onToggleFolder(folder.id) }
        ) { FolderMenu(folder, actions) }
        if (!folder.collapsed) {
            if (routines.isEmpty()) {
                Text("No routines yet. Use Add routine.", style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
            } else {
                RoutineCardGrid(routines, state, zone, nowMillis, actions)
            }
        }
    }
}

@Composable
private fun MyRoutinesBlock(
    routines: List<SavedRoutine>,
    state: RoutineUiState,
    zone: ZoneId,
    nowMillis: Long,
    actions: RoutineTabActions
) {
    val collapsed = state.myRoutinesCollapsed
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockHeader(title = "My routines (${routines.size})", onToggle = actions.onToggleMyRoutines) {
            // No table row, so no "..." menu: a chevron shows the state instead.
            Icon(
                if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                contentDescription = if (collapsed) "Expand My routines" else "Collapse My routines",
                modifier = Modifier.padding(12.dp)
            )
        }
        if (!collapsed) RoutineCardGrid(routines, state, zone, nowMillis, actions)
    }
}

/** Folder icon, "<name> (<n>)" and a trailing slot (the "..." menu); tapping the row toggles collapse. */
@Composable
private fun BlockHeader(title: String, onToggle: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Folder, contentDescription = null, tint = AutoFitTheme.colors.TextSecondary, modifier = Modifier.size(22.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 10.dp)
        )
        trailing()
    }
}

@Composable
private fun FolderMenu(folder: RoutineFolder, actions: RoutineTabActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Folder options") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (folder.collapsed) "Expand folder" else "Collapse folder") },
                onClick = { open = false; actions.onToggleFolder(folder.id) }
            )
            DropdownMenuItem(text = { Text("Add routine") }, onClick = { open = false; actions.onAddRoutineToFolder(folder.id) })
            DropdownMenuItem(text = { Text("Rename") }, onClick = { open = false; actions.onRenameFolder(folder.id) })
            DropdownMenuItem(text = { Text("Delete") }, onClick = { open = false; actions.onDeleteFolder(folder.id) })
        }
    }
}

/** Two cards per row, like the day grid. */
@Composable
private fun RoutineCardGrid(
    routines: List<SavedRoutine>,
    state: RoutineUiState,
    zone: ZoneId,
    nowMillis: Long,
    actions: RoutineTabActions
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        routines.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { routine ->
                    Box(Modifier.weight(1f)) {
                        RoutineCard(routine, relativeDateText(state.lastDoneByRoutine[routine.id], nowMillis, zone), actions)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RoutineCard(routine: SavedRoutine, lastDone: String, actions: RoutineTabActions) {
    AppCard(onClick = { actions.onOpenRoutine(routine.id) }, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                routine.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(top = 4.dp)
            )
            RoutineMenu(routine, routine.isActive, actions, showMove = true)
        }
        val origin = if (routine.source == RoutineSource.AI) "AI" else "Your routine"
        Text("${plural(routine.routine.days.size, "day", "days")} · $origin", style = MaterialTheme.typography.labelMedium)
        routine.routine.days.firstOrNull()?.let { day ->
            Text(
                summarizeExercises(day.exercises.map { it.exerciseName }),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = AutoFitTheme.colors.TextBody,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Filled.Schedule, contentDescription = null, tint = AutoFitTheme.colors.TextSecondary, modifier = Modifier.size(14.dp))
            val text = if (lastDone == "Not done yet") lastDone else "Last done $lastDone"
            Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp))
        }
        if (routine.isActive) InfoChip("Active", Modifier.padding(top = 8.dp))
    }
}
