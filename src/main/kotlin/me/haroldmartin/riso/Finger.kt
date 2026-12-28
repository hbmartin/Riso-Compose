package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.DelegatableNode

// A finger on the pane. The scrollables are those it was pressed on (outermost first), or null if they aren't known.
@Suppress("AvoidVarsExceptWithDelegate")
internal class Finger(private val pressOrder: Long, private val scrollables: Set<DelegatableNode>?) {
    var isScrolling = false
        private set

    // True when this finger was promoted from inheritsFrom on lift without having scrolled itself.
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

    // The lifted finger whose drag this one may have taken over.
    var inheritsFrom: Finger? = null
    var framesLifted = 0

    // The scrollable that reported this finger's scroll, and whether the latest scroll came through FlingSourceEffect.
    private var scrollSource: DelegatableNode? = null
    private var hasFlingSource = false
    private var isDirect = false

    val hasUnknownScrollables: Boolean get() = scrollables == null
    val hasReportedFlingSource: Boolean
        get() = if (isScrolling) hasFlingSource else inheritsFrom?.hasFlingSource == true

    fun follow(scroll: PaneScroll, isConsuming: Boolean) {
        isScrolling = true
        isAssumed = false
        this.isConsuming = isConsuming
        isDirect = scroll.isDirect
        hasFlingSource = scroll.source != null
        if (scroll.source != null) scrollSource = scroll.source
        if (scroll.delta != Offset.Zero) isHorizontal = scroll.delta.y == 0f
        if (scroll.isReachingPane) isHolding = true
        if (scroll.isPaneMoved) hasMovedPane = true
    }

    fun takeOver(other: Finger, isAssumed: Boolean = false) {
        inheritsFrom = null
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

    fun letGo() {
        inheritsFrom = null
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

    // The node can be any part of the scrollable, and its nested scroll node is the one that this finger knows.
    fun isOn(scrollable: DelegatableNode): Boolean {
        val known = scrollSource ?: inheritsFrom?.scrollSource
        return if (known != null) {
            known.node === scrollable.node
        } else {
            scrollables.orEmpty().any { it.node === scrollable.node }
        }
    }

    // True when scrollable is the known source or the deepest scrollable under this finger.
    fun isInnermostOn(scrollable: DelegatableNode): Boolean {
        val known = scrollSource ?: inheritsFrom?.scrollSource
        return if (known != null) {
            known.node === scrollable.node
        } else {
            scrollables?.lastOrNull()?.node === scrollable.node
        }
    }

    fun canFling(isHorizontal: Boolean?): Boolean =
        isHorizontal == null || this.isHorizontal == null || this.isHorizontal == isHorizontal

    // A handed-over drag stays on the same scrollable, so a scroll from a different one cannot claim it.
    fun canConfirm(predecessor: Finger): Boolean {
        val ownSource = scrollSource
        val prevSource = predecessor.scrollSource
        return if (ownSource != null && prevSource != null) {
            ownSource.node === prevSource.node
        } else {
            isDirect == predecessor.isDirect
        }
    }

    // Compose passes the drag of a lifted finger to one that was pressed later on the same scrollable.
    fun canTakeOver(other: Finger): Boolean {
        val isEligible = pressOrder > other.pressOrder && !isScrolling && inheritsFrom == null
        return isEligible && (other.isDirect || isOnScrollableOf(other))
    }

    private fun isOnScrollableOf(other: Finger): Boolean {
        if (scrollables == null) return true
        val otherSource = other.scrollSource
        val isKnownInOther = otherSource != null && other.scrollables?.any { it.node === otherSource.node } == true
        return when {
            isKnownInOther -> otherSource.node.isAttached && scrollables.any { it.node === otherSource.node }
            other.scrollables == null -> true
            else -> scrollables.any { it in other.scrollables && it.node.isAttached }
        }
    }
}
