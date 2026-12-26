// The template enums only exist to configure the templates in this file.
@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp

/** How an adaptive template arranges its panes. */
public enum class RisoLayoutMode {
    /** Two panes when the available size reaches the two-pane breakpoints, otherwise one. */
    Auto,

    /** One pane at a time: the active pane. */
    SinglePane,

    /** Both panes side by side. */
    TwoPane,
}

/** One content region of an adaptive template. */
public enum class RisoPane {
    /** The main pane, shown first. */
    Primary,

    /** The optional supporting pane. */
    Secondary,
}

/**
 * Shows one or two panes depending on [layoutMode] and the available size. The caller owns [activePane] and all
 * navigation state.
 *
 * A pane keeps all of its state while it stays on screen, including when the layout switches between one and two
 * panes. A pane hidden in single-pane mode leaves the composition: when it returns, state it kept with
 * `rememberSaveable` is restored, but state it kept with `remember` starts over. Hoist anything else a hidden pane
 * must keep. Passing `null` for [secondaryPane] removes the pane and discards its saved state, so the next secondary
 * pane starts fresh.
 *
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the layout.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param secondaryPane The secondary pane's content, or `null` for a single-pane layout.
 */
@Composable
public fun RisoAdaptivePaneLayout(
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    val paneStates = rememberSaveableStateHolder()
    val primaryContent = rememberMovablePaneContent(RisoPane.Primary, paneStates, primaryPane)
    val secondaryContent = rememberOptionalPaneContent(RisoPane.Secondary, paneStates, secondaryPane)
    if (secondaryPane == null) {
        // A removed slot isn't merely hidden: forget its state so the next secondary pane can't inherit it.
        SideEffect { paneStates.removeState(RisoPane.Secondary.name) }
    }
    BoxWithConstraints(modifier = modifier) {
        val resolvedMode = when {
            secondaryContent == null -> RisoLayoutMode.SinglePane

            layoutMode != RisoLayoutMode.Auto -> layoutMode

            maxWidth >= RisoTheme.layout.twoPaneBreakpoint &&
                maxHeight >= RisoTheme.layout.twoPaneMinimumHeight -> RisoLayoutMode.TwoPane

            else -> RisoLayoutMode.SinglePane
        }
        if (resolvedMode == RisoLayoutMode.TwoPane && secondaryContent != null) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(RisoTheme.layout.paneGap),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) { primaryContent() }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) { secondaryContent() }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                // Cap the width before filling it; filling first would fix the width and ignore the cap.
                Box(modifier = Modifier.widthIn(max = RisoTheme.layout.singlePaneMaxWidth).fillMaxWidth()) {
                    if (activePane == RisoPane.Primary || secondaryContent == null) {
                        primaryContent()
                    } else {
                        secondaryContent()
                    }
                }
            }
        }
    }
}

// Movable content keeps a pane's state while it moves between the one- and two-pane arrangements. The saveable state
// provider keeps its rememberSaveable state while it is hidden.
@Composable
private fun rememberMovablePaneContent(
    pane: RisoPane,
    paneStates: SaveableStateHolder,
    content: @Composable () -> Unit,
): @Composable () -> Unit {
    val contentState = rememberUpdatedState(content)
    return remember(paneStates) {
        movableContentOf {
            paneStates.SaveableStateProvider(pane.name) { contentState.value() }
        }
    }
}

@Composable
private fun rememberOptionalPaneContent(
    pane: RisoPane,
    paneStates: SaveableStateHolder,
    content: (@Composable () -> Unit)?,
): (@Composable () -> Unit)? {
    val contentState = rememberUpdatedState(content)
    return remember(paneStates, content != null) {
        content?.let {
            movableContentOf {
                paneStates.SaveableStateProvider(pane.name) { contentState.value?.invoke() }
            }
        }
    }
}

/**
 * A full-screen template: background, screen padding, one or two panes arranged by [RisoAdaptivePaneLayout], optional
 * bars above and below them, and an optional action docked at the bottom end. Everything has its own space, so pane
 * content never sits underneath a bar or the action, and turning a page redraws only the pane. Each pane stacks its
 * children with [RisoSpacing.extraLarge] between them.
 *
 * By default each pane scrolls vertically by pages. Pass `false` for [scrollPanes] when a pane scrolls itself: both a
 * `LazyColumn` and a `Column` with [Modifier.risoVerticalScroll][risoVerticalScroll] need a bounded height (the latter
 * pages, while a `LazyColumn` keeps standard scrolling). For a list that pages, use [RisoPagedColumn].
 *
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the scaffold.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param scrollPanes Whether the scaffold scrolls each pane vertically. When `false`, the panes get a bounded height
 * and handle their own scrolling, and [paging] and [pageButtons] have no effect.
 * @param paging How a scrolling pane moves by pages. Passing [RisoPaging.Disabled] disables paging keys and snapping,
 * while [pageButtons] stays controlled separately (by default the buttons still appear, and each moves one page
 * without snapping).
 * @param pageButtons Whether a scrolling pane shows previous and next page buttons at its bottom end. When the pane is
 * tall enough to keep at least [RisoLayoutTokens.minimumTouchTarget] of content above the buttons and wide enough to
 * fit them, the pane reserves room for them and shows them while its content overflows that remaining space; otherwise
 * it omits them and gives the content the full pane.
 * @param floatingActionButton The screen's main action, usually a [RisoFloatingActionButton], or `null` for none.
 * @param topBar What stays above the panes, usually a [RisoTopBar], or `null` for nothing.
 * @param bottomBar What stays at the bottom, below the action, such as a [RisoUndoBar], or `null` for nothing. It takes
 * no space while it draws nothing.
 * @param pagingState Observes the page each scrolling pane is on and turns pages, for a page indicator or your own
 * controls. Pass one of its panes to [RisoPageKeys] to turn pages with the device's page buttons.
 * @param onPageTurn Called each time the user or [pagingState] moves a scrolling pane to a different page, for example
 * to ask the device for a full refresh. It isn't called when the content or the pane's size change.
 * @param secondaryPane The secondary pane's content, or `null` for a single-pane screen.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoScaffold(
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    scrollPanes: Boolean = true,
    paging: RisoPaging = RisoPaging(),
    pageButtons: Boolean = true,
    floatingActionButton: (@Composable () -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    pagingState: RisoScaffoldPagingState = rememberRisoScaffoldPagingState(),
    onPageTurn: (RisoPageTurn) -> Unit = {},
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    val scaffoldPane = @Composable { pane: RisoPane, content: @Composable () -> Unit ->
        ScaffoldPane(
            pane = pane,
            scroll = scrollPanes,
            paging = paging,
            pageButtons = pageButtons,
            state = if (pane == RisoPane.Primary) pagingState.primary else pagingState.secondary,
            onPageTurn = onPageTurn,
            content = content,
        )
    }
    val isSinglePane = secondaryPane == null || layoutMode == RisoLayoutMode.SinglePane
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = RisoTheme.colors.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(RisoTheme.layout.screenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (topBar != null) ScaffoldBar(isAbovePanes = true, isSinglePane = isSinglePane, content = topBar)
            RisoAdaptivePaneLayout(
                modifier = Modifier
                    .weight(1f)
                    .scaffoldWidth(isSinglePane = isSinglePane),
                layoutMode = layoutMode,
                activePane = activePane,
                primaryPane = { scaffoldPane(RisoPane.Primary, primaryPane) },
                secondaryPane = secondaryPane?.let { content -> { scaffoldPane(RisoPane.Secondary, content) } },
            )
            if (floatingActionButton != null) {
                Box(
                    modifier = Modifier
                        .scaffoldWidth(isSinglePane = isSinglePane)
                        .gapUnlessEmpty(gap = RisoTheme.spacing.medium, isAbove = true),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    floatingActionButton()
                }
            }
            if (bottomBar != null) ScaffoldBar(isAbovePanes = false, isSinglePane = isSinglePane, content = bottomBar)
        }
    }
}

// The bars and docked action line up with the panes.
@Composable
@ReadOnlyComposable
private fun Modifier.scaffoldWidth(isSinglePane: Boolean): Modifier {
    val layout = RisoTheme.layout
    val cap = if (isSinglePane) {
        minOf(a = layout.dialogMaxWidth, b = layout.singlePaneMaxWidth)
    } else {
        layout.dialogMaxWidth
    }
    return widthIn(max = cap).fillMaxWidth()
}

@Composable
private fun ScaffoldBar(isAbovePanes: Boolean, isSinglePane: Boolean, content: @Composable () -> Unit) {
    val gap = RisoTheme.spacing.medium
    Box(
        modifier = Modifier
            .gapUnlessEmpty(gap = gap, isAbove = !isAbovePanes)
            .scaffoldWidth(isSinglePane = isSinglePane),
    ) {
        content()
    }
}

// Puts a gap above or below the content, but only when the content takes up space, so a slot that draws nothing
// doesn't shrink the panes. The content is measured first and the gap takes only the room left, so a short scaffold
// never squeezes the content below its own size.
private fun Modifier.gapUnlessEmpty(gap: Dp, isAbove: Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val gapPx = when {
        placeable.height == 0 -> 0
        constraints.hasBoundedHeight -> gap.roundToPx().coerceAtMost(constraints.maxHeight - placeable.height)
        else -> gap.roundToPx()
    }.coerceAtLeast(0)
    layout(width = placeable.width, height = placeable.height + gapPx) {
        placeable.place(x = 0, y = if (isAbove) gapPx else 0)
    }
}
