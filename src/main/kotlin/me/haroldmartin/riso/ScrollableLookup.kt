package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.DelegatableNode

// Finds the scrollables inside a pane.
internal fun interface ScrollableLookup {
    // The scrollables at a position in the pane, or null if they can't be known.
    fun scrollablesAt(position: Offset): Set<DelegatableNode>?
}
