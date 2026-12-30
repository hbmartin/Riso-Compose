@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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

private const val SETTLE_FRAMES = 2

// Follows the fingers and trackpad pans in an OnRelease container, to tell a swipe on a scrollable inside it from a
// wheel, a trackpad, a key or an accessibility service. Compose reports all of them as the same user input.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
internal class NestedTouches(
    private val scope: CoroutineScope,
    private val touchSlop: () -> Float,
    private val onReset: () -> Unit,
    private val onPan: (PointerEventType) -> Unit,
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
            PointerEventType.PanMove, PointerEventType.PanEnd -> onPan(event.type)
            else -> onTouchEvent(event)
        }
    }

    private fun startPan() {
        if (phase != TouchPhase.Active) reset()
        onPan(PointerEventType.PanStart)
    }

    private fun onTouchEvent(event: PointerEvent) {
        val isActive = event.changes.any { it.pressed }
        if (isActive && phase != TouchPhase.Active) start()
        event.changes.forEach { trackTravel(it) }
        // Compose turns a cancelled touch into a lift that is already consumed.
        if (!isActive && phase == TouchPhase.Active) {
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
        travel.move(delta = change.positionChangeIgnoreConsumed(), touchSlop = touchSlop())
        if (change.changedToUpIgnoreConsumed()) {
            travelByPointer.remove(change.id)
            if (travel.isSwipe) hasLifted = true
        }
    }
}

// The area a finger covered. Adding up its moves instead would turn the noise of a resting finger into travel, and
// comparing only where it set off and lifted would lose a swipe that turned around. A scrollable that has the finger
// keeps it however far it drifts sideways, so a swipe stays one.
@Suppress("AvoidVarsExceptWithDelegate")
private class FingerTravel {
    private var position = Offset.Zero
    private var covered = Rect.Zero

    var isSwipe = false
        private set

    fun move(delta: Offset, touchSlop: Float) {
        position += delta
        covered = Rect(
            left = minOf(a = covered.left, b = position.x),
            top = minOf(a = covered.top, b = position.y),
            right = maxOf(a = covered.right, b = position.x),
            bottom = maxOf(a = covered.bottom, b = position.y),
        )
        if (covered.height >= touchSlop && covered.height > covered.width) isSwipe = true
    }
}

internal enum class TouchPhase { None, Active, Lifted, Cancelled }

// Waits until a scroll that moves on every frame would have moved again.
internal suspend fun awaitSettled() {
    repeat(SETTLE_FRAMES) { withFrameNanos { } }
}
