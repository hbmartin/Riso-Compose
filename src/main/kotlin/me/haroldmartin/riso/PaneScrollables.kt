package me.haroldmartin.riso

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo

// Every scrollable has a nested scroll node, and all of those have the same key. Null if a Compose version stops making
// them traversable, and then the gesture has to assume that two fingers touch the same scrollable.
private val nestedScrollKey: Any? =
    (nestedScrollModifierNode(connection = object : NestedScrollConnection {}, dispatcher = null) as? TraversableNode)
        ?.traverseKey

// Tells the gesture about the scrollables inside a pane. Goes right inside the pane's scroll, without padding between
// them, so that the scroll's coordinates are the pane's.
internal fun Modifier.paneScrollables(gesture: PaneGesture): Modifier =
    nestedScroll(gesture.listScrolls) then PaneScrollablesNode.Element(gesture)

@Suppress("AvoidVarsExceptWithDelegate")
private class PaneScrollablesNode(gesture: PaneGesture) :
    Modifier.Node(),
    ScrollableLookup {
    private var gesture = gesture

    override fun onAttach() {
        gesture.scrollables = this
    }

    override fun onDetach() {
        if (gesture.scrollables === this) gesture.scrollables = null
    }

    override fun scrollablesAt(position: Offset): Set<DelegatableNode>? {
        val pane = if (isAttached) requireLayoutCoordinates().parentCoordinates else null
        if (nestedScrollKey == null || pane == null) return null
        return buildSet {
            traverseDescendants(nestedScrollKey) { node ->
                val coordinates = node.requireLayoutCoordinates()
                if (coordinates.isAttached && position in pane.localBoundingBoxOf(coordinates)) add(node)
                TraverseDescendantsAction.ContinueTraversal
            }
        }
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
