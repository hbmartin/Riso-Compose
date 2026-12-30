package me.haroldmartin.riso

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isFinite

// How the panes on screen share the area they get.
internal enum class PaneArrangement {
    // One pane, as wide as the area lets it be.
    Single,

    // Both panes in a row, the primary pane at the start.
    SideBySide,

    // Both panes in a column, the primary pane on top.
    Stacked,
}

// The arrangement a layout mode means in an area of this size. One pane has nothing to share the area with.
internal fun RisoLayoutTokens.paneArrangement(
    layoutMode: RisoLayoutMode,
    hasSecondaryPane: Boolean,
    width: Dp,
    height: Dp,
): PaneArrangement = when {
    !hasSecondaryPane -> PaneArrangement.Single
    layoutMode == RisoLayoutMode.SinglePane -> PaneArrangement.Single
    layoutMode == RisoLayoutMode.TwoPane -> PaneArrangement.SideBySide
    layoutMode == RisoLayoutMode.Stacked -> PaneArrangement.Stacked
    else -> autoArrangement(width = width, height = height)
}

private fun RisoLayoutTokens.autoArrangement(width: Dp, height: Dp): PaneArrangement {
    // An area that grows without limit has no height to compare with its width, so it never stacks.
    val isTallerThanWide = height.isFinite && height > width
    val hasRoomToStack = height >= stackedPaneBreakpoint && width >= stackedPaneMinimumWidth
    return when {
        isTallerThanWide && hasRoomToStack -> PaneArrangement.Stacked
        width >= twoPaneBreakpoint && height >= twoPaneMinimumHeight -> PaneArrangement.SideBySide
        else -> PaneArrangement.Single
    }
}
