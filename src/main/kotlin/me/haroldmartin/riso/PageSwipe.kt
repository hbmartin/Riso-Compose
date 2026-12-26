package me.haroldmartin.riso

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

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
        if (state.canSwipe(overSlop)) drag.consume(change = change, delta = overSlop)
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

private class PageDrag(down: PointerInputChange, viewport: Int) {
    private val limit = viewport.toFloat()
    private val startY = down.position.y
    private val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }

    // How far the finger is from where it started, also past a full page, so moving it all the way back cancels.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var deltaTotal = 0f

    val offset: Float get() = deltaTotal.coerceIn(minimumValue = -limit, maximumValue = limit)

    @Suppress("AvoidVarsExceptWithDelegate")
    var distance: Float = 0f
        private set

    fun consume(change: PointerInputChange, delta: Float) {
        deltaTotal += delta
        distance = change.position.y - startY
        velocity.addPosition(change.uptimeMillis, change.position)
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
