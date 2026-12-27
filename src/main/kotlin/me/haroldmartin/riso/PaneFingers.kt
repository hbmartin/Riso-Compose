package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity

// A scroll or a fling follows its finger's move or lift by a frame at most.
private const val MAX_FRAMES = 2

// The fingers on a pane, what each one drags, and the moves whose scrolls haven't come yet.
@Suppress("AvoidMutableCollections")
internal class PaneFingers {
    private val pressedById = linkedMapOf<PointerId, Finger>()
    private val liftedFingers = mutableListOf<Finger>()
    private val waitingMoves = mutableListOf<FingerMove>()

    @Suppress("AvoidVarsExceptWithDelegate")
    private var pressCount = 0L

    // The finger behind the latest scroll since the latest pointer event.
    @Suppress("AvoidVarsExceptWithDelegate")
    private var lastScrolled: Finger? = null

    val pressed: Collection<Finger> get() = pressedById.values

    // Fingers that lifted a moment ago, whose last scrolls and fling can still come.
    val lifted: List<Finger> get() = liftedFingers
    val moves: List<FingerMove> get() = waitingMoves

    operator fun contains(id: PointerId): Boolean = id in pressedById

    fun press(id: PointerId, scrollables: Set<DelegatableNode>?) {
        pressCount++
        pressedById[id] = Finger(pressOrder = pressCount, scrollables = scrollables)
    }

    fun liftAllBut(ids: List<PointerId>) {
        val lifted = (pressedById.keys - ids.toSet()).mapNotNull(pressedById::remove)
        for (finger in lifted) {
            val predecessor = finger.inheritsFrom
            if (predecessor != null) {
                finger.takeOver(predecessor)
                liftedFingers -= predecessor
                dropHeirsOf(predecessor)
                lifted.filter { it.inheritsFrom === predecessor }.forEach { it.inheritsFrom = null }
            }
            if (finger.isScrolling || waitingMoves.any { it.finger === finger }) liftedFingers += finger
            // Until a fling shows that the drag ended, it may have passed to another finger.
            if (finger.isHolding) pressed.filter { it.canTakeOver(finger) }.forEach { it.inheritsFrom = finger }
        }
    }

    fun move(id: PointerId, delta: Offset, isConsumed: Boolean) {
        lastScrolled = null
        val finger = pressedById[id] ?: return
        val isMoved = delta != Offset.Zero
        if (isConsumed || isMoved) waitingMoves += FingerMove(finger = finger, delta = delta, isConsumed = isConsumed)
        // A scrollable consumes every move of the finger it follows, so this one has lost its finger.
        val isLost = isMoved && !isConsumed
        if (isLost && (finger.isConsuming || finger.inheritsFrom != null)) finger.letGo()
    }

    fun scroll(scroll: PaneScroll) {
        val move = findMove(scroll.delta) ?: return
        val finger = move.finger
        waitingMoves.subList(fromIndex = 0, toIndex = waitingMoves.indexOf(move) + 1)
            .removeAll { it.finger === finger }
        lastScrolled = finger
        finger.follow(scroll = scroll, isConsuming = move.isConsumed)
        val predecessor = finger.inheritsFrom
        if (predecessor != null) {
            if (finger.isHorizontal == true) {
                finger.inheritsFrom = null
            } else {
                finger.takeOver(predecessor)
                liftedFingers -= predecessor
                dropHeirsOf(predecessor)
            }
        }
    }

    // Returns the drag that ended with a fling. One without a finger that just lifted ends a drag that was cancelled
    // under its finger, and has no velocity.
    fun endDrag(velocity: Velocity): EndedDrag? {
        val isHorizontal = when {
            velocity.y != 0f -> false
            velocity.x != 0f -> true
            else -> null
        }
        val finger = liftedFingers.firstOrNull { it.isScrolling && it.canFling(isHorizontal) }
            ?: cancelledFinger().takeIf { isHorizontal == null }
            ?: return null
        val ended = EndedDrag(hasMovedPane = finger.hasMovedPane, isHorizontal = finger.isHorizontal ?: isHorizontal)
        if (finger.isHolding) dropHeirsOf(finger)
        liftedFingers -= finger
        waitingMoves.removeAll { it.finger === finger }
        finger.letGo()
        return ended
    }

    fun age() {
        waitingMoves.forEach { it.frames++ }
        waitingMoves.removeAll { it.frames >= MAX_FRAMES }
        liftedFingers.forEach { it.framesLifted++ }
        liftedFingers.removeAll { it.framesLifted >= MAX_FRAMES }
    }

    fun clear() {
        pressedById.clear()
        liftedFingers.clear()
        waitingMoves.clear()
        lastScrolled = null
    }

    // When another scrollable cancels while one finger still holds the pane, don't drop the pane's hold.
    private fun cancelledFinger(): Finger? {
        val active = pressed.filter { it.isScrolling || it.inheritsFrom != null }
        return active.singleOrNull() ?: active.firstOrNull { it.isScrolling && !it.isHolding }
    }

    // Another scrollable's drag may be waiting to be taken over too.
    private fun dropHeirsOf(finger: Finger) {
        pressed.filter { it.inheritsFrom === finger }.forEach { it.inheritsFrom = null }
    }

    private fun findMove(delta: Offset): FingerMove? {
        val consumed = waitingMoves.filter { it.isConsumed }
        // Moves of the same length are told apart by their order. A scrollable catches up on all of its finger's moves
        // at once, and scrollables run in the order their fingers were pressed.
        val exact = consumed.filter { it.isBy(delta) }
        val match = exact.firstOrNull { it.finger === lastScrolled } ?: exact.firstOrNull()
        if (match != null) return match
        // The move that starts a drag scrolls by less, because part of it went into passing the touch slop.
        val toward = consumed.filter { it.isToward(delta) }
        return toward.firstOrNull { !it.finger.isScrolling }
            ?: toward.firstOrNull()
            // A scrollable of the caller's own may not consume moves.
            ?: waitingMoves
                .filter { !it.isConsumed && it.isToward(delta) }
                .maxByOrNull { it.delta.getDistanceSquared() }
    }

    data class EndedDrag(val hasMovedPane: Boolean, val isHorizontal: Boolean?)
}
