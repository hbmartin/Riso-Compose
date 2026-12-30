@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.sign

// One notch of an ordinary wheel, less a little for rounding. A high-resolution wheel reports it in fractions.
private const val WHEEL_NOTCH = 0.99f

// How long a high-resolution wheel can rest before the next fraction starts a new notch.
private const val WHEEL_PAUSE_MILLIS = 500L

// How many times touch slop a pan can go toward a page before a sideways lean decides where it goes.
private const val LEAN_SLOPS = 2f

private val PointerEvent.isPanMoving: Boolean
    get() = type == PointerEventType.PanStart || type == PointerEventType.PanMove

// Turns one page for a notch of the mouse wheel, and for a two-finger pan on a trackpad when it ends.
internal fun Modifier.scrollPointers(target: SwipeTarget): Modifier = pointerInput(target) {
    val wheel = WheelTravel(target)
    val pan = PanTravel(target = target, touchSlop = { viewConfiguration.touchSlop })
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            when {
                event.type == PointerEventType.Scroll -> wheel.onScroll(event)
                event.isPanMoving -> pan.onMove(event)
                event.type == PointerEventType.PanEnd -> pan.onEnd(event)
            }
        }
    }
}

@Suppress("AvoidVarsExceptWithDelegate")
private class WheelTravel(private val target: SwipeTarget) {
    private var notches = 0f
    private var lastMillis = 0L

    fun onScroll(event: PointerEvent) {
        val changes = event.changes.filterNot { it.isConsumed }
        val deltaX = changes.sumOf { it.scrollDelta.x.toDouble() }.toFloat()
        val delta = changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
        if (abs(deltaX) > abs(delta) || !target.canSwipe(-delta)) {
            if (delta != 0f) notches = 0f
            return
        }
        val millis = changes.maxOf { it.uptimeMillis }
        val isContinued = notches * delta > 0f && millis - lastMillis <= WHEEL_PAUSE_MILLIS
        notches = if (isContinued) notches + delta else delta
        lastMillis = millis
        if (abs(notches) >= WHEEL_NOTCH) {
            // What goes past the notch counts toward the next one, but a single event never turns more than one page.
            notches = sign(delta) * ((abs(notches) - 1f).coerceAtLeast(0f) % 1f)
            target.turnPage(isForward = delta > 0f)
        }
        event.changes.forEach { it.consume() }
    }
}

// Unlike a finger, a pan has no touch slop to wait for: a parent that scrolls would take it at the first move.
@Suppress("AvoidVarsExceptWithDelegate")
private class PanTravel(private val target: SwipeTarget, private val touchSlop: () -> Float) {
    private var travel = Offset.Zero
    private var isTaken = false
    private var isLocked = false

    private val isVertical: Boolean get() = abs(travel.y) > abs(travel.x)

    // Just past touch slop toward a page, a pan that leans sideways may still straighten out, so sideways travel has to
    // lead by touch slop too. Farther on, any lead counts, or a diagonal pan would move nothing.
    private val isHorizontal: Boolean
        get() {
            val slop = touchSlop()
            val lead = abs(travel.x) - abs(travel.y)
            val isUndecided = abs(travel.y) in slop..<slop * LEAN_SLOPS && target.canSwipe(-travel.y)
            return if (isUndecided) lead >= slop else lead > 0f
        }

    fun onMove(event: PointerEvent) {
        // Something inside can still take the pan after it turns around, and then this container mustn't turn too. The
        // end doesn't show that: a Compose scrollable consumes it even at its edge.
        val isTakenInside = event.type == PointerEventType.PanMove && event.changes.any { it.isConsumed }
        if (event.type == PointerEventType.PanStart || isTakenInside) reset()
        travel = event.changes.filterNot { it.isConsumed }.fold(travel) { sum, change -> sum + change.totalPan() }
        if (isVertical && target.canSwipe(-travel.y)) isTaken = true
        if (isTaken && isVertical && abs(travel.y) >= touchSlop()) isLocked = true
        // Tiny initial vertical jitter before a horizontal pan shouldn't starve an enclosing horizontal scrollable. A
        // pan that went past touch slop vertically stays here when it comes back, or a parent would scroll with it.
        if (isHorizontal && !isLocked) isTaken = false
        if (isTaken) event.changes.forEach { it.consume() }
    }

    fun onEnd(event: PointerEvent) {
        onMove(event)
        val isTurn = isTaken && isVertical && abs(travel.y) >= touchSlop() && target.canSwipe(-travel.y)
        if (isTurn) target.turnPage(isForward = travel.y > 0f)
        reset()
    }

    private fun reset() {
        travel = Offset.Zero
        isTaken = false
        isLocked = false
    }
}

internal fun PointerInputChange.totalPan(): Offset = historical.fold(panOffset) { sum, past -> sum + past.panOffset }
