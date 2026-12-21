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
import androidx.compose.runtime.SideEffect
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
 * A full-screen template: background, screen padding, one or two panes arranged by [RisoAdaptivePaneLayout], and an
 * optional action docked at the bottom end, below the panes, so pane content never sits underneath it. Each pane
 * stacks its children with [RisoSpacing.extraLarge] between them.
 *
 * By default each pane scrolls vertically by pages. Pass `false` for [scrollPanes] when a pane scrolls itself: both a
 * `LazyColumn` and a `Column` with [Modifier.risoVerticalScroll][risoVerticalScroll] need a bounded height (the latter
 * pages, while a `LazyColumn` keeps standard scrolling).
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
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    ScaffoldContent(
        primaryPane = primaryPane,
        modifier = modifier,
        layoutMode = layoutMode,
        activePane = activePane,
        scrollPanes = scrollPanes,
        paging = paging,
        pageButtons = pageButtons,
        floatingActionButton = floatingActionButton,
        secondaryPane = secondaryPane,
        pagingState = null,
        onPageTurn = {},
    )
}

/**
 * A [RisoScaffold] that exposes the position and navigation of each scrolling pane.
 * The state of a hidden or self-scrolling pane is unavailable.
 *
 * @param primaryPane The main pane's content.
 * @param pagingState The state and commands for the scaffold's panes. Remember one instance per scaffold.
 * @param modifier The modifier applied to the scaffold.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param scrollPanes Whether the scaffold handles scrolling within its panes.
 * @param paging How the scaffold's scrolling panes move.
 * @param pageButtons Whether to show paging buttons where there is room.
 * @param floatingActionButton The screen's docked action, or null for none.
 * @param onPageTurn Called after navigation reaches a different page in a pane.
 * @param secondaryPane The supporting pane's content, or null for a single pane.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoScaffold(
    primaryPane: @Composable () -> Unit,
    pagingState: RisoScaffoldPagingState,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    scrollPanes: Boolean = true,
    paging: RisoPaging = RisoPaging(),
    pageButtons: Boolean = true,
    floatingActionButton: (@Composable () -> Unit)? = null,
    onPageTurn: (RisoPageTurn) -> Unit = {},
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    ScaffoldContent(
        primaryPane = primaryPane,
        modifier = modifier,
        layoutMode = layoutMode,
        activePane = activePane,
        scrollPanes = scrollPanes,
        paging = paging,
        pageButtons = pageButtons,
        floatingActionButton = floatingActionButton,
        secondaryPane = secondaryPane,
        pagingState = pagingState,
        onPageTurn = onPageTurn,
    )
}

@Composable
@Suppress("LongParameterList")
private fun ScaffoldContent(
    primaryPane: @Composable () -> Unit,
    layoutMode: RisoLayoutMode,
    activePane: RisoPane,
    scrollPanes: Boolean,
    paging: RisoPaging,
    pageButtons: Boolean,
    floatingActionButton: (@Composable () -> Unit)?,
    pagingState: RisoScaffoldPagingState?,
    onPageTurn: (RisoPageTurn) -> Unit,
    modifier: Modifier = Modifier,
    secondaryPane: (@Composable () -> Unit)? = null,
) {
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
            RisoAdaptivePaneLayout(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = RisoTheme.layout.dialogMaxWidth)
                    .fillMaxWidth(),
                layoutMode = layoutMode,
                activePane = activePane,
                primaryPane = {
                    ScaffoldPane(
                        scroll = scrollPanes,
                        paging = paging,
                        pageButtons = pageButtons,
                        pane = RisoPane.Primary,
                        state = pagingState?.primary,
                        onPageTurn = onPageTurn,
                        content = primaryPane,
                    )
                },
                secondaryPane = secondaryPane?.let { pane ->
                    {
                        ScaffoldPane(
                            scroll = scrollPanes,
                            paging = paging,
                            pageButtons = pageButtons,
                            pane = RisoPane.Secondary,
                            state = pagingState?.secondary,
                            onPageTurn = onPageTurn,
                            content = pane,
                        )
                    }
                },
            )
            if (floatingActionButton != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .gapAboveUnlessEmpty(RisoTheme.spacing.medium),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    floatingActionButton()
                }
            }
        }
    }
}

// Puts a gap above the content, but only when the content takes up space, so an action slot that draws nothing
// doesn't shrink the panes. The content is measured first and the gap takes only the room left, so a short scaffold
// never squeezes the action below its own size.
private fun Modifier.gapAboveUnlessEmpty(gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val gapPx = when {
        placeable.height == 0 -> 0
        constraints.hasBoundedHeight -> gap.roundToPx().coerceAtMost(constraints.maxHeight - placeable.height)
        else -> gap.roundToPx()
    }.coerceAtLeast(0)
    layout(width = placeable.width, height = placeable.height + gapPx) { placeable.place(x = 0, y = gapPx) }
}
