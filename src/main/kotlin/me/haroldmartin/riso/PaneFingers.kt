package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Velocity

// A scroll or a fling follows its finger's move or lift by a frame at most.
private const val MAX_FRAMES = 2

// Changes only the claims to that finger's drag, because another scrollable's drag may be waiting to be taken over too.
private fun Collection<Finger>.passClaims(from: Finger, to: Finger?) {
    filter { from in it.claims }.forEach { finger ->
        finger.claims = finger.claims.mapNotNull { if (it === from) to else it }.distinct()
    }
}

private fun Collection<Finger>.offerClaim(from: Finger) {
    if (!from.isHolding) return
    filter { it.canTakeOver(from) && from !in it.claims }.forEach { it.claims += from }
}

private fun List<Finger>.preferConfirmed(): Finger? = firstOrNull { !it.isAssumed } ?: firstOrNull()

private fun List<Finger>.preferOn(scrollable: DelegatableNode): Finger? = firstOrNull { it.hasScrolled(scrollable) }
    ?: firstOrNull { it.isInnermostOn(scrollable) }
    ?: firstOrNull { it.isPressedOn(scrollable) }
    ?: firstOrNull()

// A finger known to drag the scrollable comes first, even if it inherited the drag; assumed heirs only pressed beside
// it come after those on it, and non-heirs only pressed beside it come last because something else may have taken them.
private fun List<Finger>.preferConfirmedAndInnermost(scrollable: DelegatableNode): Finger? {
    val (scrolled, others) = partition { it.hasScrolled(scrollable) }
    val (besideAssumed, known) = scrolled.partition { it.isAssumed && it.isBeside(scrollable) }
    val (beside, on) = others.partition { it.isOnlyBeside(scrollable) }
    return listOf(known, besideAssumed, on, beside).firstNotNullOfOrNull { group ->
        group.filter { !it.isAssumed }.preferOn(scrollable) ?: group.preferOn(scrollable)
    }
}

private fun List<Finger>.findLiftedMatch(scrollable: DelegatableNode?, isHorizontal: Boolean?): Finger? {
    val matching = filter { it.isScrolling && it.canFling(isHorizontal) }
    return if (scrollable == null) {
        matching.filter { !it.hasReportedFlingSource }.preferConfirmed() ?: matching.preferConfirmed()
    } else {
        val onSource = matching.filter { it.isOn(scrollable) }
        if (onSource.isNotEmpty()) {
            onSource.preferConfirmedAndInnermost(scrollable)
        } else {
            matching.filter { it.scrollables == null }.preferConfirmed()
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

    fun press(id: PointerId, scrollables: Set<DelegatableNode>?, beside: Set<DelegatableNode> = emptySet()) {
        pressCount++
        pressedById[id] = Finger(pressOrder = pressCount, scrollables = scrollables, beside = beside)
    }

    fun liftAllBut(ids: List<PointerId>, deltas: Map<PointerId, Offset> = emptyMap()) {
        val lifted = (pressedById.keys - ids.toSet()).mapNotNull(pressedById::remove)
        for (finger in lifted) {
            pressedById.forEach { (id, remaining) ->
                remaining.outlast(other = finger, pendingDelta = deltas[id] ?: Offset.Zero)
            }
            finger.forgetHandovers()
            val claims = finger.claims
            val hasPendingMove = waitingMoves.any { it.finger === finger }
            val promoted = if (hasPendingMove) claims else claims.dropLast(1)
            // Every drag that this finger may have taken over ends with a fling of its own, so each needs a finger.
            // If a move is still waiting to scroll, keep the lifting finger itself free to confirm whichever drag ran.
            for (claim in promoted) {
                Finger(pressOrder = finger.pressOrder, scrollables = finger.scrollables, beside = finger.beside)
                    .lift(predecessor = claim, alongside = lifted)
            }
            finger.lift(predecessor = if (hasPendingMove) null else claims.lastOrNull(), alongside = lifted)
        }
    }

    fun move(id: PointerId, delta: Offset, isConsumed: Boolean, touchSlop: Float = 0f) {
        lastScrolled = null
        val finger = pressedById[id] ?: return
        finger.travelBy(delta)
        val isMoved = delta != Offset.Zero
        if (isConsumed || isMoved) {
            waitingMoves += FingerMove(
                finger = finger,
                delta = delta,
                isConsumed = isConsumed,
                travel = finger.travel,
                touchSlop = touchSlop,
            )
        }
        // A scrollable consumes every move of the finger it follows, so this one has lost its finger.
        val isLost = isMoved && !isConsumed
        if (isLost && (finger.isConsuming || finger.isHeir)) finger.letGo()
    }

    fun scroll(scroll: PaneScroll) {
        val move = waitingMoves
            .findBehind(scroll = scroll, fingers = pressed + liftedFingers, lastScrolled = lastScrolled)
            ?: return
        val finger = move.finger
        waitingMoves.subList(fromIndex = 0, toIndex = waitingMoves.indexOf(move) + 1)
            .removeAll { it.finger === finger }
        lastScrolled = finger
        finger.follow(scroll = scroll, isConsuming = move.isConsumed)
        val predecessor = if (finger.isHorizontal == true) null else finger.confirmedClaim()
        if (predecessor == null) finger.claims = emptyList() else finger.claimDragOf(predecessor)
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
        // An heir keeps its claims to the drags of other scrollables.
        val dragging = finger.endingClaim(scrollable = scrollable, isHorizontal = isHorizontal) ?: finger
        val ended = EndedDrag(
            hasMovedPane = dragging.hasMovedPane,
            isHorizontal = dragging.isHorizontal ?: isHorizontal,
        )
        // A finger that is still down when a lifted one's own drag ends may have moved to start a drag of its own.
        val heirs = (if (finger === dragging) liftedFingers else pressed + liftedFingers)
            .filter { dragging in it.claims }
        (pressed + liftedFingers).passClaims(from = dragging, to = null)
        // The moves of an heir to another drag or on another scrollable can still scroll that one.
        val source = scrollable ?: dragging.scrollSource
        val (stillHeirs, exHeirs) = heirs.partition { it.isHeir }
        val (outliving, spentHeirs) = exHeirs
            .partition { it.hasOtherScrollable(source = source, isDirect = dragging.isDirect) }
        val kept = (stillHeirs + outliving).toSet()
        waitingMoves.filter { it.finger in kept }.forEach { move ->
            move.outliveDrag(source = source, isDirectBlocked = move.finger.claims.none { it.isDirect })
        }
        val spent = spentHeirs.toSet() + dragging
        liftedFingers -= spent
        waitingMoves.removeAll { it.finger in spent }
        if (finger !== dragging) heirs.forEach { it.endSource(source) }
        dragging.letGo(endedSource = source)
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

    // If the source is unknown, the scrollable never reported one, because FlingSourceEffect names the end of every
    // drag whose scrolls it named. Guesses that a finger that holds the pane still does before falling back to holding
    // fingers and then unconfirmed heirs.
    private fun cancelledFinger(source: DelegatableNode?, isHorizontal: Boolean?): Finger? {
        val active = pressed.filter { (it.isScrolling || it.isHeir) && it.canFling(isHorizontal) }
        return if (source == null) {
            val withoutSource = active.filter { !it.hasReportedFlingSource }
            withoutSource.ifEmpty { active }.pickSourceLessCancelled()
        } else {
            val onSource = active.filter { it.isOn(source) }
            if (onSource.isNotEmpty()) {
                onSource.preferOn(source)
            } else {
                active.filter { it.scrollables == null }.pickSourceLessCancelled()
            }
        }
    }

    // Only one finger has the drag, so the other heirs have none. If this finger already lifted, younger pressed
    // fingers may still have taken over its drag.
    private fun Finger.claimDragOf(predecessor: Finger) {
        takeOver(predecessor)
        liftedFingers -= predecessor
        (pressed + liftedFingers).passClaims(from = predecessor, to = null)
        if (this in liftedFingers) pressed.offerClaim(this)
    }

    private fun Finger.lift(predecessor: Finger?, alongside: List<Finger>) {
        if (predecessor != null) {
            takeOver(predecessor, isAssumed = true)
            liftedFingers -= predecessor
            // This finger may not have had the drag, so the other heirs keep their claim, now through this one. One
            // that lifted before its last move scrolled is an heir too.
            (pressed + liftedFingers + alongside).passClaims(from = predecessor, to = this)
        }
        if (isScrolling || waitingMoves.any { it.finger === this }) liftedFingers += this
        // Until a fling shows that the drag ended, it may have passed to another finger.
        pressed.offerClaim(this)
    }

    data class EndedDrag(val hasMovedPane: Boolean, val isHorizontal: Boolean?)
}
