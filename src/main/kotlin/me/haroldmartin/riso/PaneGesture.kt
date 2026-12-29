package me.haroldmartin.riso

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlin.math.abs

// Whether a drag or its fling may still move a scrolling pane. The pane's own scroll state can't tell: a scrollable
// inside the pane that can't scroll further moves the pane without starting a scroll, and only once its own fling ends
// does the pane settle on a page. Goes around the pane's scroll, and listScrolls inside it.
@Stable
@Suppress("AvoidVarsExceptWithDelegate")
internal class PaneGesture(private val place: () -> PanePlace, private val isSnapping: () -> Boolean) :
    NestedScrollConnection {
    private var isTouched by mutableStateOf(false)
    private var isAwaitingFling by mutableStateOf(false)
    private var hasDragged = false
    private var hasMovedPane = false
    private var offsetBeforeScroll: Int? = null
    private var scrollDelta = Offset.Zero
    private var scrollSource: DelegatableNode? = null

    // What a scroll by a list in the pane left for the pane, or null if the pane scrolls by itself.
    private var listLeftover: Float? = null

    // The fling behind a list's scroll, if it's known.
    private var listGlide: PaneFlings.Fling? = null

    // Where the last pane fling left the pane, until something scrolls the pane away from there.
    private var flungTo: PanePlace? = null
    private var touchScope: CoroutineScope? = null
    private var frames: Job? = null
    private val tracker = PaneDragTracker()
    private val flings = PaneFlings()

    // Set while the pane is there.
    var scrollables: ScrollableLookup? = null

    val isActive: Boolean get() = isTouched || isAwaitingFling || flings.isRunning

    // Whether a gesture still owns the pane: a finger is dragging or pulling it, just lifted before its fling started,
    // or a snapping pane's fling is still running. On a non-snapping pane, page moves interrupt a running glide.
    val isDragging: Boolean
        get() {
            val isFlingHolding = isSnapping() && flings.isMovingPane
            return tracker.isPaneHeld || isAwaitingFling || isFlingHolding
        }

    // Every vertical drag ends with a fling, and every fling of a snapping pane or of a list in it ends on a page.
    private val isSnapToCome: Boolean get() = tracker.isDraggingVertically || flings.isVerticalRunning

    // Whether a drag that moved the pane has finished leaving the pane where it will stay and hasn't settled yet.
    val hasCompletedDrag: Boolean
        get() {
            val isStaying = !isSnapping() || flungTo != null || !isSnapToCome || place().isSnapped
            return hasMovedPane && !isDragging && isStaying
        }

    // Sees the scrolls and flings of the lists in the pane before the pane gets what they leave.
    val listScrolls = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            listGlide = if (source == NestedScrollSource.UserInput) null else flings.onListScroll()
            listLeftover = if (listGlide?.isCutOff == true) 0f else available.y
            return if (listGlide?.isCutOff == true) available else Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            flings.startGlide(currentCoroutineContext().job)
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val glide = flings.endGlide(currentCoroutineContext().job)
            return if (glide?.isCutOff == true) available else Velocity.Zero
        }
    }

    // The vertical drag that ran since the last call, if one did.
    fun consume(): Drag? {
        val drag = if (hasDragged) Drag(flungTo = flungTo) else null
        hasDragged = false
        hasMovedPane = false
        flungTo = null
        return drag
    }

    // Keeps the pane where a page move just put it. A pane can't stop the glide of a list inside it, so what the list
    // leaves for the pane from now on gets lost.
    fun endGlides() {
        flings.cutOff()
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (isTouched && source == NestedScrollSource.UserInput && available.y != 0f) hasDragged = true
        offsetBeforeScroll = place().offset
        scrollDelta = available
        scrollSource = if (source == NestedScrollSource.UserInput) currentScrollSource() else null
        listLeftover = null
        listGlide = null
        return Offset.Zero
    }

    // The pane has taken its share of the scroll by now. The consumed distance can't tell how much that was, because it
    // includes what a scrollable inside the pane took.
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val isPaneMoved = offsetBeforeScroll.let { it != null && it != place().offset }
        val sourceNode = scrollSource
        offsetBeforeScroll = null
        scrollSource = null
        if (isPaneMoved) flungTo = null
        if (source == NestedScrollSource.UserInput) {
            if (isPaneMoved && isTouched) hasMovedPane = true
            val scroll = PaneScroll(
                delta = scrollDelta,
                isReachingPane = abs(listLeftover ?: scrollDelta.y) > SCROLL_TOLERANCE,
                isPaneMoved = isPaneMoved,
                isDirect = listLeftover == null,
                source = sourceNode,
            )
            tracker.onUserScroll(scroll)
            followFrames()
        } else if (isPaneMoved && flings.onPaneMoved(listGlide)) {
            hasDragged = true
            hasMovedPane = true
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val flingSource = currentCoroutineContext()[FlingSource]
        val drag = tracker.onFling(
            velocity = available,
            scrollable = flingSource?.scrollable,
            sourceIsHorizontal = flingSource?.isHorizontal,
        )
        val isHorizontal = drag?.isHorizontal ?: (available.x != 0f && available.y == 0f)
        val isPaneFling = drag?.hasMovedPane == true
        val isVertical = isPaneFling || available.y != 0f || hasDragged
        flings.start(
            job = currentCoroutineContext().job,
            isVertical = isVertical && !isHorizontal,
            hasMovedPane = isPaneFling && !isHorizontal,
        )
        followFrames()
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val hasFlungPane = flings.end(currentCoroutineContext().job)
        // The pane has snapped by now, at the size it has now. It can change size again before it settles.
        if (hasFlungPane && !tracker.isPaneHeld && hasDragged) flungTo = place()
        return Velocity.Zero
    }

    suspend fun PointerInputScope.watchTouches() = coroutineScope {
        touchScope = this
        var release: Job? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    tracker.onInitialPointers(awaitPointerEvent(PointerEventPass.Initial), lookup = scrollables)
                    release = updateTouchRelease(release)
                    tracker.onFinalPointers(
                        event = awaitPointerEvent(PointerEventPass.Final),
                        touchSlop = viewConfiguration.touchSlop,
                    )
                    followFrames()
                }
            }
        } finally {
            touchScope = null
            frames?.cancel()
            tracker.reset()
            isAwaitingFling = false
            isTouched = false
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

    // Counts frames for as long as something waits for a scroll or a fling that may never come.
    private fun followFrames() {
        val scope = touchScope ?: return
        isAwaitingFling = tracker.isAwaitingFling
        if (frames?.isActive == true || !tracker.hasUnsettledFingers) return
        frames = scope.launch {
            while (tracker.hasUnsettledFingers) {
                withFrameNanos { }
                tracker.onFrame()
                isAwaitingFling = tracker.isAwaitingFling
            }
        }
    }

    // Where the pane was when the last fling ended. A drag whose scrollable left the composition never flings.
    data class Drag(val flungTo: PanePlace?)
}
