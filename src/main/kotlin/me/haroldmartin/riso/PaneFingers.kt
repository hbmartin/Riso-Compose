package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity

// A scroll or a fling follows its finger's move or lift by a frame at most.
private const val MAX_FRAMES = 2

// Changes only the claims to that finger's drag, because another scrollable's drag may be waiting to be taken over too.
private fun Collection<Finger>.passClaims(from: Finger, to: Finger?) {
    filter { it.inheritsFrom === from }.forEach { it.inheritsFrom = to }
}

private fun List<Finger>.preferConfirmed(): Finger? = firstOrNull { !it.isAssumed } ?: firstOrNull()

private fun List<Finger>.preferConfirmedAndInnermost(scrollable: DelegatableNode): Finger? =
    firstOrNull { !it.isAssumed && it.isInnermostOn(scrollable) }
        ?: firstOrNull { !it.isAssumed }
        ?: firstOrNull { it.isInnermostOn(scrollable) }
        ?: firstOrNull()

private fun List<Finger>.findLiftedMatch(scrollable: DelegatableNode?, isHorizontal: Boolean?): Finger? {
    val matching = filter { it.isScrolling && it.canFling(isHorizontal) }
    return if (scrollable == null) {
        matching.filter { !it.hasReportedFlingSource }.preferConfirmed() ?: matching.preferConfirmed()
    } else {
        val onSource = matching.filter { it.isOn(scrollable) }
        if (onSource.isNotEmpty()) {
            onSource.preferConfirmedAndInnermost(scrollable)
        } else {
            matching.filter { it.hasUnknownScrollables }.preferConfirmed()
        }
    }
}

private fun List<Finger>.pickSourceLessCancelled(): Finger? = firstOrNull { it.isScrolling && !it.isHolding }
    ?: firstOrNull { it.isHolding }
    ?: firstOrNull()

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
                finger.takeOver(predecessor, isAssumed = true)
                liftedFingers -= predecessor
                // This finger may not have had the drag, so the other heirs keep their claim, now through this one.
                (pressed + lifted).passClaims(from = predecessor, to = finger)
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
        when {
            predecessor == null -> Unit
            finger.isHorizontal == true || !finger.canConfirm(predecessor) -> finger.inheritsFrom = null
            else -> finger.claimDragOf(predecessor)
        }
    }

    // Returns the drag that ended with a fling. One without a finger that just lifted ends a drag that was cancelled
    // under its finger, and has no velocity. The scrollable and axis come from FlingSource, if known.
    fun endDrag(
        velocity: Velocity,
        scrollable: DelegatableNode? = null,
        sourceIsHorizontal: Boolean? = null,
    ): EndedDrag? {
        val isZeroVelocity = velocity == Velocity.Zero
        val isHorizontal = when {
            velocity.y != 0f -> false
            velocity.x != 0f -> true
            else -> sourceIsHorizontal
        }
        val finger = liftedFingers.findLiftedMatch(scrollable = scrollable, isHorizontal = isHorizontal)
            ?: cancelledFinger(source = scrollable, isHorizontal = isHorizontal).takeIf { isZeroVelocity }
            ?: return null
        finger.inheritsFrom?.let { finger.claimDragOf(it) }
        val ended = EndedDrag(hasMovedPane = finger.hasMovedPane, isHorizontal = finger.isHorizontal ?: isHorizontal)
        if (finger.isHolding) pressed.passClaims(from = finger, to = null)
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

    // If the source is unknown, prefer scrollables that don't report a fling source, and guess that a finger that
    // holds the pane still does before falling back to holding fingers and then unconfirmed heirs.
    private fun cancelledFinger(source: DelegatableNode?, isHorizontal: Boolean?): Finger? {
        val active = pressed.filter { (it.isScrolling || it.inheritsFrom != null) && it.canFling(isHorizontal) }
        return if (source == null) {
            val withoutSource = active.filter { !it.hasReportedFlingSource }
            withoutSource.ifEmpty { active }.pickSourceLessCancelled()
        } else {
            val onSource = active.filter { it.isOn(source) }
            if (onSource.isNotEmpty()) {
                onSource.firstOrNull { it.isInnermostOn(source) } ?: onSource.firstOrNull()
            } else {
                active.filter { it.hasUnknownScrollables }.pickSourceLessCancelled()
            }
        }
    }

    // Only one finger has the drag, so the other heirs have none.
    private fun Finger.claimDragOf(predecessor: Finger) {
        takeOver(predecessor)
        liftedFingers -= predecessor
        pressed.passClaims(from = predecessor, to = null)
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
