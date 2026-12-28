package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.DelegatableNode

// A finger on the pane. The scrollables are those it was pressed on, or null if they aren't known.
@Suppress("AvoidVarsExceptWithDelegate")
internal class Finger(private val pressOrder: Long, private val scrollables: Set<DelegatableNode>?) {
    var isScrolling = false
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

    private var isDirect = false

    fun follow(scroll: PaneScroll, isConsuming: Boolean) {
        isScrolling = true
        this.isConsuming = isConsuming
        isDirect = scroll.isDirect
        if (scroll.delta != Offset.Zero) isHorizontal = scroll.delta.y == 0f
        if (scroll.isReachingPane) isHolding = true
        if (scroll.isPaneMoved) hasMovedPane = true
    }

    fun takeOver(other: Finger) {
        inheritsFrom = null
        isScrolling = true
        isHolding = true
        isDirect = other.isDirect
        if (isHorizontal == null) isHorizontal = other.isHorizontal
        if (other.hasMovedPane) hasMovedPane = true
    }

    fun letGo() {
        inheritsFrom = null
        isScrolling = false
        isConsuming = false
        isHorizontal = null
        isHolding = false
        hasMovedPane = false
    }

    // The node can be any part of the scrollable, and its nested scroll node is the one that this finger knows.
    fun isOn(scrollable: DelegatableNode): Boolean = scrollables.orEmpty().any { it.node === scrollable.node }

    fun canFling(isHorizontal: Boolean?): Boolean =
        isHorizontal == null || this.isHorizontal == null || this.isHorizontal == isHorizontal

    // Compose passes the drag of a lifted finger to one that was pressed later on the same scrollable.
    fun canTakeOver(other: Finger): Boolean =
        pressOrder > other.pressOrder && !isScrolling && (other.isDirect || isOnScrollableOf(other))

    private fun isOnScrollableOf(other: Finger): Boolean {
        if (scrollables == null || other.scrollables == null) return true
        return scrollables.any { it in other.scrollables && it.node.isAttached }
    }
}
