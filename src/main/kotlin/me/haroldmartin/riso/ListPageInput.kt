@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val LIST_FLING_VELOCITY = 400.dp

internal fun Modifier.pageSwipe(mode: RisoPageSwipeMode, state: RisoPageState, layout: WholeRowPagerLayout): Modifier {
    if (mode == RisoPageSwipeMode.PassThrough) return this
    return pointerInput(mode, state, layout) {
        val threshold = LIST_FLING_VELOCITY.toPx()
        awaitEachGesture {
            handlePageSwipe(mode = mode, state = state, layout = layout, flingThreshold = threshold)
        }
    }
}

private suspend fun AwaitPointerEventScope.handlePageSwipe(
    mode: RisoPageSwipeMode,
    state: RisoPageState,
    layout: WholeRowPagerLayout,
    flingThreshold: Float,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    val drag = PageDrag(down, layout.viewport)
    val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
        if (state.canSwipe(overSlop)) drag.consume(change, overSlop)
    } ?: return
    val isFollowingFinger = mode == RisoPageSwipeMode.FollowFinger
    try {
        if (isFollowingFinger) layout.dragOffset = drag.offset
        val isComplete = verticalDrag(start.id) { change ->
            drag.consume(change, change.positionChange().y)
            if (isFollowingFinger) layout.dragOffset = if (state.canSwipe(drag.offset)) drag.offset else 0f
        }
        val isTurn = !isFollowingFinger || drag.crossedPage(flingThreshold)
        if (isComplete && isTurn && state.canSwipe(drag.offset)) state.requestPage(isForward = drag.offset < 0f)
    } finally {
        layout.dragOffset = 0f
    }
}

private class PageDrag(down: PointerInputChange, viewport: Int) {
    private val limit = viewport.toFloat()
    private val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }

    @Suppress("AvoidVarsExceptWithDelegate")
    var offset: Float = 0f
        private set

    fun consume(change: PointerInputChange, delta: Float) {
        offset = (offset + delta).coerceIn(minimumValue = -limit, maximumValue = limit)
        velocity.addPosition(change.uptimeMillis, change.position)
        change.consume()
    }

    fun crossedPage(flingThreshold: Float): Boolean {
        val fling = velocity.calculateVelocity().y
        val isFlingTurn = abs(fling) >= flingThreshold && fling * offset > 0f
        return abs(offset) >= limit / 2f || isFlingTurn
    }
}

private fun RisoPageState.canSwipe(delta: Float): Boolean = when {
    delta < 0f -> page?.hasNext == true
    delta > 0f -> page?.hasPrevious == true
    else -> false
}

internal class ListPageKeys(private val state: RisoPageState, private val isVolumeEnabled: Boolean) {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var handledKeys = emptySet<Key>()

    fun clear() {
        handledKeys = emptySet()
    }

    fun onKey(event: KeyEvent): Boolean {
        val key = event.key
        val isVolume = key == Key.VolumeUp || key == Key.VolumeDown
        val isForward = when (key) {
            Key.PageDown, Key.VolumeDown -> true
            Key.PageUp, Key.VolumeUp -> false
            else -> return false
        }
        return when {
            isVolume && !isVolumeEnabled -> false
            event.type == KeyEventType.KeyUp -> (key in handledKeys).also { handledKeys -= key }
            event.type == KeyEventType.KeyDown -> press(event = event, isVolume = isVolume, isForward = isForward)
            else -> false
        }
    }

    private fun press(event: KeyEvent, isVolume: Boolean, isForward: Boolean): Boolean {
        val isVolumeShortcut = isVolume && (event.isShiftPressed || event.isAltPressed || event.isMetaPressed)
        val isShortcut = event.isCtrlPressed || isVolumeShortcut
        val page = state.page
        val isMovable = if (isForward) page?.hasNext == true else page?.hasPrevious == true
        if (isShortcut || !isMovable) {
            handledKeys -= event.key
            return false
        }
        handledKeys += event.key
        state.requestPage(isForward)
        return true
    }
}
