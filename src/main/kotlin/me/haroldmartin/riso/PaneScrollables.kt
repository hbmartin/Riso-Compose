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

// Compose expands touch targets up to minimumTouchTargetSize based on unclipped size, so a short scrollable can receive
// drags that started slightly outside its layout bounds, but not past an edge where something around it cuts it off.
private fun LayoutCoordinates.touchBoundsOf(child: LayoutCoordinates, minTouchTarget: Size): Rect {
    val clipped = localBoundingBoxOf(child)
    if (clipped.isEmpty || !minTouchTarget.isSpecified) return clipped
    val unclipped = localBoundingBoxOf(sourceCoordinates = child, clipBounds = false)
    val padX = ((minTouchTarget.width - unclipped.width) / 2f).coerceAtLeast(0f)
    val padY = ((minTouchTarget.height - unclipped.height) / 2f).coerceAtLeast(0f)
    return Rect(
        left = if (clipped.left > unclipped.left) clipped.left else clipped.left - padX,
        top = if (clipped.top > unclipped.top) clipped.top else clipped.top - padY,
        right = if (clipped.right < unclipped.right) clipped.right else clipped.right + padX,
        bottom = if (clipped.bottom < unclipped.bottom) clipped.bottom else clipped.bottom + padY,
    )
}

// A finger beside a scrollable reaches it only through the scrollables around it, because those cut off what's outside
// them, and only if no other scrollable was under the finger.
private fun DelegatableNode.isReachable(under: List<DelegatableNode>, missed: List<DelegatableNode>): Boolean {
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
        return PressedScrollables(
            under = under.toSet(),
            beside = beside.filter { it.isReachable(under = under, missed = missed) }.toSet(),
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
