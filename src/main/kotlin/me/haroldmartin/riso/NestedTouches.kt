@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.MutableRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val SETTLE_FRAMES = 2

// Follows the fingers and trackpad pans in an OnRelease container, to tell a swipe on a scrollable inside it from a
// wheel, a trackpad, a key or an accessibility service. Compose reports all of them as the same user input.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class NestedTouches(
    private val scope: CoroutineScope,
    private val touchSlop: () -> Float,
    private val onReset: () -> Unit,
    private val onPan: (PanEvent) -> Unit,
) {
    private val travelByPointer = mutableMapOf<PointerId, FingerTravel>()
    private var hasLifted = false
    private var settling: Job? = null

    var phase = TouchPhase.None
        private set

    // Whether the finger that swiped is up. Another one may still rest on the screen.
    val isReleased: Boolean get() = phase != TouchPhase.Active || hasLifted

    fun onPointerEvent(event: PointerEvent) {
        when (event.type) {
            PointerEventType.Scroll -> Unit
            PointerEventType.PanStart -> startPan()
            PointerEventType.PanMove -> onPan(PanEvent.Move)
            PointerEventType.PanEnd -> onPan(PanEvent.End)
            else -> onTouchEvent(event)
        }
    }

    private fun startPan() {
        if (phase != TouchPhase.Active) reset()
        onPan(PanEvent.Start)
    }

    private fun onTouchEvent(event: PointerEvent) {
        val isActive = event.changes.any { it.pressed }
        if (isActive && phase != TouchPhase.Active) start()
        if (phase != TouchPhase.Active) return
        event.changes.forEach { change ->
            if (change.pressed || change.changedToUpIgnoreConsumed()) trackTravel(change)
        }
        // Compose turns a cancelled touch into a lift that is already consumed.
        if (!isActive) {
            finish(isCancelled = event.changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed })
        }
    }

    fun onSwipeEnd() {
        if (phase == TouchPhase.Lifted) {
            reset()
        } else {
            hasLifted = false
        }
    }

    fun reset() {
        settling?.cancel()
        settling = null
        phase = TouchPhase.None
        hasLifted = false
        travelByPointer.clear()
        onReset()
    }

    private fun start() {
        reset()
        phase = TouchPhase.Active
    }

    // A drag's last move can arrive after the lift, because Compose handles drags in a coroutine, but it comes before
    // the next frame.
    private fun finish(isCancelled: Boolean) {
        travelByPointer.clear()
        phase = if (isCancelled) TouchPhase.Cancelled else TouchPhase.Lifted
        if (isCancelled) onReset()
        settling = scope.launch {
            awaitSettled()
            reset()
        }
    }

    // A finger that only rested, wobbled within slop, or moved sideways can't be the one that swiped.
    private fun trackTravel(change: PointerInputChange) {
        if (change.changedToDownIgnoreConsumed()) {
            travelByPointer[change.id] = FingerTravel()
            return
        }
        val travel = travelByPointer.getOrPut(change.id) { FingerTravel() }
        travel.move(change = change, touchSlop = touchSlop())
        if (change.changedToUpIgnoreConsumed()) {
            travelByPointer.remove(change.id)
            if (travel.isSwipe) hasLifted = true
        }
    }
}

// The area a finger covered. Adding up its moves instead would turn the noise of a resting finger into travel, and
// comparing only where it set off and lifted would lose a swipe that turned around. Once a row has the finger, it keeps
// it, so what the finger does after that is no swipe. A list ignores sideways travel, so that alone decides nothing.
@Suppress("AvoidVarsExceptWithDelegate")
private class FingerTravel {
    private var position = Offset.Zero
    private val covered = MutableRect(left = 0f, top = 0f, right = 0f, bottom = 0f)
    private var lastMove: PointerInputChange? = null
    private var owner = FingerOwner.None

    var isSwipe = false
        private set

    fun move(change: PointerInputChange, touchSlop: Float) {
        if (owner == FingerOwner.None && lastMove?.isConsumed == true) owner = findOwner(touchSlop)
        lastMove = change
        if (isSwipe || owner == FingerOwner.Row) return
        position += change.positionChangeIgnoreConsumed()
        covered.left = minOf(a = covered.left, b = position.x)
        covered.top = minOf(a = covered.top, b = position.y)
        covered.right = maxOf(a = covered.right, b = position.x)
        covered.bottom = maxOf(a = covered.bottom, b = position.y)
        isSwipe = covered.height >= touchSlop && covered.height > covered.width
    }

    // This runs before the content sees a move, so whether something took it only shows at the next one. A list takes a
    // finger once it moved past touch slop up or down, so without that it was a row.
    private fun findOwner(touchSlop: Float): FingerOwner {
        val isRow = abs(position.x) >= touchSlop && abs(position.y) < touchSlop
        return if (isRow) FingerOwner.Row else FingerOwner.Other
    }
}

private enum class FingerOwner { None, Row, Other }

internal enum class PanEvent { Start, Move, End }

internal enum class TouchPhase { None, Active, Lifted, Cancelled }

// Waits until a scroll that moves on every frame would have moved again.
internal suspend fun awaitSettled() {
    repeat(SETTLE_FRAMES) { withFrameNanos { } }
}
