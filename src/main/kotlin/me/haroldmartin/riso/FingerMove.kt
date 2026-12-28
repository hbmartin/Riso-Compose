package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.sign

// Positions are relative to each scrollable, so the same move can differ by a rounding error.
internal const val SCROLL_TOLERANCE = 0.01f

// A move of a finger on the pane whose scroll hasn't come yet, and how long ago it was.
@Suppress("AvoidVarsExceptWithDelegate")
internal class FingerMove(val finger: Finger, val delta: Offset, val isConsumed: Boolean) {
    var frames = 0

    // A scroll has only its scrollable's axis.
    fun isBy(scroll: Offset): Boolean = when {
        scroll.y != 0f -> abs(delta.y - scroll.y) < SCROLL_TOLERANCE
        scroll.x != 0f -> abs(delta.x - scroll.x) < SCROLL_TOLERANCE
        else -> delta.x == 0f || delta.y == 0f
    }

    fun isToward(scroll: Offset): Boolean = when {
        scroll.y != 0f -> delta.y.sign == scroll.y.sign
        scroll.x != 0f -> delta.x.sign == scroll.x.sign
        else -> false
    }
}

// The move that a scroll comes from. If the scroll names its scrollable, that is by a finger on it: first come those
// known to scroll it, then those that may, then those known to scroll something else, whose drag must have ended
// without a fling, and last those that were only pressed beside it. But a scrollable follows one finger, usually the
// first that was pressed on it, and consumes its moves. So a move that nothing consumed comes after all the others.
internal fun List<FingerMove>.findBehind(
    scroll: PaneScroll,
    fingers: List<Finger>,
    lastScrolled: Finger?,
): FingerMove? {
    val source = scroll.source ?: return findBy(delta = scroll.delta, lastScrolled = lastScrolled)
    // Every finger is on the pane, and an effect that is drawn apart from its scrollable tells nothing about fingers.
    val isAnywhere = scroll.isDirect || fingers.all { it.pressedScrollable(source) == null }
    val (beside, on) = filter { isAnywhere || it.finger.couldBeOn(source) }
        .partition { !isAnywhere && it.finger.isOnlyBeside(source) }
    val (known, others) = on.partition { it.finger.hasScrolled(source) }
    val (unknown, elsewhere) = others.partition { it.finger.hasUnknownScrollSource }
    val groups = listOf(known, unknown, elsewhere, beside)
    val consumed = groups.map { group -> group.filter { it.isConsumed } }
    return (consumed + groups)
        .firstNotNullOfOrNull { it.findBy(delta = scroll.delta, lastScrolled = lastScrolled) }
}

private fun List<FingerMove>.findBy(delta: Offset, lastScrolled: Finger?): FingerMove? {
    val consumed = filter { it.isConsumed }
    // Moves of the same length are told apart by their order. A scrollable catches up on all of its finger's moves at
    // once, and scrollables run in the order their fingers were pressed.
    val exact = consumed.filter { it.isBy(delta) }
    val match = exact.firstOrNull { it.finger === lastScrolled } ?: exact.firstOrNull()
    if (match != null) return match
    // The move that starts a drag scrolls by less, because part of it went into passing the touch slop.
    val toward = consumed.filter { it.isToward(delta) }
    return toward.firstOrNull { !it.finger.isScrolling }
        ?: toward.firstOrNull()
        // A scrollable of the caller's own may not consume moves.
        ?: filter { !it.isConsumed && it.isToward(delta) }.maxByOrNull { it.delta.getDistanceSquared() }
}
