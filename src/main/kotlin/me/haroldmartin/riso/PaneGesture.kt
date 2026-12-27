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
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

// Whether a drag or its fling may still move a scrolling pane. The pane's own scroll state can't tell: a scrollable
// inside the pane that can't scroll further moves the pane without starting a scroll, and only once its own fling ends
// does the pane settle on a page. Goes around the pane's scroll.
@Stable
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class PaneGesture(private val place: () -> PanePlace, private val isSnapping: () -> Boolean) :
    NestedScrollConnection {
    private var isTouched by mutableStateOf(false)
    private var isAwaitingFling by mutableStateOf(false)
    private var flings by mutableIntStateOf(0)

    @Volatile
    private var paneFlings = 0

    @Volatile
    private var isFlingMovingPane = false

    private var hasDragged = false
    private var hasMovedPane = false
    private var offsetBeforeScroll: Int? = null
    private var pendingFling: Job? = null
    private var pendingFlingMotion: Job? = null
    private var transientClear: Job? = null
    private var touchScope: CoroutineScope? = null

    // Where the last pane fling left the pane, until something scrolls the pane away from there.
    private var flungTo: PanePlace? = null
    private val tracker = PaneDragTracker()
    private val activeFlings = mutableListOf<ActiveFling>()

    private val isSnappingFlingRunning: Boolean
        get() = isSnapping() && (paneFlings > 0 || isFlingMovingPane)

    val isActive: Boolean get() = isTouched || isAwaitingFling || flings > 0

    // Whether a gesture still owns the pane: a finger is dragging or pulling it, just lifted before its fling started,
    // or a snapping pane's fling is still running. On a non-snapping pane, page moves interrupt a running glide.
    val isDragging: Boolean
        get() = tracker.isPaneDragActive || isAwaitingFling || isSnappingFlingRunning

    // Whether a drag that moved the pane has finished leaving the pane where it will stay and hasn't settled yet.
    val hasCompletedDrag: Boolean
        get() = hasMovedPane && !isDragging && (!isSnapping() || flungTo != null || place().isSnapped)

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
            if (isPaneMoved && isTouched) hasMovedPane = true
            val isAwaiting = tracker.onUserScroll(paneDirection = paneDirection, unconsumedY = available.y)
            if (isAwaiting != null) updateAwaitingFling(isAwaiting = isAwaiting)
        } else if (isPaneMoved) {
            recordFlingPaneScroll()
        }
        return Offset.Zero
    }

    // Finishes normally in onPostFling (even if the caller uses a long-lived coroutine), and falls back to job
    // completion when a scrollable leaves composition mid-fling before onPostFling can run.
    override suspend fun onPreFling(available: Velocity): Velocity {
        val hasVerticalVelocity = available.y != 0f
        val isHorizontal = available.x != 0f && !hasVerticalVelocity
        val isActivePaneDragFling = if (isHorizontal) false else tracker.onVerticalPreFling()
        val isPaneFling = !isHorizontal && (isAwaitingFling || isActivePaneDragFling)
        if (isPaneFling) updateAwaitingFling(isAwaiting = false)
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
        val isAmbiguousPaneFling = fling?.isVertical == true && isFlingMovingPane
        val isPaneFlingDone = fling?.isPaneFling == true || isAmbiguousPaneFling
        // The pane has snapped by now, at the size it has now. It can change size again before it settles.
        if (isPaneFlingDone && !tracker.isPaneDragActive && hasDragged) flungTo = place()
        if (isPaneFlingDone && isFlingMovingPane) {
            pendingFlingMotion?.cancel()
            pendingFlingMotion = null
            isFlingMovingPane = false
        }
        if (fling != null) finishFling(fling)
        return Velocity.Zero
    }

    suspend fun PointerInputScope.watchTouches() = coroutineScope {
        touchScope = this
        var release: Job? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    val outcome = tracker.onInitialPointers(awaitPointerEvent(PointerEventPass.Initial))
                    applyInitialOutcome(outcome)
                    release = updateTouchRelease(release)
                    tracker.onFinalPointers(awaitPointerEvent(PointerEventPass.Final))
                }
            }
        } finally {
            touchScope = null
            transientClear?.cancel()
            transientClear = null
            pendingFlingMotion?.cancel()
            pendingFlingMotion = null
            isFlingMovingPane = false
            updateAwaitingFling(isAwaiting = false)
            tracker.reset()
            isTouched = false
        }
    }

    private fun applyInitialOutcome(outcome: PaneDragTracker.InitialOutcome) {
        if (outcome.isAwaitingFling) updateAwaitingFling(isAwaiting = true)
        if (outcome.hasTransientUpdate) {
            transientClear?.cancel()
            val scope = touchScope ?: return
            transientClear = scope.launch {
                withFrameNanos { }
                withFrameNanos { }
                tracker.clearTransientState()
            }
        }
    }

    private fun CoroutineScope.updateTouchRelease(release: Job?): Job? = when {
        tracker.hasPressedPointers -> {
            release?.cancel()
            isTouched = true
            null
        }

        isTouched && release?.isActive != true -> {
            // The fling starts only after the finger is up.
            launch {
                withFrameNanos { }
                isTouched = false
            }
        }

        else -> {
            release
        }
    }

    private fun recordFlingPaneScroll() {
        val isAmbiguous = synchronized(activeFlings) {
            if (paneFlings == 0) {
                val verticalFlings = activeFlings.filter { it.isVertical }
                if (verticalFlings.size == 1) {
                    val fling = verticalFlings.firstOrNull()
                    if (fling != null) {
                        fling.isPaneFling = true
                        paneFlings++
                    }
                } else if (verticalFlings.size > 1) {
                    isFlingMovingPane = true
                }
            }
            if (paneFlings > 0 || isFlingMovingPane) {
                hasDragged = true
                hasMovedPane = true
            }
            isFlingMovingPane
        }
        if (isAmbiguous) {
            pendingFlingMotion?.cancel()
            val scope = touchScope ?: return
            pendingFlingMotion = scope.launch {
                withFrameNanos { }
                withFrameNanos { }
                isFlingMovingPane = false
            }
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
        var isAlreadyFinished = false
        var hasNoRemainingVerticalFlings = false
        synchronized(activeFlings) {
            if (fling.isFinished) {
                isAlreadyFinished = true
            } else {
                fling.isFinished = true
                activeFlings.remove(fling)
                if (fling.isPaneFling) paneFlings--
                hasNoRemainingVerticalFlings = isFlingMovingPane && activeFlings.none { it.isVertical }
            }
        }
        if (isAlreadyFinished) return
        if (hasNoRemainingVerticalFlings) {
            pendingFlingMotion?.cancel()
            pendingFlingMotion = null
            isFlingMovingPane = false
        }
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
