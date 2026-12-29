package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.DelegatableNode
import kotlin.math.abs
import kotlin.math.sign

// Positions are relative to each scrollable, so the same move can differ by a rounding error.
internal const val SCROLL_TOLERANCE = 0.01f

// A move of a finger on the pane whose scroll hasn't come yet, and how long ago it was. The travel is all that the
// finger moved since it was pressed, up to and with this move.
@Suppress("AvoidVarsExceptWithDelegate")
internal class FingerMove(
    val finger: Finger,
    val delta: Offset,
    val isConsumed: Boolean,
    private val travel: Offset,
    private val touchSlop: Float,
) {
    private val handovers = finger.handovers
    var frames = 0
    private var isDirectEnded = false
    private var endedSources: Set<DelegatableNode> = emptySet()

    // A drag that the finger may have taken over ended before this move scrolled. So the move was either lost with that
    // drag, or it belongs to another scrollable under the finger or another drag it still has a claim to.
    fun outliveDrag(source: DelegatableNode?, isDirectBlocked: Boolean) {
        if (isDirectBlocked) isDirectEnded = true
        if (source != null) endedSources += source
    }

    fun canBeBehind(scroll: PaneScroll): Boolean {
        val isBlockedDirect = isDirectEnded && scroll.isDirect
        val isOfEndedDrag = scroll.source != null && endedSources.any { it.node === scroll.source.node }
        return !isBlockedDirect && !isOfEndedDrag
    }

    // A scroll has only its scrollable's axis.
    private fun isBy(scroll: Offset): Boolean = when {
        scroll.y != 0f -> abs(delta.y - scroll.y) < SCROLL_TOLERANCE
        scroll.x != 0f -> abs(delta.x - scroll.x) < SCROLL_TOLERANCE
        else -> delta.x == 0f || delta.y == 0f
    }

    // A drag starts with the distance that its scrollable has seen, less the touch slop. A scrollable that has dragged
    // the finger before doesn't start again.
    private fun isStartOf(scroll: PaneScroll, isCertainOnly: Boolean = false): Boolean {
        val isDragged = finger.isScrolling ||
            finger.hasBeenDraggedBy(scrollable = scroll.source, isPossibleEnough = isCertainOnly)
        return !isDragged && touchSlop > 0f &&
            distancesSeen(scroll = scroll, isCertainOnly = isCertainOnly)
                .any { it.isStartOf(delta = scroll.delta, touchSlop = touchSlop) }
    }

    // A scrollable follows the finger that was pressed on it first. If that one lifts before a drag starts, it goes on
    // with the next one and keeps the distance so far.
    private fun distancesSeen(scroll: PaneScroll, isCertainOnly: Boolean): List<Offset> {
        val source = scroll.source
        val eligible = handovers.filter { (from) ->
            val isShared = scroll.isDirect ||
                if (source == null) finger.couldShareScrollable(from) else from.couldBeOn(source)
            isShared && !from.hasBeenDraggedBy(scrollable = source, isPossibleEnough = isCertainOnly)
        }
        return listOf(travel) + eligible.map { travel + it.headStart }
    }

    // The start of a drag whose last move also covers the scroll.
    fun isExactStart(scroll: PaneScroll): Boolean = isStartOf(scroll) && isCovering(scroll.delta)

    fun isExactly(scroll: PaneScroll): Boolean = isExactStart(scroll) || isBy(scroll.delta)

    // The start of a drag can be more than the finger's last move, if a control consumed the moves before and then let
    // go of the finger.
    fun isStartBeyondMove(scroll: PaneScroll): Boolean = isStartOf(scroll) && !isCovering(scroll.delta)

    // False when the move fits only if the scroll is by another unknown scrollable than an earlier drag of the finger.
    fun isCertainlyBy(scroll: PaneScroll): Boolean =
        isBy(scroll.delta) || isStartOf(scroll = scroll, isCertainOnly = true)

    fun isToward(scroll: Offset): Boolean = when {
        scroll.y != 0f -> delta.y.sign == scroll.y.sign
        scroll.x != 0f -> delta.x.sign == scroll.x.sign
        else -> false
    }

    // A drag's first scroll can be shorter than its move because part of the move went into passing touch slop.
    fun isCovering(scroll: Offset): Boolean = isToward(scroll) && when {
        scroll.y != 0f -> abs(delta.y) >= abs(scroll.y) - SCROLL_TOLERANCE
        scroll.x != 0f -> abs(delta.x) >= abs(scroll.x) - SCROLL_TOLERANCE
        else -> false
    }
}

private fun Offset.isStartOf(delta: Offset, touchSlop: Float): Boolean = when {
    delta.y != 0f -> abs(y - delta.y - delta.y.sign * touchSlop) < SCROLL_TOLERANCE
    delta.x != 0f -> abs(x - delta.x - delta.x.sign * touchSlop) < SCROLL_TOLERANCE
    else -> false
}

// The move that a scroll comes from. If the scroll names its scrollable, that is by a finger on it: first come those
// known to scroll it, then the heirs to its drag that were only pressed beside it, because something else may have
// them, then those that may scroll it, then those known to scroll something else, whose drag must have ended without a
// fling, and last those that were only pressed beside it. A scrollable follows one finger and consumes its moves by the
// scroll distance (or more on the move that passes touch slop), so closer consumed matches beat looser ones across
// groups, and unconsumed moves come last.
internal fun List<FingerMove>.findBehind(
    scroll: PaneScroll,
    fingers: List<Finger>,
    lastScrolled: Finger?,
): FingerMove? {
    val moves = filter { it.canBeBehind(scroll) }
    val source = scroll.source ?: return findBy(
        scrolled = emptyList(),
        others = listOf(moves),
        secondary = emptyList(),
        scroll = scroll,
        lastScrolled = lastScrolled,
    )
    // Every finger is on the pane, and an effect that is drawn apart from its scrollable tells nothing about fingers.
    val isAnywhere = scroll.isDirect || fingers.all { it.pressedScrollable(source) == null }
    val (beside, on) = moves.filter { isAnywhere || it.finger.couldBeOn(source) }
        .partition { !isAnywhere && it.finger.isOnlyBeside(source) }
    val (scrolled, others) = on.partition { it.finger.hasScrolled(source) }
    val (besideHeirs, known) = scrolled.partition { !isAnywhere && it.finger.isHeir && it.finger.isBeside(source) }
    val (unknown, elsewhere) = others.partition { it.finger.hasUnknownScrollSource }
    return findBy(
        scrolled = listOf(known, besideHeirs),
        others = listOf(unknown, elsewhere),
        secondary = listOf(beside),
        scroll = scroll,
        lastScrolled = lastScrolled,
    )
}

// A finger already dragging the list keeps its shortened scroll ahead of other fingers; a finger beside the list whose
// travel and last move both fit the start of the drag beats a finger on a control inside the list whose travel or move
// only fits loosely.
private fun findBy(
    scrolled: List<List<FingerMove>>,
    others: List<List<FingerMove>>,
    secondary: List<List<FingerMove>>,
    scroll: PaneScroll,
    lastScrolled: Finger?,
): FingerMove? {
    val primary = scrolled + others
    return scrolled.firstNotNullOfOrNull { it.findExactConsumed(scroll = scroll, lastScrolled = lastScrolled) }
        ?: scrolled.firstNotNullOfOrNull { moves ->
            moves.filter { it.finger.isScrolling }.findTowardConsumed(
                delta = scroll.delta,
                isCoveringOnly = true,
                preferScrolling = true,
                lastScrolled = lastScrolled,
            )
        }
        ?: others.firstNotNullOfOrNull { it.findExactConsumed(scroll = scroll, lastScrolled = lastScrolled) }
        ?: scrolled.firstNotNullOfOrNull { moves ->
            moves.findTowardConsumed(
                delta = scroll.delta,
                isCoveringOnly = true,
                preferScrolling = true,
                lastScrolled = lastScrolled,
            )
        }
        ?: secondary.firstNotNullOfOrNull { it.findExactStartConsumed(scroll) }
        ?: primary.findLooseCoveringConsumed(scroll)
        ?: secondary.findCoveringConsumed(scroll = scroll, lastScrolled = lastScrolled)
        ?: (primary + secondary)
            .firstNotNullOfOrNull { it.findTowardConsumed(delta = scroll.delta, isCoveringOnly = false) }
        ?: (primary + secondary).firstNotNullOfOrNull { it.findTowardUnconsumed(delta = scroll.delta) }
}

private fun List<List<FingerMove>>.findCoveringConsumed(scroll: PaneScroll, lastScrolled: Finger?): FingerMove? =
    firstNotNullOfOrNull { it.findExactConsumed(scroll = scroll, lastScrolled = lastScrolled) }
        ?: findLooseCoveringConsumed(scroll)

private fun List<List<FingerMove>>.findLooseCoveringConsumed(scroll: PaneScroll): FingerMove? =
    firstNotNullOfOrNull { it.findStartBeyondMoveConsumed(scroll) }
        ?: firstNotNullOfOrNull { it.findTowardConsumed(delta = scroll.delta, isCoveringOnly = true) }

private fun List<FingerMove>.findStartBeyondMoveConsumed(scroll: PaneScroll): FingerMove? =
    filter { it.isConsumed && it.isStartBeyondMove(scroll) }.preferCertain(scroll)

private fun List<FingerMove>.findExactStartConsumed(scroll: PaneScroll): FingerMove? =
    firstOrNull { it.isConsumed && it.isExactStart(scroll) }

private fun List<FingerMove>.preferCertain(scroll: PaneScroll): FingerMove? =
    firstOrNull { it.isCertainlyBy(scroll) } ?: firstOrNull()

// Moves of the same length are told apart by their order. A scrollable catches up on all of its finger's moves at
// once, and scrollables run in the order their fingers were pressed.
private fun List<FingerMove>.findExactConsumed(scroll: PaneScroll, lastScrolled: Finger?): FingerMove? {
    val exact = filter { it.isConsumed && it.isExactly(scroll) }
    return exact.firstOrNull { it.finger === lastScrolled } ?: exact.preferCertain(scroll)
}

// The move that starts a drag scrolls by less, because part of it went into passing the touch slop. When matching a
// finger already known to drag the scrollable, prefer the confirmed dragger over an unconfirmed heir.
private fun List<FingerMove>.findTowardConsumed(
    delta: Offset,
    isCoveringOnly: Boolean,
    preferScrolling: Boolean = false,
    lastScrolled: Finger? = null,
): FingerMove? {
    val toward = filter { it.isConsumed && if (isCoveringOnly) it.isCovering(delta) else it.isToward(delta) }
    return if (preferScrolling) {
        toward.firstOrNull { it.finger === lastScrolled }
            ?: toward.firstOrNull { it.finger.isScrolling }
            ?: toward.firstOrNull()
    } else {
        toward.firstOrNull { !it.finger.isScrolling } ?: toward.firstOrNull()
    }
}

// A scrollable of the caller's own may not consume moves.
private fun List<FingerMove>.findTowardUnconsumed(delta: Offset): FingerMove? =
    filter { !it.isConsumed && it.isToward(delta) }.maxByOrNull { it.delta.getDistanceSquared() }
