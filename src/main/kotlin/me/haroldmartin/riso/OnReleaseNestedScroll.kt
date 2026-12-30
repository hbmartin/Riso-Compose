@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

// How much the sum of a pan's moves can differ from what it scrolled, in pixels.
private const val ROUNDING_ERROR = 0.01f

// Handles what a standard Compose scrollable inside an OnRelease container leaves over at its edge: keeps the container
// still during a drag and turns one page as soon as the finger lifts.
@Suppress("AvoidVarsExceptWithDelegate")
internal class OnReleaseNestedScroll(
    private val target: SwipeTarget,
    scope: CoroutineScope,
    private val touchSlop: () -> Float,
    private val flingThreshold: () -> Float,
) : NestedScrollConnection {
    private val step = StepScrollTracker(target = target, scope = scope)

    // How far the drag went past the nested scrollable's edge, and which way it first went there.
    private var spilledY = 0f
    private var spillDirection = 0f

    val touches = NestedTouches(
        scope = scope,
        touchSlop = touchSlop,
        onReset = {
            clearSpill()
            step.clear()
        },
        onPan = step::onPan,
    )

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val isDrag = source == NestedScrollSource.UserInput && touches.phase != TouchPhase.Cancelled
        if (isDrag) touches.onScroll(consumed.y + available.y)
        val takenY = when {
            !isDrag -> takeUnused(available.y)
            touches.phase == TouchPhase.None -> step.take(consumedY = consumed.y, availableY = available.y)
            else -> takeSpill(consumedY = consumed.y, availableY = available.y)
        }
        return Offset(x = 0f, y = takenY)
    }

    // Every drag ends here before its fling starts, also one without speed. Rows flung sideways and other scrollables'
    // flings while the finger is still down leave the spill alone.
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (available.x != 0f || !touches.isReleased) return Velocity.Zero
        val spill = spilledY
        val isTurn = target.canSwipe(spill) && isSwipe(spill = spill, velocityY = available.y)
        clearSpill()
        touches.onSwipeEnd()
        if (isTurn) target.turnPage(isForward = spill < 0f)
        // The scrollable is at its edge. Without this it would fling on unseen, and catch the next tap to stop.
        return if (isTurn) Velocity(x = 0f, y = available.y) else Velocity.Zero
    }

    // The scrollable keeps the first touch slop of a drag, so a short flick has to count by its speed. After turning
    // around, that slop pointed the other way, so the finger has to make up for it.
    private fun isSwipe(spill: Float, velocityY: Float): Boolean {
        val hasTurnedAround = spill * spillDirection < 0f
        val threshold = if (hasTurnedAround) touchSlop() * TURNAROUND_SLOPS else touchSlop()
        val isFlick = !hasTurnedAround && velocityY * spill > 0f && abs(velocityY) >= flingThreshold()
        return isFlick || abs(spill) >= threshold
    }

    private fun takeUnused(deltaY: Float): Float = if (target.canSwipe(deltaY)) deltaY else 0f

    private fun takeSpill(consumedY: Float, availableY: Float): Float {
        if (consumedY != 0f) clearSpill()
        // Moving back where there is no page undoes the spill and leaves the rest for the parents.
        val takenY = if (target.canSwipe(availableY)) availableY else undoing(moved = spilledY, deltaY = availableY)
        if (spillDirection == 0f) spillDirection = sign(takenY)
        spilledY += takenY
        return takenY
    }

    private fun clearSpill() {
        spilledY = 0f
        spillDirection = 0f
    }
}

// A wheel, a trackpad, a key or an accessibility service has no finger to wait for, and Compose spreads one scroll over
// many frames. A trackpad pan can scroll while something else still does, so each keeps its own state.
@Suppress("AvoidVarsExceptWithDelegate")
private class StepScrollTracker(target: SwipeTarget, private val scope: CoroutineScope) {
    private val panScroll = StepScroll(target)
    private val otherScroll = StepScroll(target)
    private var settling: Job? = null
    private var isPanning = false

    // How far a pan went up and down since the last frame. The two stay apart, because a scrollable adds up only the
    // samples it has room for.
    private var panUpY = 0f
    private var panDownY = 0f
    private val endPanFrame = NextFrame(scope = scope) {
        forgetPanMoves()
        if (!isPanning) panScroll.clear()
    }

    // One trackpad pan is one scroll, also when it pauses or turns around. Its last move can scroll after its end.
    fun onPan(event: PanEvent) {
        when (event) {
            PanEvent.Start -> {
                clearPan()
                isPanning = true
            }

            is PanEvent.Move -> {
                isPanning = true
                if (event.deltaY < 0f) panUpY += event.deltaY else panDownY += event.deltaY
                endPanFrame.request()
            }

            PanEvent.End -> {
                isPanning = false
                endPanFrame.request()
            }
        }
    }

    fun take(consumedY: Float, availableY: Float): Float {
        val scrolledY = consumedY + availableY
        return when {
            consumedY == 0f && availableY == 0f -> 0f
            isPanned(scrolledY) -> panScroll.take(consumedY = consumedY, availableY = availableY)
            else -> takeOther(consumedY = consumedY, availableY = availableY)
        }
    }

    fun clear() {
        settling?.cancel()
        settling = null
        otherScroll.clear()
        clearPan()
    }

    // A pan scrolls right after it moves, and never farther than that. A parent can take some of it first.
    private fun isPanned(scrolledY: Float): Boolean {
        val panY = if (scrolledY < 0f) panUpY else panDownY
        return panY != 0f && abs(scrolledY) <= abs(panY) + ROUNDING_ERROR
    }

    private fun takeOther(consumedY: Float, availableY: Float): Float {
        if (otherScroll.isReversedBy(consumedY + availableY)) otherScroll.clear()
        settling?.cancel()
        settling = scope.launch {
            awaitSettled()
            otherScroll.clear()
        }
        return otherScroll.take(consumedY = consumedY, availableY = availableY)
    }

    private fun clearPan() {
        endPanFrame.cancel()
        isPanning = false
        forgetPanMoves()
        panScroll.clear()
    }

    private fun forgetPanMoves() {
        panUpY = 0f
        panDownY = 0f
    }
}

// Turns one page if the scrollable was at its edge from the start. Otherwise it stops at that edge, so the page doesn't
// turn away from what just scrolled into view.
@Suppress("AvoidVarsExceptWithDelegate")
private class StepScroll(private val target: SwipeTarget) {
    private var state = StepState.None
    private var direction = 0f

    fun isReversedBy(deltaY: Float): Boolean = direction * deltaY < 0f

    fun take(consumedY: Float, availableY: Float): Float {
        if (state == StepState.None) begin(consumedY = consumedY, availableY = availableY)
        return if (state == StepState.Turned || target.canSwipe(availableY)) availableY else 0f
    }

    fun clear() {
        state = StepState.None
        direction = 0f
    }

    private fun begin(consumedY: Float, availableY: Float) {
        val isTurn = consumedY == 0f && target.canSwipe(availableY)
        state = if (isTurn) StepState.Turned else StepState.Moved
        direction = sign(consumedY + availableY)
        if (isTurn) target.turnPage(isForward = availableY < 0f)
    }
}

private enum class StepState { None, Moved, Turned }
