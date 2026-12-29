@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.pageDown
import androidx.compose.ui.semantics.pageUp
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Discrete touch, mouse wheel, nested-scroll spill, and accessibility paging for ScrollState containers when
// continuous pixel dragging is off (OnRelease or PassThrough).
@Composable
internal fun Modifier.scrollPageSwipe(
    state: ScrollState,
    isOnRelease: Boolean,
    handler: PageKeyHandler,
    overlap: Int,
    isSnapping: Boolean,
): Modifier {
    val scope = rememberCoroutineScope()
    val currentOverlap by rememberUpdatedState(overlap)
    val isCurrentSnapping by rememberUpdatedState(isSnapping)
    val target = remember(state, handler) {
        ScrollSwipeTarget(
            state = state,
            handler = handler,
            overlap = { currentOverlap },
            isSnapping = { isCurrentSnapping },
        )
    }
    val touchSlop by rememberUpdatedState(LocalViewConfiguration.current.touchSlop)
    val flingThreshold by rememberUpdatedState(with(LocalDensity.current) { PAGE_FLING_VELOCITY.toPx() })
    val nested = remember(target) {
        OnReleaseNestedScroll(
            target = target,
            touchSlop = { touchSlop },
            flingThreshold = { flingThreshold },
        )
    }
    val base = this
        .pagedScrollSemantics(state = state, scope = scope, target = target)
        .scrollWheel(target = target)
    return if (isOnRelease) {
        base
            .nestedScroll(nested)
            .trackNestedTouches(nested = nested)
            .onReleaseSwipe(target = target)
    } else {
        base
    }
}

private fun Modifier.pagedScrollSemantics(state: ScrollState, scope: CoroutineScope, target: SwipeTarget): Modifier =
    semantics {
        scrollBy { _, y -> scrollByPixels(state = state, scope = scope, deltaY = y) }
        pageUp { turnIfPossible(target = target, isForward = false) }
        pageDown { turnIfPossible(target = target, isForward = true) }
    }

private fun scrollByPixels(state: ScrollState, scope: CoroutineScope, deltaY: Float): Boolean {
    if (deltaY == 0f) return false
    val targetOffset = (state.value + deltaY.roundToInt()).coerceIn(minimumValue = 0, maximumValue = state.maxValue)
    val isMoved = targetOffset != state.value
    if (isMoved) scope.launch { state.scrollTo(targetOffset) }
    return isMoved
}

private fun turnIfPossible(target: SwipeTarget, isForward: Boolean): Boolean {
    val isTurned = target.canSwipe(if (isForward) -1f else 1f)
    if (isTurned) target.turnPage(isForward = isForward)
    return isTurned
}

private fun Modifier.scrollWheel(target: SwipeTarget): Modifier = pointerInput(target) {
    awaitPointerEventScope {
        while (true) {
            handleWheelEvent(event = awaitPointerEvent(PointerEventPass.Main), target = target)
        }
    }
}

private fun handleWheelEvent(event: PointerEvent, target: SwipeTarget) {
    if (event.type != PointerEventType.Scroll) return
    val deltaY = event.changes.filterNot { it.isConsumed }.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
    if (deltaY == 0f) return
    val isForward = deltaY > 0f
    if (turnIfPossible(target = target, isForward = isForward)) {
        event.changes.forEach { it.consume() }
    }
}

private fun Modifier.trackNestedTouches(nested: OnReleaseNestedScroll): Modifier = pointerInput(nested) {
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Scroll) {
                    val isDown = event.changes.any { it.pressed }
                    val hasLifted = event.changes.any { !it.pressed && it.previousPressed }
                    nested.onTouchEvent(isDown = isDown, hasLifted = hasLifted)
                }
            }
        }
    } finally {
        nested.reset()
    }
}

private class ScrollSwipeTarget(
    private val state: ScrollState,
    private val handler: PageKeyHandler,
    private val overlap: () -> Int,
    private val isSnapping: () -> Boolean,
) : SwipeTarget {
    override fun canSwipe(delta: Float): Boolean = when {
        delta < 0f -> state.canScrollForward
        delta > 0f -> state.canScrollBackward
        else -> false
    }

    override fun turnPage(isForward: Boolean) {
        handler.turn(isForward = isForward, overlap = overlap(), snap = isSnapping())
    }
}

// Handles nested standard Compose scrollables spilling past their edges into an OnRelease container: keeps the outer
// page still while dragging and turns one page cleanly on release or fling.
@Suppress("AvoidVarsExceptWithDelegate")
private class OnReleaseNestedScroll(
    private val target: SwipeTarget,
    private val touchSlop: () -> Float,
    private val flingThreshold: () -> Float,
) : NestedScrollConnection {
    private var isTouchActive = false
    private var hasPointerLifted = false
    private var spilledY = 0f

    fun onTouchEvent(isDown: Boolean, hasLifted: Boolean) {
        if (isDown && !isTouchActive) {
            spilledY = 0f
            hasPointerLifted = false
        }
        if (hasLifted) hasPointerLifted = true
        isTouchActive = isDown
    }

    fun reset() {
        isTouchActive = false
        hasPointerLifted = false
        spilledY = 0f
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = when {
        source != NestedScrollSource.UserInput -> consumeGlide(available)
        !isTouchActive -> handleWheelSpill(available)
        else -> accumulateTouchSpill(consumed = consumed, available = available)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val spill = spilledY
        val isReleased = hasPointerLifted || !isTouchActive
        spilledY = 0f
        hasPointerLifted = false
        if (!isReleased) return Velocity.Zero
        val direction = when {
            abs(spill) >= touchSlop() && target.canSwipe(spill) -> spill
            abs(available.y) >= flingThreshold() && target.canSwipe(available.y) -> available.y
            else -> 0f
        }
        return if (direction != 0f) {
            target.turnPage(isForward = direction < 0f)
            available
        } else {
            Velocity.Zero
        }
    }

    private fun consumeGlide(available: Offset): Offset =
        if (available.y != 0f && target.canSwipe(available.y)) Offset(x = 0f, y = available.y) else Offset.Zero

    private fun handleWheelSpill(available: Offset): Offset {
        if (available.y == 0f || !target.canSwipe(available.y)) return Offset.Zero
        target.turnPage(isForward = available.y < 0f)
        return Offset(x = 0f, y = available.y)
    }

    private fun accumulateTouchSpill(consumed: Offset, available: Offset): Offset {
        if (consumed.y != 0f) spilledY = 0f
        if (available.y == 0f) return Offset.Zero
        hasPointerLifted = false
        val isReversingBlocked = spilledY != 0f && spilledY * available.y < 0f && !target.canSwipe(available.y)
        return when {
            isReversingBlocked -> cancelSpill(available.y)
            target.canSwipe(available.y) -> recordSpill(available.y)
            else -> Offset.Zero
        }
    }

    private fun recordSpill(deltaY: Float): Offset {
        spilledY += deltaY
        return Offset(x = 0f, y = deltaY)
    }

    private fun cancelSpill(deltaY: Float): Offset {
        val next = spilledY + deltaY
        return if (next * spilledY <= 0f) {
            val consumedY = -spilledY
            spilledY = 0f
            Offset(x = 0f, y = consumedY)
        } else {
            spilledY = next
            Offset(x = 0f, y = deltaY)
        }
    }
}
