package me.haroldmartin.riso

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.takeOrElse

// How the panes on screen share the area they get.
internal enum class PaneArrangement {
    // One pane, as wide as the area lets it be.
    Single,

    // Both panes in a row, the primary pane at the start.
    SideBySide,

    // Both panes in a column, the primary pane on top.
    Stacked,
}

// The arrangement a layout mode means in an area of this size. One pane has nothing to share the area with. Panes a
// caller holds to a width have no more than that to share, however wide the area is, so Auto chooses from it.
internal fun RisoLayoutTokens.paneArrangement(
    layoutMode: RisoLayoutMode,
    hasSecondaryPane: Boolean,
    width: Dp,
    height: Dp,
    maxContentWidth: Dp,
): PaneArrangement = when {
    !hasSecondaryPane -> PaneArrangement.Single
    layoutMode == RisoLayoutMode.SinglePane -> PaneArrangement.Single
    layoutMode == RisoLayoutMode.TwoPane -> PaneArrangement.SideBySide
    layoutMode == RisoLayoutMode.Stacked -> PaneArrangement.Stacked
    else -> autoArrangement(width = min(a = width, b = maxContentWidth.takeOrElse { width }), height = height)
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
