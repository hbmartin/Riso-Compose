@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.sign

private const val HALF_PAGE = 0.5f

// How many times touch slop a finger has to come back after a pull that had no page, before it turns one the other way.
internal const val TURNAROUND_SLOPS = 2f

// How long a finger rests before it lifts without speed, as in Compose's own drags.
private const val REST_MILLIS = 40L

// What a vertical page swipe checks and moves: either a RisoPagedColumn or a ScrollState container.
internal interface SwipeTarget {
    // The nested scroll parents that get a pull with no page, or null to leave it to other gestures.
    val parents: NestedScrollDispatcher? get() = null

    // Whether dragging with a mouse button down swipes, like a finger does.
    val isMouseSwiping: Boolean get() = true

    fun canSwipe(delta: Float): Boolean

    fun onDragOffset(offset: Float) {}

    fun turnPage(isForward: Boolean)
}

// Waits for a vertical drag, so a row's own horizontal swipe keeps working: whichever direction passes the touch slop
// first takes the gesture.
internal fun Modifier.pageSwipe(mode: RisoPageSwipeMode, state: RisoPagedListState): Modifier {
    if (mode == RisoPageSwipeMode.PassThrough) return this
    return pointerInput(mode, state) {
        val target = ListSwipeTarget(state)
        val flingThreshold = PAGE_FLING_VELOCITY.toPx()
        awaitEachGesture { handlePageSwipe(mode = mode, target = target, flingThreshold = flingThreshold) }
    }
}

// Keeps the page still during a vertical swipe and turns one page on release.
internal fun Modifier.onReleaseSwipe(target: SwipeTarget): Modifier = pointerInput(target) {
    val flingThreshold = PAGE_FLING_VELOCITY.toPx()
    awaitEachGesture {
        handlePageSwipe(mode = RisoPageSwipeMode.OnRelease, target = target, flingThreshold = flingThreshold)
    }
}

private suspend fun AwaitPointerEventScope.handlePageSwipe(
    mode: RisoPageSwipeMode,
    target: SwipeTarget,
    flingThreshold: Float,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (down.type == PointerType.Mouse && !target.isMouseSwiping) return
    val parents = target.parents?.let { ParentDrag(target = target, parents = it) }
    val drag = PageDrag(downTimeMillis = down.uptimeMillis, viewport = size.height, parents = parents)
    val start = awaitSwipeStart(down = down, target = target, drag = drag) ?: return
    if (parents != null && drag.isParentDrag) {
        dragParents(start = start.id, target = target, drag = drag, parents = parents)
    } else {
        dragPage(start = start.id, mode = mode, target = target, drag = drag, flingThreshold = flingThreshold)
    }
}

private suspend fun AwaitPointerEventScope.dragPage(
    start: PointerId,
    mode: RisoPageSwipeMode,
    target: SwipeTarget,
    drag: PageDrag,
    flingThreshold: Float,
) {
    val isFollowing = mode == RisoPageSwipeMode.FollowFinger
    try {
        if (isFollowing) target.onDragOffset(drag.offset)
        val isComplete = verticalDrag(start) { change ->
            drag.consume(change = change, delta = change.positionChange().y)
            if (isFollowing) target.onDragOffset(if (target.canSwipe(drag.offset)) drag.offset else 0f)
        }
        // Moving the finger back to where it set off or turned around takes the swipe back.
        val swipeDelta = if (isFollowing) drag.offset else drag.travel
        val upMillis = currentEvent.changes.maxOfOrNull { it.uptimeMillis } ?: 0L
        val isTurn = drag.isSwipe(viewConfiguration.touchSlop) &&
            (!isFollowing || drag.crossedPage(upMillis = upMillis, flingThreshold = flingThreshold))
        if (isComplete && isTurn && target.canSwipe(swipeDelta)) target.turnPage(isForward = swipeDelta < 0f)
    } finally {
        if (isFollowing) target.onDragOffset(0f)
    }
}

// A parent that takes a pull gets the rest of the gesture too, except for travel toward a page after a turnaround.
@Suppress("AvoidVarsExceptWithDelegate")
private suspend fun AwaitPointerEventScope.dragParents(
    start: PointerId,
    target: SwipeTarget,
    drag: PageDrag,
    parents: ParentDrag,
) {
    var velocity = 0f
    try {
        val isComplete = verticalDrag(start) { change ->
            val delta = change.positionChange().y
            drag.consume(change = change, delta = delta)
            parents.drag(delta)
        }
        val isPastSlop = abs(parents.travel) >= viewConfiguration.touchSlop * TURNAROUND_SLOPS
        val isTurn = isPastSlop && target.canSwipe(parents.travel)
        when {
            isComplete && isTurn -> target.turnPage(isForward = parents.travel < 0f)

            isComplete && parents.travel == 0f -> velocity = parentReleaseVelocity(
                target = target,
                drag = drag,
                parents = parents,
            )
        }
    } finally {
        parents.release(velocity)
    }
}

private fun AwaitPointerEventScope.parentReleaseVelocity(
    target: SwipeTarget,
    drag: PageDrag,
    parents: ParentDrag,
): Float {
    val upMillis = currentEvent.changes.maxOfOrNull { it.uptimeMillis } ?: 0L
    val fling = drag.velocity(upMillis = upMillis, maximum = viewConfiguration.maximumFlingVelocity)
    // Once the parent is back where it started, don't fling it past a direction this container owns.
    return if (!parents.isDisplaced && target.canSwipe(fling)) 0f else fling
}

// Waits for vertical travel in a direction that has a page, or that a parent takes. Once any other pull passes touch
// slop, it resets at the farthest blocked position, so turning around starts from there without losing sub-slop travel
// or distorting velocity. A shorter pull may be a tap that wobbles, so it counts against the travel.
@Suppress("AvoidVarsExceptWithDelegate")
private suspend fun AwaitPointerEventScope.awaitSwipeStart(
    down: PointerInputChange,
    target: SwipeTarget,
    drag: PageDrag,
): PointerInputChange? {
    val touchSlop = viewConfiguration.touchSlop
    var pointer = down.id.takeIf { id -> currentEvent.changes.any { it.id == id && it.pressed } }
    var started: PointerInputChange? = null
    while (pointer != null && started == null) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == pointer }
        pointer = nextSwipePointer(event = event, change = change, drag = drag)
        if (change != null && pointer == change.id) {
            started = checkSwipeMove(change = change, touchSlop = touchSlop, target = target, drag = drag)
            if (started == null && change.isConsumed) pointer = null
        }
    }
    return started
}

private fun nextSwipePointer(event: PointerEvent, change: PointerInputChange?, drag: PageDrag): PointerId? = when {
    change == null || change.isConsumed -> null
    change.changedToUpIgnoreConsumed() -> handoffPointer(event = event, change = change, drag = drag)
    else -> change.id
}

private fun handoffPointer(event: PointerEvent, change: PointerInputChange, drag: PageDrag): PointerId? =
    event.changes.firstOrNull { it.pressed }?.run {
        drag.onPointerHandoff(timeMillis = change.uptimeMillis)
        id
    }

private suspend fun AwaitPointerEventScope.checkSwipeMove(
    change: PointerInputChange,
    touchSlop: Float,
    target: SwipeTarget,
    drag: PageDrag,
): PointerInputChange? {
    if (drag.advanceSlop(change = change, touchSlop = touchSlop, target = target)) return change
    awaitPointerEvent(PointerEventPass.Final)
    return null
}

private class ListSwipeTarget(private val state: RisoPagedListState) : SwipeTarget {
    override fun canSwipe(delta: Float): Boolean = when {
        delta < 0f -> state.hasNext
        delta > 0f -> state.hasPrevious
        else -> false
    }

    override fun onDragOffset(offset: Float) {
        state.dragOffset = offset
    }

    override fun turnPage(isForward: Boolean) {
        state.turnPage(isForward = isForward)
    }
}

// Adds up movement instead of comparing positions: when the finger that started the drag lifts while another is down,
// the drag goes on with that one, from wherever it is.
private class PageDrag(downTimeMillis: Long, viewport: Int, private val parents: ParentDrag?) {
    private val limit = viewport.toFloat()
    private val tracker = VelocityTracker().apply { addPosition(downTimeMillis, Offset.Zero) }

    // Vertical travel accumulated since the finger touched down or last turned around from a blocked direction.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var preSlop = 0f

    // Whether the finger pulled past touch slop in a direction that has no page.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var hasPulled = false

    // How far the page has moved with the finger, also past a full page, so moving it all the way back cancels.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var deltaTotal = 0f

    // Touch slop, in the direction that started the drag.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var startSlop = 0f

    // Whether a nested scroll parent took the pull.
    @Suppress("AvoidVarsExceptWithDelegate")
    var isParentDrag = false
        private set

    @Suppress("AvoidVarsExceptWithDelegate")
    private var lastMoveMillis = downTimeMillis

    val travel: Float get() = startSlop + deltaTotal

    // Travel past touch slop, clamped to one page, from where the finger set off or last turned around before the drag.
    // Zero within slop of there, so cancelling neither uncovers the previous page nor flings the other way.
    val offset: Float
        get() {
            val slop = abs(startSlop)
            return when {
                travel > slop -> (travel - slop).coerceAtMost(maximumValue = limit)
                travel < -slop -> (travel + slop).coerceAtLeast(minimumValue = -limit)
                else -> 0f
            }
        }

    fun onPointerHandoff(timeMillis: Long) {
        if (preSlop == 0f) resetVelocity(timeMillis)
    }

    fun advanceSlop(change: PointerInputChange, touchSlop: Float, target: SwipeTarget): Boolean {
        val delta = change.positionChangeIgnoreConsumed().y
        if (delta == 0f) return false
        preSlop += delta
        val isPastSlop = abs(preSlop) >= touchSlop
        val isBlocked = preSlop != 0f && !target.canSwipe(preSlop)
        return when {
            isBlocked && (abs(preSlop) > touchSlop || hasPulled) -> {
                pull(change = change, touchSlop = touchSlop)
            }

            isPastSlop && !isBlocked -> {
                startSlop = sign(preSlop) * touchSlop
                consume(change = change, delta = preSlop - startSlop)
                true
            }

            else -> {
                tracker.addPosition(change.uptimeMillis, Offset(x = 0f, y = preSlop))
                false
            }
        }
    }

    // Offers a pull that has no page to the parents, and starts over from here if none takes it.
    private fun pull(change: PointerInputChange, touchSlop: Float): Boolean {
        val slop = if (hasPulled) 0f else sign(preSlop) * touchSlop
        val delta = preSlop - slop
        hasPulled = true
        isParentDrag = parents?.drag(delta) == true
        if (isParentDrag) {
            startSlop = slop
            consume(change = change, delta = delta)
        } else {
            preSlop = 0f
            resetVelocity(change.uptimeMillis)
        }
        return isParentDrag
    }

    fun consume(change: PointerInputChange, delta: Float) {
        deltaTotal += delta
        lastMoveMillis = change.uptimeMillis
        tracker.addPosition(change.uptimeMillis, Offset(x = 0f, y = travel))
        change.consume()
    }

    // A finger recoils a little as it lifts from a pull, so it has to come back farther to mean a swipe. A pull within
    // touch slop counts against the swipe in full, and a longer one counts as touch slop.
    fun isSwipe(touchSlop: Float): Boolean = abs(travel) >= if (hasPulled) touchSlop * TURNAROUND_SLOPS else touchSlop

    fun velocity(upMillis: Long, maximum: Float): Float =
        flingVelocity(upMillis).coerceIn(minimumValue = -maximum, maximumValue = maximum)

    fun crossedPage(upMillis: Long, flingThreshold: Float): Boolean {
        val fling = flingVelocity(upMillis)
        val isFling = abs(fling) >= flingThreshold && fling * offset > 0f
        return abs(offset) >= limit * HALF_PAGE || isFling
    }

    private fun flingVelocity(upMillis: Long): Float =
        if (upMillis - lastMoveMillis > REST_MILLIS) 0f else tracker.calculateVelocity().y

    private fun resetVelocity(timeMillis: Long) {
        tracker.resetTracking()
        tracker.addPosition(timeMillis, Offset.Zero)
    }
}
