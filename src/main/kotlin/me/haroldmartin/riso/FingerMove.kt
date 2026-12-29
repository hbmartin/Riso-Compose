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

    // A drag starts with the finger's travel less the touch slop.
    private fun isStartOf(scroll: Offset): Boolean = when {
        finger.isScrolling || touchSlop <= 0f -> false
        scroll.y != 0f -> abs(travel.y - scroll.y - scroll.y.sign * touchSlop) < SCROLL_TOLERANCE
        scroll.x != 0f -> abs(travel.x - scroll.x - scroll.x.sign * touchSlop) < SCROLL_TOLERANCE
        else -> false
    }

    // The start of a drag whose last move also covers the scroll.
    fun isExactStart(scroll: Offset): Boolean = isStartOf(scroll) && isCovering(scroll)

    fun isExactly(scroll: Offset): Boolean = isExactStart(scroll) || isBy(scroll)

    // The start of a drag can be more than the finger's last move, if a control consumed the moves before and then let
    // go of the finger.
    fun isStartBeyondMove(scroll: Offset): Boolean = isStartOf(scroll) && !isCovering(scroll)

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

// The move that a scroll comes from. If the scroll names its scrollable, that is by a finger on it: first come those
// known to scroll it, then those that may, then those known to scroll something else, whose drag must have ended
// without a fling, and last those that were only pressed beside it. A scrollable follows one finger and consumes its
// moves by the scroll distance (or more on the move that passes touch slop), so closer consumed matches beat looser
// ones across groups, and unconsumed moves come last.
internal fun List<FingerMove>.findBehind(
    scroll: PaneScroll,
    fingers: List<Finger>,
    lastScrolled: Finger?,
): FingerMove? {
    val moves = filter { it.canBeBehind(scroll) }
    val source = scroll.source ?: return findBy(
        primary = listOf(moves),
        secondary = emptyList(),
        delta = scroll.delta,
        lastScrolled = lastScrolled,
    )
    // Every finger is on the pane, and an effect that is drawn apart from its scrollable tells nothing about fingers.
    val isAnywhere = scroll.isDirect || fingers.all { it.pressedScrollable(source) == null }
    val (beside, on) = moves.filter { isAnywhere || it.finger.couldBeOn(source) }
        .partition { !isAnywhere && it.finger.isOnlyBeside(source) }
    val (known, others) = on.partition { it.finger.hasScrolled(source) }
    val (unknown, elsewhere) = others.partition { it.finger.hasUnknownScrollSource }
    return findBy(
        primary = listOf(known, unknown, elsewhere),
        secondary = listOf(beside),
        delta = scroll.delta,
        lastScrolled = lastScrolled,
    )
}

// A finger beside the list whose travel and last move both fit the start of the drag beats a finger on a control inside
// the list whose travel or move only fits loosely.
private fun findBy(
    primary: List<List<FingerMove>>,
    secondary: List<List<FingerMove>>,
    delta: Offset,
    lastScrolled: Finger?,
): FingerMove? = primary.firstNotNullOfOrNull { it.findExactConsumed(delta = delta, lastScrolled = lastScrolled) }
    ?: secondary.firstNotNullOfOrNull { it.findExactStartConsumed(delta) }
    ?: primary.findLooseCoveringConsumed(delta)
    ?: secondary.findCoveringConsumed(delta = delta, lastScrolled = lastScrolled)
    ?: (primary + secondary).firstNotNullOfOrNull { it.findTowardConsumed(delta = delta, isCoveringOnly = false) }
    ?: (primary + secondary).firstNotNullOfOrNull { it.findTowardUnconsumed(delta = delta) }

private fun List<List<FingerMove>>.findCoveringConsumed(delta: Offset, lastScrolled: Finger?): FingerMove? =
    firstNotNullOfOrNull { it.findExactConsumed(delta = delta, lastScrolled = lastScrolled) }
        ?: findLooseCoveringConsumed(delta)

private fun List<List<FingerMove>>.findLooseCoveringConsumed(delta: Offset): FingerMove? =
    firstNotNullOfOrNull { moves -> moves.firstOrNull { it.isConsumed && it.isStartBeyondMove(delta) } }
        ?: firstNotNullOfOrNull { it.findTowardConsumed(delta = delta, isCoveringOnly = true) }

private fun List<FingerMove>.findExactStartConsumed(delta: Offset): FingerMove? =
    firstOrNull { it.isConsumed && it.isExactStart(delta) }

// Moves of the same length are told apart by their order. A scrollable catches up on all of its finger's moves at
// once, and scrollables run in the order their fingers were pressed.
private fun List<FingerMove>.findExactConsumed(delta: Offset, lastScrolled: Finger?): FingerMove? {
    val exact = filter { it.isConsumed && it.isExactly(delta) }
    return exact.firstOrNull { it.finger === lastScrolled } ?: exact.firstOrNull()
}

// The move that starts a drag scrolls by less, because part of it went into passing the touch slop.
private fun List<FingerMove>.findTowardConsumed(delta: Offset, isCoveringOnly: Boolean): FingerMove? {
    val toward = filter { it.isConsumed && if (isCoveringOnly) it.isCovering(delta) else it.isToward(delta) }
    return toward.firstOrNull { !it.finger.isScrolling } ?: toward.firstOrNull()
}

// A scrollable of the caller's own may not consume moves.
private fun List<FingerMove>.findTowardUnconsumed(delta: Offset): FingerMove? =
    filter { !it.isConsumed && it.isToward(delta) }.maxByOrNull { it.delta.getDistanceSquared() }
