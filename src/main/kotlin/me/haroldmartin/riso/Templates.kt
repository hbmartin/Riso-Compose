// The template enums only exist to configure the templates in this file.
@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.takeOrElse

/** How an adaptive template arranges its panes. */
public enum class RisoLayoutMode {
    /**
     * Whichever arrangement suits the available area. An area that's taller than it is wide stacks the panes when it's
     * at least [RisoLayoutTokens.stackedPaneBreakpoint] high and [RisoLayoutTokens.stackedPaneMinimumWidth] wide.
     * Otherwise an area that's at least [RisoLayoutTokens.twoPaneBreakpoint] wide and
     * [RisoLayoutTokens.twoPaneMinimumHeight] high puts them side by side. Any other area shows one pane.
     *
     * The area is no wider than a `maxContentWidth` you pass, so panes held to a narrow width aren't put side by side
     * because the screen around them is wide. Set `stackedPaneBreakpoint = Dp.Infinity` to disable stacking.
     * Read [LocalRisoPaneArrangement] in panes or scaffold bars to react to the actual arrangement.
     */
    Auto,

    /** One pane at a time: the active pane. */
    SinglePane,

    /** Both panes side by side, the primary pane at the start. */
    TwoPane,

    /** Both panes stacked, the primary pane above the secondary pane. */
    Stacked,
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
 * A pane keeps all of its state, focus included, while it stays on screen, even when the layout switches between one
 * pane, two panes side by side and two stacked panes. A pane hidden in single-pane mode leaves the composition: when it
 * returns, state it kept with `rememberSaveable` is restored, but state it kept with `remember` starts over. Hoist
 * anything else a hidden pane must keep. Passing `null` for [secondaryPane] removes the pane and discards its saved
 * state, so the next secondary pane starts fresh.
 *
 * Two panes are separated by [RisoLayoutTokens.paneGap]. Side by side they are as tall as the layout, and stacked they
 * share its height. A single pane is as tall as its content.
 *
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the layout.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param primaryPaneFraction The primary pane's share of the length two panes divide between them: the width side by
 * side, or the height when stacked. The secondary pane gets the rest. Half by default.
 * @param maxContentWidth The widest the panes get together, centered in the layout. When unspecified, a pane with the
 * full width to itself, which is a single pane or either stacked pane, stops at [RisoLayoutTokens.singlePaneMaxWidth],
 * and panes side by side fill the layout. Pass [Dp.Infinity] to fill the layout in every arrangement.
 * [RisoLayoutMode.Auto] chooses the arrangement from a width you pass here, when the layout is wider than that.
 * @param secondaryPane The secondary pane's content, or `null` for a single-pane layout.
 * @throws IllegalArgumentException If [primaryPaneFraction] isn't more than 0 and less than 1, or [maxContentWidth]
 * isn't more than zero.
 */
@Composable
public fun RisoAdaptivePaneLayout(
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    primaryPaneFraction: Float = EQUAL_PANES,
    maxContentWidth: Dp = Dp.Unspecified,
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    requirePaneSizes(primaryPaneFraction = primaryPaneFraction, maxContentWidth = maxContentWidth)
    BoxWithConstraints(modifier = modifier) {
        val layout = RisoTheme.layout
        val arrangement = layout.paneArrangement(
            layoutMode = layoutMode,
            hasSecondaryPane = secondaryPane != null,
            width = maxWidth,
            height = maxHeight,
            maxContentWidth = maxContentWidth,
        )
        PaneLayout(
            arrangement = arrangement,
            activePane = activePane,
            primaryPaneFraction = primaryPaneFraction,
            maxWidth = maxContentWidth.takeOrElse {
                if (arrangement == PaneArrangement.SideBySide) Dp.Infinity else layout.singlePaneMaxWidth
            },
            primaryPane = primaryPane,
            secondaryPane = secondaryPane,
        )
    }
}

// The primary pane's share when two panes are the same size.
internal const val EQUAL_PANES: Float = 0.5f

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
 * [RisoLayoutMode.Auto] chooses the arrangement from the whole area inside the screen padding, bars and docked action
 * included, so a bar that appears never rearranges the panes. The bars and the docked action are as wide as the panes
 * are together.
 *
 * In an edge-to-edge window the scaffold ends at the soft keyboard the way it ends at the navigation bar, so the bars,
 * the docked action and the panes stay above the keyboard. The activity needs
 * `android:windowSoftInputMode="adjustResize"`, which is how its window learns the keyboard's size. The keyboard
 * shortens the panes without rearranging them: [RisoLayoutMode.Auto] chooses from the area without the keyboard, so
 * the pane that has the focused field can't leave. Insets a parent has consumed aren't applied again, so a parent
 * with `Modifier.consumeWindowInsets(WindowInsets.ime)` keeps the scaffold at its full height.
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
 * controls. Use [RisoPageKeys] only when overriding automatic routing.
 * @param onPageTurn Called each time the user or [pagingState] moves a scrolling pane to a different page, for example
 * to ask the device for a full refresh. It isn't called when the content or the pane's size change.
 * @param primaryPaneFraction The primary pane's share of the length two panes divide between them: the width side by
 * side, or the height when stacked. The secondary pane gets the rest. Half by default.
 * @param maxContentWidth The widest the bars, the panes together and the docked action get, centered in the screen.
 * When unspecified, panes side by side stop at [RisoLayoutTokens.dialogMaxWidth], and a pane with the full width to
 * itself, which is a single pane or either stacked pane, at [RisoLayoutTokens.singlePaneMaxWidth], or at
 * [RisoLayoutTokens.dialogMaxWidth] where that is narrower. Pass [Dp.Infinity] to fill the screen in every
 * arrangement. [RisoLayoutMode.Auto] chooses the arrangement from a width you pass here, when the screen is wider
 * than that.
 * @param pageKeyPane Fallback for unhandled page keys when both panes are visible and neither has focus. The other
 * pane gets them while this one has nothing to page.
 * @param secondaryPane The secondary pane's content, or `null` for a single-pane screen.
 * @throws IllegalArgumentException If [primaryPaneFraction] isn't more than 0 and less than 1, or [maxContentWidth]
 * isn't more than zero.
 */
@Composable
public fun RisoScaffold(
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    scrollPanes: Boolean = true,
    paging: RisoPaging = RisoTheme.paging,
    pageButtons: Boolean = true,
    floatingActionButton: (@Composable () -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    pagingState: RisoScaffoldPagingState = rememberRisoScaffoldPagingState(),
    onPageTurn: (RisoPageTurn) -> Unit = {},
    primaryPaneFraction: Float = EQUAL_PANES,
    maxContentWidth: Dp = Dp.Unspecified,
    pageKeyPane: RisoPane = activePane,
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    requirePaneSizes(primaryPaneFraction = primaryPaneFraction, maxContentWidth = maxContentWidth)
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = RisoTheme.colors.background,
    ) { innerPadding ->
        // The arrangement comes from the area the system bars leave, and the keyboard's inset is applied inside it, to
        // the body. So the keyboard shortens the panes and never changes which of them show. Material's Scaffold
        // doesn't consume the padding it hands out, and unconsumed it would be in the keyboard's inset a second time.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(RisoTheme.layout.screenPadding),
        ) {
            val arrangement = RisoTheme.layout.paneArrangement(
                layoutMode = layoutMode,
                hasSecondaryPane = secondaryPane != null,
                width = maxWidth,
                height = maxHeight,
                maxContentWidth = maxContentWidth,
            )
            val contentWidth = scaffoldContentWidth(arrangement = arrangement, maxContentWidth = maxContentWidth)
            CompositionLocalProvider(LocalResolvedArrangement provides arrangement) {
                ScaffoldBody(
                    contentWidth = contentWidth,
                    topBar = topBar,
                    floatingActionButton = floatingActionButton,
                    bottomBar = bottomBar,
                ) { paneModifier ->
                    PaneLayout(
                        arrangement = arrangement,
                        activePane = activePane,
                        pageKeyPane = pageKeyPane,
                        primaryPaneFraction = primaryPaneFraction,
                        maxWidth = contentWidth,
                        primaryPane = { scaffoldPane(RisoPane.Primary, primaryPane) },
                        secondaryPane = secondaryPane?.let { content -> { scaffoldPane(RisoPane.Secondary, content) } },
                        modifier = paneModifier,
                    )
                }
            }
        }
    }
}

// The widest the bars, the panes together and the docked action get, so that they line up.
@Composable
@ReadOnlyComposable
private fun scaffoldContentWidth(arrangement: PaneArrangement, maxContentWidth: Dp): Dp {
    val layout = RisoTheme.layout
    return maxContentWidth.takeOrElse {
        if (arrangement == PaneArrangement.SideBySide) {
            layout.dialogMaxWidth
        } else {
            minOf(a = layout.dialogMaxWidth, b = layout.singlePaneMaxWidth)
        }
    }
}

// The panes take the height the bars and the docked action leave, above the soft keyboard. They get their modifier
// from here because only a column's own scope can give out its remaining height.
@Composable
private fun ScaffoldBody(
    contentWidth: Dp,
    topBar: (@Composable () -> Unit)?,
    floatingActionButton: (@Composable () -> Unit)?,
    bottomBar: (@Composable () -> Unit)?,
    panes: @Composable (Modifier) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (topBar != null) ScaffoldBar(isAbovePanes = true, contentWidth = contentWidth, content = topBar)
        panes(Modifier.weight(1f).scaffoldWidth(contentWidth))
        if (floatingActionButton != null) {
            Box(
                modifier = Modifier
                    .scaffoldWidth(contentWidth)
                    .gapUnlessEmpty(gap = RisoTheme.spacing.medium, isAbove = true),
                contentAlignment = Alignment.CenterEnd,
            ) {
                floatingActionButton()
            }
        }
        if (bottomBar != null) ScaffoldBar(isAbovePanes = false, contentWidth = contentWidth, content = bottomBar)
    }
}

private fun Modifier.scaffoldWidth(contentWidth: Dp): Modifier =
    if (contentWidth.isFinite) widthIn(max = contentWidth).fillMaxWidth() else fillMaxWidth()

@Composable
private fun ScaffoldBar(isAbovePanes: Boolean, contentWidth: Dp, content: @Composable () -> Unit) {
    val gap = RisoTheme.spacing.medium
    Box(
        modifier = Modifier
            .gapUnlessEmpty(gap = gap, isAbove = !isAbovePanes)
            .scaffoldWidth(contentWidth),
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
