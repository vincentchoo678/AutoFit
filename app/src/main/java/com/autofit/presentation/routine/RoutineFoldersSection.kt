package com.autofit.presentation.routine

import android.content.ClipData
import android.content.ClipDescription
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autofit.domain.routine.DropAction
import com.autofit.domain.routine.RoutineFolder
import com.autofit.domain.routine.RoutineSource
import com.autofit.domain.routine.SavedRoutine
import com.autofit.domain.routine.dropAction
import com.autofit.domain.routine.relativeDateText
import com.autofit.domain.routine.summarizeExercises
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.AppCard
import com.autofit.presentation.common.ui.InfoChip
import com.autofit.presentation.theme.AutoFitTheme
import java.time.ZoneId

/** The drag payload is tagged with this label so only our own routine drags are accepted. */
private const val ROUTINE_DRAG_LABEL = "autofit-routine"

/**
 * What the section knows about a drag in progress. [draggedRoutineId] is set when a card is picked up (the card shows a
 * lifted shadow and "My routines" stays visible even when empty); any target's onEnded clears it.
 */
@Stable
private class DragState {
    var draggedRoutineId: Long? by mutableStateOf(null)
    val dragging: Boolean get() = draggedRoutineId != null
}

/**
 * "Your routines" (Strong-style): a block per folder in position order, then "My routines" for routines in no folder.
 * Stateless: every change goes through [actions]. Collapsing a folder is stored with the folder (table), collapsing
 * "My routines" is stored in settings, so both survive a restart. A routine card can be long-pressed and dragged onto a
 * folder block or "My routines" (drag and drop inside the app; the drag data is only the routine id).
 */
@Composable
fun YourRoutinesSection(
    state: RoutineUiState,
    zone: ZoneId,
    actions: RoutineTabActions,
    nowMillis: Long = System.currentTimeMillis()
) {
    val drag = remember { DragState() }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Your routines", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = actions.onNewFolder) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = "New folder")
            }
        }
        state.folders.forEach { folder ->
            Box(Modifier.padding(top = BLOCK_GAP)) {
                FolderBlock(folder, state.routinesIn(folder.id), state, zone, nowMillis, actions, drag)
            }
        }
        val unfiled = state.unfiledRoutines
        // Hidden when empty and a folder exists (everything is filed) - except while a card is being dragged, so a
        // routine can always be dragged out of a folder. The block stays in the tree at zero height instead of being
        // removed: a drop target attached after the drag started would not be offered the drag.
        val visible = unfiled.isNotEmpty() || state.folders.isEmpty() || drag.dragging
        Box(if (visible) Modifier.padding(top = BLOCK_GAP) else Modifier.height(0.dp).clipToBounds()) {
            MyRoutinesBlock(unfiled, state, zone, nowMillis, actions, drag)
        }
    }
}

private val BLOCK_GAP = 12.dp

@Composable
private fun FolderBlock(
    folder: RoutineFolder,
    routines: List<SavedRoutine>,
    state: RoutineUiState,
    zone: ZoneId,
    nowMillis: Long,
    actions: RoutineTabActions,
    drag: DragState
) {
    // The whole block (header AND cards; a collapsed folder is just its header) is the drop target.
    DropTarget(targetFolderId = folder.id, drag = drag, routines = state.routines, onDrop = actions.onDropRoutine) { hovered ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BlockHeader(
                title = if (hovered) DROP_HERE else "${folder.name} (${routines.size})",
                onToggle = { actions.onToggleFolder(folder.id) }
            ) { FolderMenu(folder, actions) }
            if (!folder.collapsed) {
                if (routines.isEmpty()) {
                    Text("No routines yet. Use Add routine.", style = MaterialTheme.typography.bodyMedium, color = AutoFitTheme.colors.TextBody)
                } else {
                    RoutineCardGrid(routines, state, zone, nowMillis, actions, drag)
                }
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
    actions: RoutineTabActions,
    drag: DragState
) {
    val collapsed = state.myRoutinesCollapsed
    DropTarget(targetFolderId = null, drag = drag, routines = state.routines, onDrop = actions.onDropRoutine) { hovered ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BlockHeader(
                title = if (hovered) DROP_HERE else "My routines (${routines.size})",
                onToggle = actions.onToggleMyRoutines
            ) {
                // No table row, so no "..." menu: a chevron shows the state instead.
                Icon(
                    if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = if (collapsed) "Expand My routines" else "Collapse My routines",
                    modifier = Modifier.padding(12.dp)
                )
            }
            if (!collapsed) RoutineCardGrid(routines, state, zone, nowMillis, actions, drag)
        }
    }
}

private const val DROP_HERE = "Drop to move here"

/**
 * A drop target for routine cards. While a card hovers over it and dropping WOULD move that routine, it gets a
 * [AutoFitTheme] `Done` outline (2 dp) and the caller shows "Drop to move here". Dropping on the routine's own folder
 * does nothing (no highlight, no move). [targetFolderId] null = "My routines".
 */
@Composable
private fun DropTarget(
    targetFolderId: Long?,
    drag: DragState,
    routines: List<SavedRoutine>,
    onDrop: (routineId: Long, targetFolderId: Long?) -> Boolean,
    content: @Composable (hovered: Boolean) -> Unit
) {
    var hovered by remember { mutableStateOf(false) }
    val routinesNow by rememberUpdatedState(routines)
    val onDropNow by rememberUpdatedState(onDrop)
    val haptic = LocalHapticFeedback.current
    val done = AutoFitTheme.colors.Done

    val target = remember(targetFolderId) {
        object : DragAndDropTarget {
            // The clip data is only delivered with the final drop, not while hovering, so the routine being dragged
            // comes from our own state (set when the card was picked up).
            private fun wouldMove(): Boolean {
                val id = drag.draggedRoutineId ?: return false
                val routine = routinesNow.firstOrNull { it.id == id } ?: return false
                return dropAction(routine.folderId, targetFolderId) is DropAction.Move
            }

            override fun onEntered(event: DragAndDropEvent) { hovered = wouldMove() }

            override fun onExited(event: DragAndDropEvent) { hovered = false }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                hovered = false
                val id = event.routineId() ?: return false
                val moved = onDropNow(id, targetFolderId)
                if (moved) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) // a short tick
                return moved
            }

            override fun onEnded(event: DragAndDropEvent) {
                hovered = false
                drag.draggedRoutineId = null
            }
        }
    }
    Box(
        Modifier
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.toAndroidDragEvent().clipDescription?.label == ROUTINE_DRAG_LABEL &&
                        event.mimeTypes().contains(ClipDescription.MIMETYPE_TEXT_PLAIN)
                },
                target = target
            )
            .drawBehind {
                if (hovered) {
                    // Drawn a little outside the block so it does not touch the cards.
                    val out = 6.dp.toPx()
                    drawRoundRect(
                        color = done,
                        topLeft = Offset(-out, -out),
                        size = Size(size.width + 2 * out, size.height + 2 * out),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
    ) { content(hovered) }
}

private fun DragAndDropEvent.routineId(): Long? =
    toAndroidDragEvent().clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.toLongOrNull()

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
    actions: RoutineTabActions,
    drag: DragState
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        routines.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { routine ->
                    Box(Modifier.weight(1f)) {
                        RoutineCard(routine, relativeDateText(state.lastDoneByRoutine[routine.id], nowMillis, zone), actions, drag)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RoutineCard(routine: SavedRoutine, lastDone: String, actions: RoutineTabActions, drag: DragState) {
    val lifted = drag.draggedRoutineId == routine.id
    AppCard(
        onClick = { actions.onOpenRoutine(routine.id) },
        modifier = Modifier
            .fillMaxWidth()
            // Long-press picks the card up (a tap still opens it). The drag data is only the routine id, and
            // flags = 0 keeps it inside this app. The drag preview is the card itself. Not the stock
            // dragAndDropSource: see RoutineDragSource.kt (the card's click handler blocks the stock detector).
            .routineDragSource { _ ->
                drag.draggedRoutineId = routine.id
                DragAndDropTransferData(clipData = ClipData.newPlainText(ROUTINE_DRAG_LABEL, routine.id.toString()))
            }
            .then(if (lifted) Modifier.shadow(10.dp, RoundedCornerShape(16.dp)) else Modifier)
    ) {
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
