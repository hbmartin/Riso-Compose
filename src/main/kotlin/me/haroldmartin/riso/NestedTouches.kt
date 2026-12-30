@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.withFrameNanos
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
@Suppress("AvoidVarsExceptWithDelegate")
internal class NestedTouches(
    private val scope: CoroutineScope,
    touchSlop: () -> Float,
    private val onReset: () -> Unit,
    private val onPan: (PanEvent) -> Unit,
) {
    private val fingers = NestedFingers(scope = scope, touchSlop = touchSlop)
    private var settling: Job? = null

    // Whether something around the container already took the pan event that is on its way to the content.
    private var isPanTakenOutside = false

    var phase = TouchPhase.None
        private set

    // Whether the finger that swiped is up. Another one may still rest on the screen.
    val isReleased: Boolean get() = phase != TouchPhase.Active || fingers.hasLifted

    // Runs before the content sees the event.
    fun onPointerEvent(event: PointerEvent) {
        when {
            event.type == PointerEventType.Scroll -> Unit
            event.isPan -> isPanTakenOutside = event.changes.any { it.isConsumed }
            else -> onTouchEvent(event)
        }
    }

    // Runs once the content saw the event, because only then a pan shows whether something in there scrolls with it.
    fun onContentEvent(event: PointerEvent) {
        if (!event.isPan) return
        if (event.type == PointerEventType.PanStart) startPan()
        if (!isPanTakenOutside && event.changes.any { it.isConsumed }) {
            // A pan's offset points the other way than the scroll it makes.
            event.panOffsetsY().filter { it != 0f }.forEach { onPan(PanEvent.Move(-it)) }
        }
        if (event.type == PointerEventType.PanEnd) onPan(PanEvent.End)
    }

    fun onScroll(deltaY: Float) {
        if (phase == TouchPhase.Active && deltaY != 0f) fingers.onScroll(deltaY)
    }

    private fun startPan() {
        // Outside a touch there is nothing to reset, and something else may still scroll.
        if (phase != TouchPhase.None && phase != TouchPhase.Active) reset()
        onPan(PanEvent.Start)
    }

    private fun onTouchEvent(event: PointerEvent) {
        val isActive = event.changes.any { it.pressed }
        if (isActive && phase != TouchPhase.Active) start()
        if (phase != TouchPhase.Active) return
        event.changes.forEach { change ->
            if (change.pressed || change.changedToUpIgnoreConsumed()) fingers.track(change)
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
            fingers.onSwipeEnd()
        }
    }

    fun reset() {
        settling?.cancel()
        settling = null
        phase = TouchPhase.None
        fingers.clear()
        onReset()
    }

    private fun start() {
        reset()
        phase = TouchPhase.Active
    }

    // A drag's last move can arrive after the lift, because Compose handles drags in a coroutine, but it comes before
    // the next frame.
    private fun finish(isCancelled: Boolean) {
        fingers.clear()
        phase = if (isCancelled) TouchPhase.Cancelled else TouchPhase.Lifted
        if (isCancelled) onReset()
        settling = scope.launch {
            awaitSettled()
            reset()
        }
    }
}

// Finds out which finger scrolls the content and whether it lifted. A scrollable takes every move of a finger that
// caught it gliding, whichever way it goes, and a button takes the lift of a tap. So a taken move alone doesn't tell
// whether a finger swipes, but that the content scrolled about as far does.
@Suppress("AvoidMutableCollections", "AvoidVarsExceptWithDelegate")
private class NestedFingers(scope: CoroutineScope, private val touchSlop: () -> Float) {
    private val travelByPointer = mutableMapOf<PointerId, FingerTravel>()

    // What the fingers moved since the last frame. Compose handles a drag in a coroutine, but before the next frame.
    private val moves = mutableListOf<FingerMove>()
    private val forgetMoves = NextFrame(scope = scope, action = moves::clear)

    // Whether a finger that swiped lifted while another one still rests on the screen.
    var hasLifted = false
        private set

    fun track(change: PointerInputChange) {
        if (change.changedToDownIgnoreConsumed()) {
            travelByPointer[change.id] = FingerTravel()
            return
        }
        val travel = travelByPointer.getOrPut(change.id) { FingerTravel() }
        val deltaY = change.positionChangeIgnoreConsumed().y
        if (deltaY != 0f) {
            travel.move(deltaY)
            moves += FingerMove(travel = travel, change = change, deltaY = deltaY)
            forgetMoves.request()
        }
        if (change.changedToUpIgnoreConsumed()) {
            travelByPointer.remove(change.id)
            travel.isUp = true
            if (isSwipe(travel)) hasLifted = true
        }
    }

    // The drag that scrolled can be a little shorter than the finger's move, because it leaves out touch slop. Another
    // finger may have moved exactly that far, so moves that the content took come first.
    fun onScroll(deltaY: Float) {
        val likeliest = compareBy<FingerMove>(
            { !it.change.isConsumed },
            { abs(it.deltaY - deltaY) },
            { !it.travel.hasScrolled },
        )
        val travel = moves.minWithOrNull(likeliest)?.travel ?: return
        travel.hasScrolled = true
        if (travel.isUp && isSwipe(travel)) hasLifted = true
    }

    fun onSwipeEnd() {
        hasLifted = false
    }

    fun clear() {
        travelByPointer.clear()
        moves.clear()
        forgetMoves.cancel()
        hasLifted = false
    }

    // A finger that only rested or wobbled within slop can't be the one that swiped.
    private fun isSwipe(travel: FingerTravel): Boolean = travel.hasScrolled && travel.height >= touchSlop()
}

private val PointerEvent.isPan: Boolean
    get() = when (type) {
        PointerEventType.PanStart, PointerEventType.PanMove, PointerEventType.PanEnd -> true
        else -> false
    }

private fun PointerEvent.panOffsetsY(): List<Float> =
    changes.flatMap { change -> change.historical.map { it.panOffset.y } + change.panOffset.y }

private data class FingerMove(val travel: FingerTravel, val change: PointerInputChange, val deltaY: Float)

// How far up and down a finger went. Adding up its moves instead would turn the noise of a resting finger into travel,
// and comparing only where it set off and lifted would lose a swipe that turned around.
@Suppress("AvoidVarsExceptWithDelegate")
private class FingerTravel {
    private var y = 0f
    private var top = 0f
    private var bottom = 0f

    // Whether something inside the container scrolled up or down with this finger.
    var hasScrolled = false
    var isUp = false

    val height: Float get() = bottom - top

    fun move(deltaY: Float) {
        y += deltaY
        top = minOf(a = top, b = y)
        bottom = maxOf(a = bottom, b = y)
    }
}

internal sealed interface PanEvent {
    data object Start : PanEvent

    // How far something inside the container can scroll with one sample of the pan.
    data class Move(val deltaY: Float) : PanEvent

    data object End : PanEvent
}

internal enum class TouchPhase { None, Active, Lifted, Cancelled }

// Waits until a scroll that moves on every frame would have moved again.
internal suspend fun awaitSettled() {
    repeat(SETTLE_FRAMES) { withFrameNanos { } }
}

// Runs something at the next frame, once however often it was asked for. A drag or a pan that just moved has scrolled
// by then.
@Suppress("AvoidVarsExceptWithDelegate")
internal class NextFrame(private val scope: CoroutineScope, private val action: () -> Unit) {
    private var job: Job? = null

    fun request() {
        if (job != null) return
        job = scope.launch {
            withFrameNanos {
                job = null
                action()
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
