package com.autofit.presentation.routine

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropSourceModifierNode
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draw.CacheDrawModifierNode
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize

/**
 * A drag source that starts on a LONG PRESS, like `Modifier.dragAndDropSource`, but its press detector accepts a press
 * that a child already consumed. The stock modifier uses `detectTapGestures`, which ignores such a press, and a routine
 * card has its own click handler (tap = open the routine), so with the stock modifier the long press never started a
 * drag (found on the emulator). This one never consumes anything, so tap, the "..." menu and scrolling are untouched.
 * The drag preview is a snapshot of the card, like the stock default.
 */
internal fun Modifier.routineDragSource(transferData: (Offset) -> DragAndDropTransferData?): Modifier =
    this then RoutineDragSourceElement(transferData)

private class RoutineDragSourceElement(
    val transferData: (Offset) -> DragAndDropTransferData?
) : ModifierNodeElement<RoutineDragSourceNode>() {
    override fun create() = RoutineDragSourceNode(transferData)

    override fun update(node: RoutineDragSourceNode) {
        node.transferData = transferData
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "routineDragSource"
    }

    override fun equals(other: Any?): Boolean = other is RoutineDragSourceElement && other.transferData === transferData

    override fun hashCode(): Int = transferData.hashCode()
}

private class RoutineDragSourceNode(
    var transferData: (Offset) -> DragAndDropTransferData?
) : DelegatingNode(), LayoutAwareModifierNode {

    private var size = IntSize.Zero
    private var layer: GraphicsLayer? = null

    // Records the card into a layer while it is drawn, so the drag preview can draw that snapshot.
    init {
        delegate(
            CacheDrawModifierNode { cacheSnapshot(this) }
        )
    }

    private fun cacheSnapshot(scope: CacheDrawScope): DrawResult = with(scope) {
        val recorded = obtainGraphicsLayer().also { layer = it }
        onDrawWithContent {
            recorded.record { this@onDrawWithContent.drawContent() }
            drawLayer(recorded)
        }
    }

    private val dragAndDrop = delegate(
        DragAndDropSourceModifierNode { offset ->
            val data = transferData(offset)
            if (data != null) {
                startDragAndDropTransfer(
                    transferData = data,
                    decorationSize = size.toSize(),
                    drawDragDecoration = { drawSnapshot() }
                )
            }
        }
    )

    private fun DrawScope.drawSnapshot() {
        layer?.let { drawLayer(it) }
    }

    private var input: PointerInputModifierNode? = null

    override fun onAttach() {
        if (dragAndDrop.isRequestDragAndDropTransferRequired) {
            input = delegate(
                SuspendingPointerInputModifierNode {
                    awaitEachGesture {
                        // requireUnconsumed = false: the card's own click handler has consumed this press already.
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val longPress = awaitLongPressOrCancellation(down.id)
                        if (longPress != null) {
                            dragAndDrop.requestDragAndDropTransfer(longPress.position)
                            // The system drag takes over the pointer; wait for the finger to lift or be cancelled.
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                        }
                    }
                }
            )
        }
    }

    override fun onDetach() {
        input?.let { undelegate(it) }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        dragAndDrop.onPlaced(coordinates)
    }

    override fun onRemeasured(size: IntSize) {
        this.size = size
        dragAndDrop.onRemeasured(size)
    }
}
