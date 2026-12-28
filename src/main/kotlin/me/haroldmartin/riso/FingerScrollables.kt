package me.haroldmartin.riso

import androidx.compose.ui.node.DelegatableNode

// What a finger drags, as far as the pane can tell. A scrollable is given by any part of it, such as its overscroll
// effect's node.

// An heir hasn't scrolled, so its drags are those of the lifted fingers.
private val Finger.drags: List<Finger> get() = if (isHeir) claims else listOf(this)

internal val Finger.hasReportedFlingSource: Boolean get() = drags.all { it.hasFlingSource }

internal fun Finger.pressedScrollable(scrollable: DelegatableNode): DelegatableNode? =
    scrollables?.firstOrNull { it.node === scrollable.node }

internal fun Finger.isPressedOn(scrollable: DelegatableNode): Boolean = pressedScrollable(scrollable) != null

private fun Finger.isFrom(scrollable: DelegatableNode): Boolean = scrollSource?.node === scrollable.node

// True when the finger's own scroll, or a drag that it may have taken over, came from the scrollable.
internal fun Finger.hasScrolled(scrollable: DelegatableNode): Boolean = drags.any { it.isFrom(scrollable) }

// A drag of an unknown scrollable can be of any that the finger was pressed on.
internal fun Finger.isOn(scrollable: DelegatableNode): Boolean {
    val isPossible = drags.any { it.scrollSource == null } && isPressedOn(scrollable)
    return isPossible || hasScrolled(scrollable)
}

// True when the scrollable is the known source or the deepest scrollable under the finger.
internal fun Finger.isInnermostOn(scrollable: DelegatableNode): Boolean {
    val isInnermost = scrollables?.lastOrNull()?.node === scrollable.node
    val isPossible = drags.any { it.scrollSource == null } && isInnermost
    return isPossible || hasScrolled(scrollable)
}

// The lifted finger whose drag this finger's scroll carries on. A handed-over drag stays on the same scrollable, so a
// scroll from a different one can't claim it.
internal fun Finger.confirmedClaim(): Finger? {
    val source = scrollSource
    return source?.let { claims.lastOrNull { claim -> claim.isFrom(it) } }
        ?: claims.lastOrNull { (source == null || it.scrollSource == null) && it.isDirect == isDirect }
}

// The lifted finger whose drag ends when the scrollable flings under this finger, which hasn't scrolled since.
internal fun Finger.endingClaim(scrollable: DelegatableNode?): Finger? {
    val match = if (scrollable == null) {
        claims.lastOrNull { !it.hasFlingSource }
    } else {
        claims.lastOrNull { it.isFrom(scrollable) } ?: claims.lastOrNull { it.scrollSource == null }
    }
    return match ?: claims.lastOrNull()
}
