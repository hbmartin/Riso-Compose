package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration

// Every scrollable has a nested scroll node, and all of those have the same key. Null if a Compose version stops making
// them traversable, and then the gesture has to assume that two fingers touch the same scrollable.
private val nestedScrollKey: Any? =
    (nestedScrollModifierNode(connection = object : NestedScrollConnection {}, dispatcher = null) as? TraversableNode)
        ?.traverseKey

// Tells the gesture about the scrollables inside a pane. Goes right inside the pane's scroll, without padding between
// them, so that the scroll's coordinates are the pane's.
internal fun Modifier.paneScrollables(gesture: PaneGesture): Modifier =
    nestedScroll(gesture.listScrolls) then PaneScrollablesNode.Element(gesture)

private fun Rect.expandedTo(minTouchTarget: Size): Rect {
    val padX = ((minTouchTarget.width - width) / 2f).coerceAtLeast(0f)
    val padY = ((minTouchTarget.height - height) / 2f).coerceAtLeast(0f)
    return Rect(left = left - padX, top = top - padY, right = right + padX, bottom = bottom + padY)
}

private fun LayoutCoordinates.clips(child: LayoutCoordinates, parent: LayoutCoordinates): Boolean {
    val before = localBoundingBoxOf(child)
    val after = parent.localBoundingBoxOf(child)
    val topLeft = parent.localPositionOf(sourceCoordinates = this, relativeToSource = before.topLeft)
    val bottomRight = parent.localPositionOf(sourceCoordinates = this, relativeToSource = before.bottomRight)
    val isClippedX = after.left > minOf(a = topLeft.x, b = bottomRight.x) + SCROLL_TOLERANCE ||
        after.right < maxOf(a = topLeft.x, b = bottomRight.x) - SCROLL_TOLERANCE
    val isClippedY = after.top > minOf(a = topLeft.y, b = bottomRight.y) + SCROLL_TOLERANCE ||
        after.bottom < maxOf(a = topLeft.y, b = bottomRight.y) - SCROLL_TOLERANCE
    return isClippedX || isClippedY
}

// Compose expands touch targets up to minimumTouchTargetSize based on unclipped size, and a clipping ancestor still
// admits touches within its own minimum touch target before blocking them when it is at least that large.
private fun LayoutCoordinates.touchBoundsOf(child: LayoutCoordinates, minTouchTarget: Size): Rect {
    val clipped = localBoundingBoxOf(child)
    if (clipped.isEmpty || !minTouchTarget.isSpecified) return clipped
    val unclipped = localBoundingBoxOf(sourceCoordinates = child, clipBounds = false)
    val expanded = unclipped.expandedTo(minTouchTarget)
    return if (clipped == unclipped) {
        expanded
    } else {
        generateSequence(child) { current ->
            current.parentCoordinates?.takeIf { current !== this }
        }.zipWithNext()
            .filter { (current, parent) -> current.clips(child = child, parent = parent) }
            .fold(expanded) { bounds, (current, _) ->
                val clipTouch = localBoundingBoxOf(sourceCoordinates = current, clipBounds = false)
                    .expandedTo(minTouchTarget)
                bounds.intersect(clipTouch)
            }
    }
}

// A finger beside a scrollable reaches it only through the scrollables around it, because those cut off what's outside
// them, and only if no other scrollable was under the finger.
private fun DelegatableNode.isReachable(under: List<DelegatableNode>, missed: Set<DelegatableNode>): Boolean {
    val around = buildSet {
        traverseAncestors(nestedScrollKey) { node ->
            add(node)
            true
        }
    }
    return around.none { it in missed } && around.containsAll(under)
}

@Suppress("AvoidVarsExceptWithDelegate")
private class PaneScrollablesNode(gesture: PaneGesture) :
    Modifier.Node(),
    CompositionLocalConsumerModifierNode,
    ScrollableLookup {
    private var gesture = gesture

    override fun onAttach() {
        gesture.scrollables = this
    }

    override fun onDetach() {
        if (gesture.scrollables === this) gesture.scrollables = null
    }

    override fun scrollablesAt(position: Offset): PressedScrollables? {
        val pane = if (isAttached) requireLayoutCoordinates().parentCoordinates else null
        if (nestedScrollKey == null || pane == null) return null
        val minTouchTarget = with(requireDensity()) {
            currentValueOf(LocalViewConfiguration).minimumTouchTargetSize.toSize()
        }
        val attached = buildList {
            traverseDescendants(nestedScrollKey) { node ->
                if (node.requireLayoutCoordinates().isAttached) add(node)
                TraverseDescendantsAction.ContinueTraversal
            }
        }
        val (under, others) = attached.partition { position in pane.localBoundingBoxOf(it.requireLayoutCoordinates()) }
        val (beside, missed) = others.partition {
            position in pane.touchBoundsOf(child = it.requireLayoutCoordinates(), minTouchTarget = minTouchTarget)
        }
        val missedSet = missed.toSet()
        return PressedScrollables(
            under = under.toSet(),
            beside = beside.filter { it.isReachable(under = under, missed = missedSet) }.toSet(),
        )
    }

    data class Element(private val gesture: PaneGesture) : ModifierNodeElement<PaneScrollablesNode>() {
        override fun create(): PaneScrollablesNode = PaneScrollablesNode(gesture)

        override fun update(node: PaneScrollablesNode) {
            if (node.gesture.scrollables === node) node.gesture.scrollables = null
            node.gesture = gesture
            gesture.scrollables = node
        }

        override fun InspectorInfo.inspectableProperties() {
            name = "paneScrollables"
        }
    }
}
