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
            PointerEventType.PanStart -> startPan(event)
            PointerEventType.PanMove -> if (event.hasVerticalPan) onPan(PanEvent.Move)
            PointerEventType.PanEnd -> onPan(PanEvent.End)
            else -> onTouchEvent(event)
        }
    }

    fun onPointerEventFinal(event: PointerEvent) {
        if (phase != TouchPhase.Active || !event.isTouchEvent) return
        event.changes.forEach { change ->
            if (change.pressed || change.changedToUpIgnoreConsumed()) trackTravelFinal(change)
        }
    }

    private fun startPan(event: PointerEvent) {
        // Only clear settling touch state; resetting from TouchPhase.None would wipe an animating step scroll.
        if (phase != TouchPhase.None && phase != TouchPhase.Active) reset()
        onPan(PanEvent.Start)
        if (event.hasVerticalPan) onPan(PanEvent.Move)
    }

    private fun onTouchEvent(event: PointerEvent) {
        val isActive = event.changes.any { it.pressed }
        if (isActive && phase != TouchPhase.Active) start()
        if (phase != TouchPhase.Active) return
        event.changes.forEach { change ->
            if (change.changedToDownIgnoreConsumed()) {
                travelByPointer[change.id] = FingerTravel()
            } else if (change.changedToUpIgnoreConsumed() && travelByPointer[change.id]?.isSwipe == true) {
                hasLifted = true
            }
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

    // Runs in the Final pass so consumption by a nested list or row is visible on the exact move that locked it.
    private fun trackTravelFinal(change: PointerInputChange) {
        if (change.changedToDownIgnoreConsumed()) return
        val travel = travelByPointer.getOrPut(change.id) { FingerTravel() }
        travel.move(change = change, touchSlop = touchSlop())
        if (change.changedToUpIgnoreConsumed()) {
            travelByPointer.remove(change.id)
            if (travel.isSwipe) hasLifted = true
        }
    }
}

private val PointerEvent.isTouchEvent: Boolean
    get() = when (type) {
        PointerEventType.Scroll,
        PointerEventType.PanStart,
        PointerEventType.PanMove,
        PointerEventType.PanEnd,
        -> false

        else -> true
    }

private val PointerEvent.hasVerticalPan: Boolean
    get() = changes.any { it.totalPan().y != 0f }

// Follows whether a scrollable inside the container claimed the finger and which axis crossed touch slop when it did.
// A vertical list ignores sideways travel and a horizontal row ignores vertical travel, so unconsumed moves decide
// nothing on their own.
@Suppress("AvoidVarsExceptWithDelegate")
private class FingerTravel {
    private var position = Offset.Zero
    private val covered = MutableRect(left = 0f, top = 0f, right = 0f, bottom = 0f)
    private var owner = FingerOwner.None

    var isSwipe = false
        private set

    fun move(change: PointerInputChange, touchSlop: Float) {
        if (isSwipe || owner == FingerOwner.Horizontal) return
        val delta = change.positionChangeIgnoreConsumed()
        val previous = position
        position += delta
        covered.left = minOf(a = covered.left, b = position.x)
        covered.top = minOf(a = covered.top, b = position.y)
        covered.right = maxOf(a = covered.right, b = position.x)
        covered.bottom = maxOf(a = covered.bottom, b = position.y)
        if (owner == FingerOwner.None && change.isConsumed) {
            owner = findOwner(previous = previous, delta = delta, touchSlop = touchSlop)
        }
        isSwipe = when (owner) {
            FingerOwner.Vertical -> true
            FingerOwner.Ambiguous -> covered.height >= touchSlop && covered.height > covered.width
            FingerOwner.None, FingerOwner.Horizontal -> false
        }
    }

    private fun findOwner(previous: Offset, delta: Offset, touchSlop: Float): FingerOwner {
        val isCrossingX = abs(previous.x) < touchSlop && abs(position.x) >= touchSlop
        val isCrossingY = abs(previous.y) < touchSlop && abs(position.y) >= touchSlop
        return when {
            isCrossingY && !isCrossingX -> FingerOwner.Vertical
            isCrossingX && !isCrossingY -> FingerOwner.Horizontal
            isCrossingX && isCrossingY -> FingerOwner.Ambiguous
            abs(delta.y) > abs(delta.x) -> FingerOwner.Vertical
            abs(delta.x) > abs(delta.y) -> FingerOwner.Horizontal
            else -> FingerOwner.None
        }
    }
}

private enum class FingerOwner { None, Vertical, Horizontal, Ambiguous }

internal enum class PanEvent { Start, Move, End }

internal enum class TouchPhase { None, Active, Lifted, Cancelled }

// Waits until a scroll that moves on every frame would have moved again.
internal suspend fun awaitSettled() {
    repeat(SETTLE_FRAMES) { withFrameNanos { } }
}
