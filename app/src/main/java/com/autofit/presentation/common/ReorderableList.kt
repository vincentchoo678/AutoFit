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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.positionChange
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
            Box(Modifier.fillMaxSize().background(AutoFitTheme.colors.Surface)) {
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
            .then(if (held) Modifier.shadow(4.dp, shape) else Modifier.border(1.dp, AutoFitTheme.colors.Divider, shape))
            .background(if (held) AutoFitTheme.colors.Fill else AutoFitTheme.colors.Surface, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(Icons.Filled.DragHandle, contentDescription = null, tint = AutoFitTheme.colors.TextSecondary)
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

/**
 * The index a held chip lands on when dragged [dragX] px sideways from slot [from]. [widths] are the chip widths in px,
 * [gap] the space between chips. A chip is passed once the held chip's centre crosses that chip's midpoint.
 * Pure so it can be unit-tested.
 */
fun horizontalDragTarget(from: Int, dragX: Float, widths: List<Float>, gap: Float): Int {
    if (from !in widths.indices) return from
    val starts = FloatArray(widths.size)
    var x = 0f
    widths.forEachIndexed { i, w -> starts[i] = x; x += w + gap }
    val centre = starts[from] + widths[from] / 2f + dragX
    var target = from
    for (i in widths.indices) {
        val mid = starts[i] + widths[i] / 2f
        if (i < from && centre < mid) { target = i; break }
        if (i > from && centre > mid) target = i
    }
    return target
}

/**
 * Horizontal chip row where a long-press picks a chip up and dragging sideways reorders it (haptic tick on
 * pick-up, the chip follows the finger, the others slide aside). [onMove] is called once, on release. A short tap
 * still calls [onSelect], and the row scrolls sideways when nothing is held. Kept separate from the vertical
 * [HoldToReorderHost] on purpose.
 */
@Composable
fun ReorderableChipRow(
    count: Int,
    selectedIndex: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    chip: @Composable (label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val gapPx = with(LocalDensity.current) { CHIP_GAP.toPx() }
    val widths = remember { mutableStateMapOf<Int, Float>() }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val currentCount by rememberUpdatedState(count)
    val currentOnMove by rememberUpdatedState(onMove)
    val widthList = (0 until count).map { widths[it] ?: 0f }
    val target = if (dragIndex >= 0) horizontalDragTarget(dragIndex, dragX, widthList, gapPx) else -1

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(CHIP_GAP)) {
        for (i in 0 until count) {
            val held = i == dragIndex
            // Chips between the origin and the target slot slide one slot the other way.
            val heldSlot = (widths[dragIndex] ?: 0f) + gapPx
            val shiftPx = when {
                dragIndex < 0 || held -> 0f
                dragIndex < target && i in (dragIndex + 1)..target -> -heldSlot
                dragIndex > target && i in target until dragIndex -> heldSlot
                else -> 0f
            }
            val animatedShift by animateFloatAsState(shiftPx, label = "chipShift")
            chip(
                label(i),
                i == selectedIndex,
                { onSelect(i) },
                Modifier
                    .zIndex(if (held) 1f else 0f)
                    .graphicsLayer {
                        translationX = if (held) dragX else animatedShift
                        val scale = if (held) 1.06f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .onSizeChanged { widths[i] = it.width.toFloat() }
                    .pointerInput(i) {
                        awaitEachGesture {
                            // Initial pass: watch without consuming, so a plain tap still reaches the chip's click.
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            // Null if the finger moved (row scroll) or lifted before the long-press timeout.
                            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            if (i !in 0 until currentCount) return@awaitEachGesture
                            press.consume() // no click on release after a long-press
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            dragX = 0f
                            dragIndex = i
                            var finished = false
                            try {
                                finished = drag(press.id) { change ->
                                    change.consume()
                                    dragX += change.positionChange().x
                                }
                            } finally {
                                // Also runs on cancellation: reset without moving.
                                val list = (0 until currentCount).map { widths[it] ?: 0f }
                                val to = if (finished) horizontalDragTarget(i, dragX, list, gapPx) else i
                                dragIndex = -1
                                dragX = 0f
                                if (finished && to != i) currentOnMove(i, to)
                            }
                        }
                    }
            )
        }
    }
}

private val CHIP_GAP = 8.dp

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
