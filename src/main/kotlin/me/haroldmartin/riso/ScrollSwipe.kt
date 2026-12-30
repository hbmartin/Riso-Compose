@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.pageDown
import androidx.compose.ui.semantics.pageUp
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.scrollByOffset
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Discrete touch, mouse wheel, trackpad, nested-scroll spill, and accessibility paging for ScrollState containers when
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
    val dispatcher = remember { NestedScrollDispatcher() }
    val target = remember(state, handler, dispatcher) {
        ScrollSwipeTarget(
            state = state,
            handler = handler,
            overlap = { currentOverlap },
            isSnapping = { isCurrentSnapping },
            parents = dispatcher,
        )
    }
    val touchSlop by rememberUpdatedState(LocalViewConfiguration.current.touchSlop)
    val flingThreshold by rememberUpdatedState(with(LocalDensity.current) { PAGE_FLING_VELOCITY.toPx() })
    val nested = remember(target, scope) {
        OnReleaseNestedScroll(
            target = target,
            scope = scope,
            touchSlop = { touchSlop },
            flingThreshold = { flingThreshold },
        )
    }
    val base = this
        .pagedScrollSemantics(state = state, scope = scope, target = target)
        .scrollPointers(target = target)
    return if (isOnRelease) {
        base
            .nestedScroll(connection = nested, dispatcher = dispatcher)
            .trackNestedTouches(touches = nested.touches)
            .onReleaseSwipe(target = target)
    } else {
        base
    }
}

private fun Modifier.pagedScrollSemantics(state: ScrollState, scope: CoroutineScope, target: SwipeTarget): Modifier =
    semantics {
        scrollBy { _, y -> scrollByPixels(state = state, scope = scope, deltaY = y) }
        // Scrolling screenshots need this one.
        scrollByOffset { offset -> Offset(x = 0f, y = state.scrollBy(offset.y)) }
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

private fun Modifier.trackNestedTouches(touches: NestedTouches): Modifier = pointerInput(touches) {
    try {
        awaitPointerEventScope {
            while (true) {
                touches.onPointerEvent(awaitPointerEvent(PointerEventPass.Initial))
                touches.onPointerEventFinal(awaitPointerEvent(PointerEventPass.Final))
            }
        }
    } finally {
        touches.reset()
    }
}

private class ScrollSwipeTarget(
    private val state: ScrollState,
    private val handler: PageKeyHandler,
    private val overlap: () -> Int,
    private val isSnapping: () -> Boolean,
    override val parents: NestedScrollDispatcher,
) : SwipeTarget {
    // Like Compose's scrollables, whose pages the wheel turns, leave a mouse drag to the content.
    override val isMouseSwiping: Boolean = false

    override fun canSwipe(delta: Float): Boolean = when {
        delta < 0f -> state.canScrollForward
        delta > 0f -> state.canScrollBackward
        else -> false
    }

    override fun turnPage(isForward: Boolean) {
        handler.turn(isForward = isForward, overlap = overlap(), snap = isSnapping())
    }
}
