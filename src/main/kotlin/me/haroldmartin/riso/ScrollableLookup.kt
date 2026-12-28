package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset

// Finds the scrollables inside a pane.
internal fun interface ScrollableLookup {
    // The scrollables that a finger pressed at a position in the pane, or null if they can't be known.
    fun scrollablesAt(position: Offset): PressedScrollables?
}
