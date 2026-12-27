package me.haroldmartin.riso

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlin.math.abs

// Whether a drag or its fling may still move a scrolling pane. The pane's own scroll state can't tell: a scrollable
// inside the pane that can't scroll further moves the pane without starting a scroll, and only once its own fling ends
// does the pane settle on a page. Goes around the pane's scroll.
@Stable
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneGesture(private val place: () -> PanePlace) : NestedScrollConnection {
    private var isTouched by mutableStateOf(false)
    private var isAwaitingFling by mutableStateOf(false)
    private var flings by mutableIntStateOf(0)

    @Volatile
    private var paneFlings = 0

    private var hasDragged = false
    private var hasMovedPane = false
    private var hasLiftedVerticalTouch = false
    private var hasPendingPointerFinal = false
    private var pendingDragDirection = 0
    private var offsetBeforeScroll: Int? = null
    private var pendingFling: Job? = null
    private var touchScope: CoroutineScope? = null

    // Where the last pane fling left the pane, until something scrolls the pane away from there.
    private var flungTo: PanePlace? = null
    private val pressedPointers = mutableSetOf<PointerId>()
    private val consumedVerticalDirections = mutableMapOf<PointerId, Int>()
    private val draggingPointers = mutableSetOf<PointerId>()
    private val activeFlings = mutableListOf<ActiveFling>()

    val isActive: Boolean get() = isTouched || isAwaitingFling || flings > 0

    // Whether a gesture still owns the pane: a finger is dragging or pulling it, just lifted before its fling started,
    // or that fling is still running.
    val isDragging: Boolean get() = draggingPointers.isNotEmpty() || isAwaitingFling || paneFlings > 0

    // Whether a drag that moved the pane has finished (snapped, stopped, or dropped) and hasn't settled yet.
    val hasCompletedDrag: Boolean get() = hasMovedPane && !isDragging

    // The vertical drag that ran since the last call, if one did.
    fun consume(): Drag? {
        val drag = if (hasDragged) Drag(flungTo = flungTo) else null
        hasDragged = false
        hasMovedPane = false
        flungTo = null
        return drag
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (isTouched && source == NestedScrollSource.UserInput && available.y != 0f) hasDragged = true
        offsetBeforeScroll = place().offset
        return Offset.Zero
    }

    // The pane has taken its share of the scroll by now. The consumed distance can't tell how much that was, because it
    // includes what a scrollable inside the pane took.
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val previousOffset = offsetBeforeScroll
        offsetBeforeScroll = null
        val paneDirection = if (previousOffset != null) previousOffset.compareTo(place().offset) else 0
        val isPaneMoved = paneDirection != 0
        if (isPaneMoved) flungTo = null
        if (source == NestedScrollSource.UserInput) {
            recordUserScroll(paneDirection = paneDirection, unconsumedY = available.y)
        } else if (isPaneMoved) {
            synchronized(activeFlings) {
                val fling = if (paneFlings == 0) activeFlings.lastOrNull { it.isVertical } else null
                if (fling != null) {
                    fling.isPaneFling = true
                    paneFlings++
                }
                if (paneFlings > 0) {
                    hasDragged = true
                    hasMovedPane = true
                }
            }
        }
        return Offset.Zero
    }

    // Finishes normally in onPostFling (even if the caller uses a long-lived coroutine), and falls back to job
    // completion when a scrollable leaves composition mid-fling before onPostFling can run.
    override suspend fun onPreFling(available: Velocity): Velocity {
        val hasVerticalVelocity = available.y != 0f
        val isHorizontal = available.x != 0f && !hasVerticalVelocity
        val isPaneFling = !isHorizontal && isAwaitingFling
        if (isPaneFling) updateAwaitingFling(isAwaiting = false)
        if (!isHorizontal) {
            hasLiftedVerticalTouch = false
            pendingDragDirection = 0
        }
        val isVerticalDragFling = !isHorizontal && hasDragged
        val isVertical = isPaneFling || hasVerticalVelocity || isVerticalDragFling
        val fling = ActiveFling(
            job = currentCoroutineContext().job,
            isVertical = isVertical,
            isPaneFlingInitially = isPaneFling,
        )
        flings++
        synchronized(activeFlings) {
            activeFlings += fling
            if (isPaneFling) paneFlings++
        }
        fling.completionHandle = fling.job.invokeOnCompletion { finishFling(fling) }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val job = currentCoroutineContext().job
        val fling = synchronized(activeFlings) { activeFlings.lastOrNull { it.job === job } }
        // The pane has snapped by now, at the size it has now. It can change size again before it settles.
        if (fling?.isPaneFling == true && draggingPointers.isEmpty()) flungTo = place()
        if (fling != null) finishFling(fling)
        return Velocity.Zero
    }

    suspend fun PointerInputScope.watchTouches() = coroutineScope {
        touchScope = this
        var release: Job? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    val hasDraggingPointer = draggingPointers.isNotEmpty()
                    recordInitialPointers(awaitPointerEvent(PointerEventPass.Initial).changes)
                    if (hasDraggingPointer && draggingPointers.isEmpty()) updateAwaitingFling(isAwaiting = true)
                    if (pressedPointers.isNotEmpty()) {
                        release?.cancel()
                        isTouched = true
                    } else if (isTouched && release?.isActive != true) {
                        // The fling starts only after the finger is up.
                        release = launch {
                            withFrameNanos { }
                            hasLiftedVerticalTouch = false
                            isTouched = false
                        }
                    }
                    recordFinalPointers(awaitPointerEvent(PointerEventPass.Final).changes)
                }
            }
        } finally {
            touchScope = null
            updateAwaitingFling(isAwaiting = false)
            hasLiftedVerticalTouch = false
            hasPendingPointerFinal = false
            pendingDragDirection = 0
            pressedPointers.clear()
            consumedVerticalDirections.clear()
            draggingPointers.clear()
            isTouched = false
        }
    }

    private fun recordUserScroll(paneDirection: Int, unconsumedY: Float) {
        if (paneDirection != 0 && isTouched) hasMovedPane = true
        val direction = when {
            paneDirection != 0 -> paneDirection
            unconsumedY == 0f -> 0
            else -> unconsumedY.compareTo(0f)
        }
        if (direction == 0) return
        if (!hasPendingPointerFinal && consumedVerticalDirections.isNotEmpty()) {
            pendingDragDirection = 0
            val matching = consumedVerticalDirections.filterValues { it == direction }.keys
            draggingPointers += matching.ifEmpty { consumedVerticalDirections.keys }
            updateAwaitingFling(isAwaiting = false)
        } else if (!hasPendingPointerFinal && draggingPointers.isEmpty() && hasLiftedVerticalTouch) {
            updateAwaitingFling(isAwaiting = true)
        } else if (pressedPointers.isNotEmpty()) {
            pendingDragDirection = direction
        }
    }

    private fun recordInitialPointers(changes: List<PointerInputChange>) {
        hasPendingPointerFinal = changes.any { it.pressed && it.position.y != it.previousPosition.y }
        for (change in changes) {
            if (change.pressed) {
                pressedPointers += change.id
            } else if (change.previousPressed) {
                pressedPointers -= change.id
                if (consumedVerticalDirections.remove(change.id) != null) hasLiftedVerticalTouch = true
                draggingPointers -= change.id
            }
        }
    }

    private fun recordFinalPointers(changes: List<PointerInputChange>) {
        hasPendingPointerFinal = false
        val vertical = changes.filter { it.pressed && it.isConsumed && it.position.y != it.previousPosition.y }
        val dominant = vertical.filter { change ->
            abs(change.position.y - change.previousPosition.y) >= abs(change.position.x - change.previousPosition.x)
        }
        val isFallback = dominant.isEmpty() && (consumedVerticalDirections.isEmpty() || pendingDragDirection != 0)
        val candidates = if (isFallback) vertical else dominant
        if (candidates.isNotEmpty()) {
            consumedVerticalDirections.clear()
            hasLiftedVerticalTouch = false
            for (change in candidates) {
                consumedVerticalDirections[change.id] = change.position.y.compareTo(change.previousPosition.y)
            }
        }
        val direction = pendingDragDirection
        if (direction != 0 && consumedVerticalDirections.isNotEmpty()) {
            pendingDragDirection = 0
            val matching = consumedVerticalDirections.filterValues { it == direction }.keys
            draggingPointers += matching.ifEmpty { consumedVerticalDirections.keys }
            updateAwaitingFling(isAwaiting = false)
        }
    }

    private fun updateAwaitingFling(isAwaiting: Boolean) {
        pendingFling?.cancel()
        pendingFling = null
        isAwaitingFling = false
        val scope = touchScope
        if (isAwaiting && scope != null) {
            isAwaitingFling = true
            pendingFling = scope.launch {
                // Wait past the frame where the lifted drag starts its fling before giving up on one.
                withFrameNanos { }
                withFrameNanos { }
                isAwaitingFling = false
            }
        }
    }

    private fun finishFling(fling: ActiveFling) {
        val isAlreadyFinished = synchronized(activeFlings) {
            if (fling.isFinished) {
                true
            } else {
                fling.isFinished = true
                activeFlings.remove(fling)
                if (fling.isPaneFling) paneFlings--
                false
            }
        }
        if (isAlreadyFinished) return
        fling.completionHandle?.dispose()
        flings--
    }

    // Where the pane was when the last fling ended. A drag whose scrollable left the composition never flings.
    data class Drag(val flungTo: PanePlace?)

    private class ActiveFling(val job: Job, val isVertical: Boolean, isPaneFlingInitially: Boolean) {
        var isPaneFling = isPaneFlingInitially
        var isFinished = false
        var completionHandle: DisposableHandle? = null
    }
}
