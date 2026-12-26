package me.haroldmartin.riso

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.sign

private const val HALF_PAGE = 0.5f

// Waits for a vertical drag, so a row's own horizontal swipe keeps working: whichever direction passes the touch slop
// first takes the gesture.
internal fun Modifier.pageSwipe(mode: RisoPageSwipeMode, state: RisoPagedListState): Modifier {
    if (mode == RisoPageSwipeMode.PassThrough) return this
    return pointerInput(mode, state) {
        val flingThreshold = PAGE_FLING_VELOCITY.toPx()
        awaitEachGesture { handlePageSwipe(mode = mode, state = state, flingThreshold = flingThreshold) }
    }
}

private suspend fun AwaitPointerEventScope.handlePageSwipe(
    mode: RisoPageSwipeMode,
    state: RisoPagedListState,
    flingThreshold: Float,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    val drag = PageDrag(down = down, viewport = size.height)
    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
        drag.passSlop(
            change = change,
            overSlop = overSlop,
            touchSlop = viewConfiguration.touchSlop,
            hasPage = state.canSwipe(overSlop),
        )
    } ?: return
    val isFollowing = mode == RisoPageSwipeMode.FollowFinger
    try {
        if (isFollowing) state.dragOffset = drag.offset
        val isComplete = verticalDrag(start.id) { change ->
            drag.consume(change = change, delta = change.positionChange().y)
            if (isFollowing) state.dragOffset = if (state.canSwipe(drag.offset)) drag.offset else 0f
        }
        // Moving the finger back to where it started takes the swipe back.
        val swipeDelta = if (isFollowing) drag.offset else drag.distance
        val isTurn = if (isFollowing) {
            drag.crossedPage(flingThreshold)
        } else {
            abs(swipeDelta) > viewConfiguration.touchSlop
        }
        if (isComplete && isTurn && state.canSwipe(swipeDelta)) state.turnPage(isForward = swipeDelta < 0f)
    } finally {
        state.dragOffset = 0f
    }
}

// Adds up movement instead of comparing positions: when the finger that started the drag lifts while another is down,
// the drag goes on with that one, from wherever it is.
private class PageDrag(private val down: PointerInputChange, viewport: Int) {
    private val limit = viewport.toFloat()
    private val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, Offset.Zero) }

    // How far the page has moved with the finger, also past a full page, so moving it all the way back cancels.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var deltaTotal = 0f

    // How far the finger went before the page moved with it. Not always touch slop: after going a way that has no page,
    // it has to pass slop again from where it turned around.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var distanceToStart = 0f

    // Touch slop, in the direction that started the drag.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var startSlop = 0f

    val distance: Float get() = distanceToStart + deltaTotal

    // Travel past touch slop, clamped to one page, from where the finger set off or, to within slop, turned around.
    // Zero within slop of there, so cancelling neither uncovers the previous page nor flings the other way.
    val offset: Float
        get() {
            val slop = abs(startSlop)
            val travel = startSlop + deltaTotal
            return when {
                travel > slop -> (travel - slop).coerceAtMost(maximumValue = limit)
                travel < -slop -> (travel + slop).coerceAtLeast(minimumValue = -limit)
                else -> 0f
            }
        }

    // Starts the drag, unless the finger went a way that has no page. Then slop is measured again from here.
    fun passSlop(change: PointerInputChange, overSlop: Float, touchSlop: Float, hasPage: Boolean) {
        val position = change.position.y - down.position.y
        val isFirstFinger = change.id == down.id
        if (hasPage) {
            startSlop = sign(overSlop) * touchSlop
            distanceToStart = if (isFirstFinger) position - overSlop else startSlop
            consume(change = change, delta = overSlop)
        } else {
            // How fast the finger went that way isn't the speed of a swipe that turns around from here.
            velocity.resetTracking()
            if (isFirstFinger) velocity.addPosition(change.uptimeMillis, Offset(x = 0f, y = position))
        }
    }

    fun consume(change: PointerInputChange, delta: Float) {
        deltaTotal += delta
        velocity.addPosition(change.uptimeMillis, Offset(x = 0f, y = distance))
        change.consume()
    }

    fun crossedPage(flingThreshold: Float): Boolean {
        val fling = velocity.calculateVelocity().y
        val isFling = abs(fling) >= flingThreshold && fling * offset > 0f
        return abs(offset) >= limit * HALF_PAGE || isFling
    }
}

private fun RisoPagedListState.canSwipe(delta: Float): Boolean = when {
    delta < 0f -> hasNext
    delta > 0f -> hasPrevious
    else -> false
}
