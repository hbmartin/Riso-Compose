package me.haroldmartin.riso

import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import kotlin.math.abs

// Tracks touch pointers and attributes vertical pane drags without leaking state across gestures, cancelled drags,
// resting fingers, or mouse hovers.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneDragTracker {
    private var nextPressOrder = 0L
    private var dragStartOrder = Long.MAX_VALUE
    private var hasPendingPointerFinal = false
    private var isWheelEvent = false
    private var hasRecentVerticalMove = false
    private var hasLiftedVerticalTouch = false
    private var hasLiftedDragOwner = false
    private var hasLiftedOtherVertical = false
    private var pendingDragDirection = 0

    private val pressedOrder = mutableMapOf<PointerId, Long>()
    private val dragOwners = mutableSetOf<PointerId>()
    private val activeConsumedPointers = mutableSetOf<PointerId>()
    private val consumedVerticalDirections = mutableMapOf<PointerId, Int>()
    private val movedVerticalDirections = mutableMapOf<PointerId, Int>()
    private val dominantVerticalPointers = mutableSetOf<PointerId>()

    var isPaneDragActive: Boolean = false
        private set

    var hasCurrentDragMovedPane: Boolean = false
        private set

    val hasPressedPointers: Boolean get() = pressedOrder.isNotEmpty()

    private val hasOnlyLiftedMovers: Boolean
        get() = consumedVerticalDirections.isEmpty() && movedVerticalDirections.isEmpty() && hasLiftedVerticalTouch

    private val isPostLiftScroll: Boolean
        get() = !isPaneDragActive && !hasPendingPointerFinal && hasOnlyLiftedMovers

    private val isUnrelatedSyncScroll: Boolean
        get() = !isPaneDragActive && !hasRecentVerticalMove

    fun onInitialPointers(event: PointerEvent): InitialOutcome {
        val changes = event.changes
        isWheelEvent = event.type == PointerEventType.Scroll
        val hasVerticalMove = !isWheelEvent && changes.any { it.pressed && it.position.y != it.previousPosition.y }
        hasPendingPointerFinal = hasVerticalMove
        if (hasVerticalMove) hasRecentVerticalMove = true

        val currentPressed = mutableSetOf<PointerId>()
        for (change in changes) {
            if (change.pressed) {
                currentPressed += change.id
                if (change.id !in pressedOrder) pressedOrder[change.id] = ++nextPressOrder
            }
        }

        val lifted = pressedOrder.keys.filter { it !in currentPressed }
        if (lifted.isEmpty()) {
            if (hasVerticalMove) {
                hasLiftedVerticalTouch = false
                hasLiftedDragOwner = false
                hasLiftedOtherVertical = false
            }
        } else {
            recordLiftedPointers(lifted)
        }

        return InitialOutcome(
            isAwaitingFling = finishOrHandOffDrag(),
            hasTransientUpdate = hasVerticalMove || lifted.isNotEmpty(),
        )
    }

    fun onFinalPointers(event: PointerEvent) {
        val hasPendingFinal = hasPendingPointerFinal
        hasPendingPointerFinal = false
        val direction = pendingDragDirection
        pendingDragDirection = 0
        if (isWheelEvent) {
            isWheelEvent = false
            return
        }
        if (hasPendingFinal) recordFinalVerticalChanges(event)
        if (direction != 0 && isPaneDragActive) claimDragOwners(direction)
    }

    // Returns whether the caller should set isAwaitingFling, or null to leave it unchanged.
    fun onUserScroll(paneDirection: Int, unconsumedY: Float): Boolean? {
        val direction = if (paneDirection != 0) paneDirection else unconsumedY.compareTo(0f)
        return when {
            direction == 0 || isWheelEvent -> {
                null
            }

            pressedOrder.isEmpty() || isPostLiftScroll -> {
                true.takeIf { paneDirection != 0 && hasLiftedVerticalTouch }
            }

            isUnrelatedSyncScroll -> {
                null
            }

            else -> {
                isPaneDragActive = true
                if (paneDirection != 0) hasCurrentDragMovedPane = true
                if (hasPendingPointerFinal) {
                    pendingDragDirection = direction
                } else {
                    pendingDragDirection = 0
                    claimDragOwners(direction)
                }
                false
            }
        }
    }

    // Called on a non-horizontal onPreFling. Returns whether an active pane drag that moved the pane handed off into
    // this fling.
    fun onVerticalPreFling(): Boolean {
        val isOwnedOrCancelled = isPaneDragActive && (hasLiftedDragOwner || !hasLiftedOtherVertical)
        val isPaneDragFling = isOwnedOrCancelled && hasCurrentDragMovedPane
        if (isOwnedOrCancelled) clearActiveDrag()
        hasLiftedVerticalTouch = false
        hasLiftedDragOwner = false
        hasLiftedOtherVertical = false
        pendingDragDirection = 0
        return isPaneDragFling
    }

    fun clearTransientState() {
        hasRecentVerticalMove = false
        hasLiftedVerticalTouch = false
        hasLiftedDragOwner = false
        hasLiftedOtherVertical = false
        consumedVerticalDirections.clear()
        movedVerticalDirections.clear()
        dominantVerticalPointers.clear()
    }

    fun reset() {
        clearActiveDrag()
        clearTransientState()
        hasPendingPointerFinal = false
        isWheelEvent = false
        pendingDragDirection = 0
        pressedOrder.clear()
        activeConsumedPointers.clear()
    }

    private fun recordFinalVerticalChanges(event: PointerEvent) {
        consumedVerticalDirections.clear()
        movedVerticalDirections.clear()
        dominantVerticalPointers.clear()
        for (change in event.changes) {
            if (!change.pressed || change.position.y == change.previousPosition.y) continue
            val deltaY = change.position.y - change.previousPosition.y
            val deltaX = change.position.x - change.previousPosition.x
            val sign = change.position.y.compareTo(change.previousPosition.y)
            movedVerticalDirections[change.id] = sign
            if (change.isConsumed) {
                consumedVerticalDirections[change.id] = sign
                activeConsumedPointers += change.id
            }
            if (abs(deltaY) >= abs(deltaX)) dominantVerticalPointers += change.id
        }
    }

    private fun recordLiftedPointers(lifted: List<PointerId>) {
        for (id in lifted) {
            pressedOrder.remove(id)
            val isOwner = dragOwners.remove(id)
            val isConsumed = activeConsumedPointers.remove(id)
            val isRecentConsumed = consumedVerticalDirections.remove(id) != null
            val isRecentMoved = movedVerticalDirections.remove(id) != null
            dominantVerticalPointers.remove(id)
            if (isRecentConsumed || isRecentMoved) hasLiftedVerticalTouch = true
            if (isOwner) {
                hasLiftedDragOwner = true
            } else if (isConsumed || isRecentConsumed) {
                hasLiftedOtherVertical = true
            }
        }
    }

    private fun finishOrHandOffDrag(): Boolean {
        val hasMovedPane = hasCurrentDragMovedPane
        return when {
            !isPaneDragActive -> {
                false
            }

            pressedOrder.isEmpty() -> {
                clearActiveDrag()
                hasMovedPane
            }

            !hasLiftedDragOwner || dragOwners.isNotEmpty() -> {
                false
            }

            else -> {
                // Compose can only hand a drag off to a pointer pressed after the drag started.
                val handoffPointers = pressedOrder.filterValues { it > dragStartOrder }.keys
                if (handoffPointers.isEmpty()) {
                    clearActiveDrag()
                    hasMovedPane
                } else {
                    dragOwners += handoffPointers
                    dragStartOrder = handoffPointers.mapNotNull { pressedOrder[it] }.minOrNull() ?: dragStartOrder
                    false
                }
            }
        }
    }

    private fun claimDragOwners(direction: Int) {
        val consumedMatching = consumedVerticalDirections.filterValues { it == direction }.keys
        val matching = consumedMatching.ifEmpty { movedVerticalDirections.filterValues { it == direction }.keys }
        val owners = if (matching.size <= 1) {
            matching
        } else {
            matching.filterTo(mutableSetOf()) { it in dominantVerticalPointers }.ifEmpty { matching }
        }
        for (id in owners) {
            dragOwners += id
            val order = pressedOrder[id]
            if (order != null && order < dragStartOrder) dragStartOrder = order
        }
    }

    private fun clearActiveDrag() {
        isPaneDragActive = false
        hasCurrentDragMovedPane = false
        dragStartOrder = Long.MAX_VALUE
        dragOwners.clear()
    }

    data class InitialOutcome(val isAwaitingFling: Boolean, val hasTransientUpdate: Boolean)
}
