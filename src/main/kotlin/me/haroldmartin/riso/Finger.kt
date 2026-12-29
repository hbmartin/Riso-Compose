package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.DelegatableNode

// A finger on the pane. The scrollables are those it was pressed on (outermost first), or null if they aren't known.
// Those beside it are too short for a touch target, and can follow the finger if nothing else was under it.
@Suppress("AvoidVarsExceptWithDelegate")
internal class Finger(
    val pressOrder: Long,
    val scrollables: Set<DelegatableNode>?,
    val beside: Set<DelegatableNode> = emptySet(),
) {
    // All that the finger moved since it was pressed.
    var travel = Offset.Zero
        private set
    var isScrolling = false
        private set

    // True when this finger took over a lifted finger's drag on its own lift, without having scrolled itself.
    var isAssumed = false
        private set
    var isConsuming = false
        private set

    // Unknown for a finger that stopped a fling and hasn't moved.
    var isHorizontal: Boolean? = null
        private set
    var isHolding = false
        private set
    var hasMovedPane = false
        private set

    // The scrollable that reported this finger's scroll, and whether the latest scroll came through FlingSourceEffect.
    var scrollSource: DelegatableNode? = null
        private set
    var hasFlingSource = false
        private set
    var isDirect = false
        private set

    // The lifted fingers whose drags this one may have taken over, the latest last. It can have one from each
    // scrollable under it, and keeps them until it scrolls.
    var claims: List<Finger> = emptyList()

    // The scrollables whose drags of this finger have ended. They don't start another one with it.
    var endedSources: Set<DelegatableNode> = emptySet()
        private set

    // True when a drag of an unknown scrollable that this finger had, or may have taken over, has ended.
    var hasEndedUnknownSource = false
        private set

    // The fingers that were pressed before this one and have lifted since, the latest last.
    var handovers: List<Handover> = emptyList()
        private set
    var framesLifted = 0

    val isHeir: Boolean get() = claims.isNotEmpty()

    fun travelBy(delta: Offset) {
        travel += delta
    }

    fun outlast(other: Finger, pendingDelta: Offset = Offset.Zero) {
        if (pressOrder > other.pressOrder) {
            val baseline = travel + pendingDelta
            handovers += Handover(from = other, headStart = other.travel - baseline)
        }
    }

    // A lifted finger is still referred to by those that outlasted it, so it mustn't refer to earlier ones in turn.
    fun forgetHandovers() {
        handovers = emptyList()
    }

    fun endSource(source: DelegatableNode?) {
        if (source == null) hasEndedUnknownSource = true else endedSources += source
    }

    fun follow(scroll: PaneScroll, isConsuming: Boolean) {
        isScrolling = true
        isAssumed = false
        this.isConsuming = isConsuming
        isDirect = scroll.isDirect
        hasFlingSource = scroll.source != null
        // A list can get another overscroll effect during the drag, but its nested scroll node stays.
        if (scroll.source != null) scrollSource = pressedScrollable(scroll.source) ?: scroll.source
        if (scroll.delta != Offset.Zero) isHorizontal = scroll.delta.y == 0f
        if (scroll.isReachingPane) isHolding = true
        if (scroll.isPaneMoved) hasMovedPane = true
    }

    fun takeOver(other: Finger, isAssumed: Boolean = false) {
        claims = emptyList()
        val isAlreadyScrolling = isScrolling
        isScrolling = true
        isHolding = true
        this.isAssumed = isAssumed
        if (!isAlreadyScrolling) {
            isDirect = other.isDirect
            scrollSource = other.scrollSource
            hasFlingSource = other.hasFlingSource
        } else if (scrollSource == null) {
            scrollSource = other.scrollSource
        }
        if (isHorizontal == null) isHorizontal = other.isHorizontal
        if (other.hasMovedPane) hasMovedPane = true
    }

    fun letGo(endedSource: DelegatableNode? = null) {
        val sources = buildSet {
            endedSource?.let(::add)
            scrollSource?.let(::add)
            claims.mapNotNullTo(this, Finger::scrollSource)
        }
        endedSources += sources
        val hasEndedOwnUnknown = isScrolling && scrollSource == null && endedSource == null
        if (hasEndedOwnUnknown || claims.any { it.scrollSource == null }) hasEndedUnknownSource = true
        claims = emptyList()
        isScrolling = false
        isAssumed = false
        isConsuming = false
        isHorizontal = null
        isHolding = false
        hasMovedPane = false
        isDirect = false
        scrollSource = null
        hasFlingSource = false
    }

    // Compose passes the drag of a lifted finger to one that was pressed later on the same scrollable.
    fun canTakeOver(other: Finger): Boolean {
        val isEligible = pressOrder > other.pressOrder && !isScrolling
        return isEligible && (other.isDirect || isOnScrollableOf(other))
    }

    private fun isOnScrollableOf(other: Finger): Boolean {
        if (scrollables == null) return true
        val otherSource = other.scrollSource
        val isKnownInOther = otherSource != null && other.pressedScrollable(otherSource) != null
        return when {
            isKnownInOther -> otherSource.node.isAttached && pressedScrollable(otherSource) != null
            other.scrollables == null -> true
            else -> (scrollables + beside).any { it.node.isAttached && other.pressedScrollable(it) != null }
        }
    }

    // A finger that lifted while a later one stayed down, and how much further than the later one it had moved by then.
    data class Handover(val from: Finger, val headStart: Offset)
}
