package com.autofit.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.tooling.preview.Preview
import com.autofit.presentation.theme.AutoFitColors
import com.autofit.presentation.theme.AutoFitTheme
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.autofit.domain.workout.dragTargetIndex
import kotlin.math.roundToInt

private val ROW_HEIGHT = 48.dp
private val ROW_GAP = 4.dp
private val LIST_PADDING = 8.dp

/** Shared between [HoldToReorderHost] and the headers that can start a drag. */
@Stable
class HoldReorderState {
    /** Index of the held item, or -1 when nothing is held. */
    var dragIndex by mutableIntStateOf(-1)
        internal set

    /** Finger Y inside the host. */
    var fingerY by mutableFloatStateOf(0f)
        internal set

    val isDragging: Boolean get() = dragIndex >= 0

    internal val headerBounds = mutableMapOf<Int, Rect>()
}

/**
 * Marks a header (e.g. an exercise name row) as the long-press target for item [index].
 * Only touches that start inside a marked header can pick the item up, so text fields,
 * scrolling and set-row swipes are never affected.
 */
@Composable
fun Modifier.reorderHeader(state: HoldReorderState, index: Int): Modifier {
    DisposableEffect(state, index) { onDispose { state.headerBounds.remove(index) } }
    return this.onGloballyPositioned { state.headerBounds[index] = it.boundsInRoot() }
}

/**
 * "Home screen" reordering. Long-press a header registered with [reorderHeader]: a haptic tick fires,
 * the content is covered by a compact list (one equal-height row per item), the held row lifts and
 * follows the finger, and the other rows slide aside as it crosses their midpoints. [onMove] is
 * called ONCE, on release; [onDropped] then lets the caller scroll the moved item into view.
 *
 * The gesture is handled here, on a node that stays composed while [content] is covered, so
 * collapsing the cards never cancels the drag.
 */
@Composable
fun <T> HoldToReorderHost(
    items: List<T>,
    enabled: Boolean,
    title: (T) -> String,
    detail: (T) -> String,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    onDropped: (to: Int) -> Unit = {},
    content: @Composable (HoldReorderState) -> Unit
) {
    val state = remember { HoldReorderState() }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowPx = with(density) { ROW_HEIGHT.toPx() }
    val slotPx = rowPx + with(density) { ROW_GAP.toPx() }
    val padPx = with(density) { LIST_PADDING.toPx() }

    var hostRoot by remember { mutableStateOf(Offset.Zero) }
    val currentItems by rememberUpdatedState(items)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDropped by rememberUpdatedState(onDropped)

    Box(
        modifier
            .onGloballyPositioned { hostRoot = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Initial pass: see the touch before children, without consuming it.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!currentEnabled) return@awaitEachGesture
                    val rootPos = down.position + hostRoot
                    val index = state.headerBounds.entries.firstOrNull { it.value.contains(rootPos) }?.key
                        ?: return@awaitEachGesture
                    // Null if the finger moved (scroll/swipe) or lifted before the long-press timeout.
                    val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    val count = currentItems.size
                    if (index !in 0 until count) return@awaitEachGesture

                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.fingerY = press.position.y
                    state.dragIndex = index
                    var to = index
                    var finished = false
                    try {
                        finished = drag(press.id) { change ->
                            change.consume()
                            state.fingerY = change.position.y
                            to = dragTargetIndex(index, state.fingerY - rowPx / 2 - (padPx + index * slotPx), slotPx, count)
                        }
                    } finally {
                        // Also runs on cancellation (screen left, gesture stolen): reset without moving.
                        state.dragIndex = -1
                    }
                    if (finished) {
                        if (to != index) currentOnMove(index, to)
                        currentOnDropped(to)
                    }
                }
            }
    ) {
        content(state)

        AnimatedVisibility(visible = state.isDragging, enter = fadeIn(), exit = ExitTransition.None) {
            val from = state.dragIndex
            val target = if (from in items.indices) {
                dragTargetIndex(from, state.fingerY - rowPx / 2 - (padPx + from * slotPx), slotPx, items.size)
            } else {
                from
            }
            Box(Modifier.fillMaxSize().background(AutoFitColors.Surface)) {
                items.forEachIndexed { i, item ->
                    val held = i == from
                    // Rows between the origin and the target slot slide one slot the other way.
                    val shift = when {
                        held -> 0
                        from < target && i in (from + 1)..target -> -1
                        from > target && i in target until from -> 1
                        else -> 0
                    }
                    val restingY by animateFloatAsState(padPx + (i + shift) * slotPx, label = "rowY")
                    val y = if (held) state.fingerY - rowPx / 2 else restingY
                    ReorderRow(
                        title = title(item),
                        detail = detail(item),
                        held = held,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .offset { IntOffset(0, y.roundToInt()) }
                            .zIndex(if (held) 1f else 0f)
                            .graphicsLayer {
                                val scale = if (held) 1.03f else 1f
                                scaleX = scale
                                scaleY = scale
                            }
                    )
                }
            }
        }
    }
}

/** One row of the reorder list: 14 dp card; the lifted one is Fill with a 4 dp shadow, the others stay white. */
@Composable
internal fun ReorderRow(title: String, detail: String, held: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .then(if (held) Modifier.shadow(4.dp, shape) else Modifier.border(1.dp, AutoFitColors.Divider, shape))
            .background(if (held) AutoFitColors.Fill else AutoFitColors.Surface, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(Icons.Filled.DragHandle, contentDescription = null, tint = AutoFitColors.TextSecondary)
        Spacer(Modifier.size(12.dp))
        Text(
            title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            style = MaterialTheme.typography.titleSmall
        )
        Text(detail, style = MaterialTheme.typography.labelMedium)
    }
}

@Preview(showBackground = true, heightDp = 260)
@Composable
private fun ReorderModePreview() {
    AutoFitTheme {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
            ReorderRow("Barbell Bench Press", "4 sets", held = false)
            ReorderRow("Overhead Press", "3 sets", held = true)
            ReorderRow("Triceps Pushdown", "3 sets", held = false)
        }
    }
}
