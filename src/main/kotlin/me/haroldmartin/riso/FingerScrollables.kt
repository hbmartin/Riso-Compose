package me.haroldmartin.riso

import androidx.compose.ui.node.DelegatableNode

// What a finger drags, as far as the pane can tell. A scrollable is given by any part of it, such as its overscroll
// effect's node.

// An heir hasn't scrolled, so its drags are those of the lifted fingers.
private val Finger.drags: List<Finger> get() = if (isHeir) claims else listOf(this)

internal val Finger.hasReportedFlingSource: Boolean get() = drags.all { it.hasFlingSource }

internal val Finger.hasUnknownScrollSource: Boolean get() = drags.any { it.scrollSource == null }

private fun Finger.isFrom(scrollable: DelegatableNode): Boolean = scrollSource?.node === scrollable.node

// True when the finger was pressed beside the scrollable and hasn't scrolled it, so something else may have the finger.
internal fun Finger.isOnlyBeside(scrollable: DelegatableNode): Boolean =
    isBeside(scrollable) && !hasScrolled(scrollable)

private fun Finger.matchesAxis(isHorizontal: Boolean?): Boolean =
    isHorizontal == null || this.isHorizontal == null || this.isHorizontal == isHorizontal

internal fun Finger.canFling(isHorizontal: Boolean?): Boolean = drags.any { it.matchesAxis(isHorizontal) }

// True when the finger's own scroll, or a drag that it may have taken over, came from the scrollable.
internal fun Finger.hasScrolled(scrollable: DelegatableNode): Boolean = drags.any { it.isFrom(scrollable) }

// True when an unknown scrollable may have passed its drag to the finger, or may have dragged it until that drag ended.
private val Finger.hasPossibleUnknownDrag: Boolean
    get() = hasEndedUnknownSource || claims.any { it.scrollSource == null }

// True when the scrollable drags the finger, may have passed its drag to it, or dragged it until that drag ended.
// Unknown scrollables can't be told apart, so the caller says whether it's enough that this may be one of those.
internal fun Finger.hasBeenDraggedBy(scrollable: DelegatableNode?, isPossibleEnough: Boolean): Boolean = when {
    scrollable != null -> hasScrolled(scrollable) || endedSources.any { it.node === scrollable.node }
    isPossibleEnough && hasPossibleUnknownDrag -> true
    else -> isScrolling
}

// A drag of an unknown scrollable can be of any that both this finger and its predecessor were pressed on or beside.
internal fun Finger.isOn(scrollable: DelegatableNode): Boolean {
    val isPossible = drags.any { it.scrollSource == null && it.couldBeOn(scrollable) } &&
        pressedScrollable(scrollable) != null
    return isPossible || hasScrolled(scrollable)
}

// True when the finger was pressed on or beside a scrollable other than the source of the drag that ended.
internal fun Finger.hasOtherScrollable(source: DelegatableNode?, isDirect: Boolean): Boolean {
    val all = scrollables ?: return false
    return when {
        isDirect -> (all + beside).isNotEmpty()
        source != null -> (all + beside).any { it.node !== source.node }
        else -> false
    }
}

// True when the scrollable is the known source or the deepest scrollable under the finger.
internal fun Finger.isInnermostOn(scrollable: DelegatableNode): Boolean {
    val isInnermost = scrollables?.lastOrNull()?.node === scrollable.node
    val isPossible = drags.any { it.scrollSource == null && it.couldBeOn(scrollable) } && isInnermost
    return isPossible || hasScrolled(scrollable)
}

// The lifted finger whose drag this finger's scroll carries on. A handed-over drag stays on the same scrollable, so a
// scroll from a different one can't claim it.
internal fun Finger.confirmedClaim(): Finger? {
    val source = scrollSource
    return source?.let { claims.lastOrNull { claim -> claim.isFrom(it) } }
        ?: claims.lastOrNull { claim ->
            val isUnknownSource = source == null || claim.scrollSource == null
            val isClaimEligible = source == null || isDirect || claim.couldBeOn(source)
            isUnknownSource && isClaimEligible && claim.isDirect == isDirect
        }
}

// The lifted finger whose drag ends when the scrollable flings under this finger, which hasn't scrolled since.
internal fun Finger.endingClaim(scrollable: DelegatableNode?, isHorizontal: Boolean?): Finger? {
    val eligible = claims.filter { it.matchesAxis(isHorizontal) }.ifEmpty { claims }
    val match = if (scrollable == null) {
        eligible.lastOrNull { !it.hasFlingSource }
    } else {
        eligible.lastOrNull { it.isFrom(scrollable) }
            ?: eligible.lastOrNull { it.scrollSource == null && (it.isDirect || it.couldBeOn(scrollable)) }
    }
    return match ?: eligible.lastOrNull()
}
