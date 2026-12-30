@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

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
// many frames. It turns one page if the scrollable was at its edge from the start. Otherwise it stops at that edge, so
// the page doesn't turn away from what just scrolled into view.
@Suppress("AvoidVarsExceptWithDelegate")
private class StepScrollTracker(private val target: SwipeTarget, private val scope: CoroutineScope) {
    private var state = StepScroll.None
    private var pan = PanState.None
    private var direction = 0f
    private var isPanScroll = false
    private var panJob: Job? = null

    // Runs while something other than a pan may still be scrolling, also when a pan moves in the meantime.
    private var resetJob: Job? = null

    // One trackpad pan is one scroll, also when it pauses or turns around.
    fun onPan(event: PanEvent) {
        // Only start fresh if no non-pan scroll is actively settling.
        if (event == PanEvent.Start && (isPanScroll || resetJob == null)) clearScroll()
        panJob?.cancel()
        panJob = null
        when (event) {
            PanEvent.End -> {
                pan = PanState.None
                if (state != StepScroll.None) scheduleReset()
            }

            PanEvent.Start -> {
                pan = PanState.Resting
            }

            PanEvent.Move -> {
                pan = PanState.Moving
                panJob = scope.launch {
                    withFrameNanos { }
                    if (pan == PanState.Moving) pan = PanState.Resting
                }
            }
        }
    }

    fun take(consumedY: Float, availableY: Float): Float {
        if (consumedY == 0f && availableY == 0f) return 0f
        val deltaY = if (availableY != 0f) availableY else consumedY
        if (isNewScroll(deltaY)) clear()
        if (pan == PanState.None || resetJob != null) scheduleReset()
        if (state == StepScroll.None) begin(consumedY = consumedY, availableY = availableY, deltaY = deltaY)
        return when {
            state == StepScroll.Turned -> availableY
            target.canSwipe(availableY) -> availableY
            else -> 0f
        }
    }

    // A pan scrolls right after it moves, so while it rests, this is something else: either a new scroll, or one that
    // was already running when the pan moved. The pan may even be over: Compose doesn't report its end to a container
    // that is no longer under the cursor.
    private fun isNewScroll(deltaY: Float): Boolean = when (pan) {
        PanState.None -> direction * deltaY < 0f
        PanState.Moving -> false
        PanState.Resting -> resetJob == null || direction * deltaY < 0f
    }

    fun clear() {
        clearScroll()
        panJob?.cancel()
        panJob = null
        pan = PanState.None
    }

    private fun clearScroll() {
        resetJob?.cancel()
        resetJob = null
        state = StepScroll.None
        direction = 0f
        isPanScroll = false
    }

    private fun scheduleReset() {
        resetJob?.cancel()
        resetJob = scope.launch {
            awaitSettled()
            // Keep state only while the pan that produced it is still active.
            if (pan == PanState.None || !isPanScroll) clearScroll() else resetJob = null
        }
    }

    private fun begin(consumedY: Float, availableY: Float, deltaY: Float) {
        val isTurn = consumedY == 0f && target.canSwipe(availableY)
        state = if (isTurn) StepScroll.Turned else StepScroll.Moved
        direction = sign(deltaY)
        isPanScroll = pan == PanState.Moving
        if (isTurn) target.turnPage(isForward = availableY < 0f)
    }
}

private enum class StepScroll { None, Moved, Turned }

private enum class PanState { None, Moving, Resting }
