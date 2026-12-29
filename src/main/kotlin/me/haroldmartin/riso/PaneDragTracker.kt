package me.haroldmartin.riso

import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity

// Works out which fingers hold a pane. Compose reports a scroll without the finger that caused it, but a scrollable
// scrolls by exactly the distance its finger moved, once for each move, and consumes that move. So each scroll goes to
// the finger whose move it matches, and a finger holds the pane from the first scroll that reaches the pane until its
// drag ends. A drag ends with a fling, even a cancelled one, unless its scrollable is gone or the drag passes to
// another finger on the same scrollable.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneDragTracker {
    private val fingers = PaneFingers()

    // Scrolls that a scrollable sent while Compose was still delivering the finger's move, before it's known whether
    // the move was consumed.
    private val earlyScrolls = mutableListOf<PaneScroll>()
    private var isEventUnderWay = false
    private var isWheelEvent = false

    // Whether a finger holds the pane, or may have been handed a drag that does.
    val isPaneHeld: Boolean get() = fingers.pressed.any { it.isHolding || it.isHeir }

    // Whether a finger is dragging anything vertically, so that a fling is still to come.
    val isDraggingVertically: Boolean get() = fingers.pressed.any { it.isScrolling && it.isHorizontal != true }

    // Whether a finger that moved the pane just lifted and its fling hasn't started.
    val isAwaitingFling: Boolean get() = fingers.lifted.any { it.hasMovedPane }

    val hasPressedPointers: Boolean get() = fingers.pressed.isNotEmpty()

    // Whether onFrame has anything to forget.
    val hasUnsettledFingers: Boolean get() = fingers.lifted.isNotEmpty() || fingers.moves.isNotEmpty()

    // The lookup finds the scrollables that could follow a finger, if it's there.
    fun onInitialPointers(event: PointerEvent, lookup: ScrollableLookup?) {
        isWheelEvent = event.type == PointerEventType.Scroll
        isEventUnderWay = true
        val down = event.changes.filter { it.pressed }
        for (change in down.filterNot { it.id in fingers }) {
            val scrollables = lookup?.scrollablesAt(change.position)
            fingers.press(id = change.id, scrollables = scrollables?.under, beside = scrollables?.beside.orEmpty())
        }
        val deltas = down.associate { it.id to it.positionChangeIgnoreConsumed() }
        fingers.liftAllBut(ids = down.map { it.id }, deltas = deltas)
    }

    fun onFinalPointers(event: PointerEvent, touchSlop: Float) {
        isEventUnderWay = false
        if (!isWheelEvent) {
            for (change in event.changes) {
                val delta = change.positionChangeIgnoreConsumed()
                fingers.move(
                    id = change.id,
                    delta = delta,
                    isConsumed = change.isConsumed,
                    touchSlop = touchSlop,
                )
            }
            earlyScrolls.forEach(fingers::scroll)
        }
        isWheelEvent = false
        earlyScrolls.clear()
    }

    fun onUserScroll(scroll: PaneScroll) {
        when {
            isWheelEvent -> Unit
            isEventUnderWay -> earlyScrolls += scroll
            else -> fingers.scroll(scroll)
        }
    }

    // The drag that ended with this fling, or null if no finger's drag did. The scrollable and axis come from
    // FlingSource, if known.
    fun onFling(
        velocity: Velocity,
        scrollable: DelegatableNode?,
        sourceIsHorizontal: Boolean? = null,
    ): PaneFingers.EndedDrag? = fingers.endDrag(
        velocity = velocity,
        scrollable = scrollable,
        sourceIsHorizontal = sourceIsHorizontal,
    )

    // Forgets what is too old to belong to a scroll or a fling that is still to come.
    fun onFrame() {
        fingers.age()
    }

    fun reset() {
        fingers.clear()
        earlyScrolls.clear()
        isEventUnderWay = false
        isWheelEvent = false
    }
}
