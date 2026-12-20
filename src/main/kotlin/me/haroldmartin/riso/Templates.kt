// The template enums only exist to configure the templates in this file.
@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import kotlinx.coroutines.launch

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
                        content = primaryPane,
                    )
                },
                secondaryPane = secondaryPane?.let { pane ->
                    {
                        ScaffoldPane(scroll = scrollPanes, paging = paging, pageButtons = pageButtons, content = pane)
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

@Composable
private fun ScaffoldPane(scroll: Boolean, paging: RisoPaging, pageButtons: Boolean, content: @Composable () -> Unit) {
    if (scroll) {
        PagedPane(paging = paging, pageButtons = pageButtons, content = content)
    } else {
        PaneColumn(modifier = Modifier.fillMaxSize(), content = content)
    }
}

@Composable
private fun PaneColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge)) {
        content()
    }
}

// The pane keeps room for its page buttons below the content, so it's measured once and the content never moves when
// the buttons appear. They're placed only while the content overflows; an unplaced button can't take focus. A pane too
// short to keep a touch target of content above them, or too narrow to fit both buttons, leaves them out.
@Composable
private fun PagedPane(paging: RisoPaging, pageButtons: Boolean, content: @Composable () -> Unit) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val keyHandler = remember(scrollState, scope) { PageKeyHandler(state = scrollState, scope = scope) }
    val overflowing = remember(scrollState) { derivedStateOf { scrollState.maxValue > 0 } }
    val gap = RisoTheme.spacing.small
    val minimumContent = RisoTheme.layout.minimumTouchTarget
    Layout(
        contents = listOf(
            {
                PaneColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .pagedVerticalScroll(state = scrollState, paging = paging, keyHandler = keyHandler),
                    content = content,
                )
            },
            {
                if (pageButtons) {
                    PageButtons(
                        state = scrollState,
                        paging = paging,
                        modifier = Modifier.pageKeys(state = scrollState, paging = paging, handler = keyHandler),
                    )
                }
            },
        ),
        modifier = Modifier
            .fillMaxSize()
            .onFocusChanged { if (!it.hasFocus) keyHandler.clearMovingKeys() },
    ) { (paneNodes, buttonNodes), constraints ->
        val buttons = buttonNodes.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val reserved = buttonReservation(
            buttonSpace = buttons.maxOfOrNull { it.height + gap.roundToPx() } ?: 0,
            constraints = constraints,
            minimumContent = minimumContent.roundToPx(),
            minimumWidth = (minimumContent * 2 + gap).roundToPx(),
        )
        // An unbounded height reaches the scroll unchanged, so it reports the usual error.
        val paneHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - reserved).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val panes = paneNodes.map { it.measure(constraints.copy(minHeight = 0, maxHeight = paneHeight)) }
        val width = constraints.constrainWidth(panes.maxOfOrNull { it.width } ?: 0)
        val height = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            panes.maxOfOrNull { it.height } ?: 0
        }
        layout(width = width, height = height) {
            panes.forEach { pane -> pane.placeRelative(x = 0, y = 0) }
            // Read derivedStateOf during placement so content growth while overflowing never remeasures.
            if (reserved > 0 && overflowing.value) {
                buttons.forEach { button -> button.placeRelative(x = width - button.width, y = height - button.height) }
            }
        }
    }
}

// The room kept below a pane for its page buttons, or none when the pane is too short or too narrow for them.
private fun buttonReservation(
    buttonSpace: Int,
    constraints: Constraints,
    minimumContent: Int,
    minimumWidth: Int,
): Int {
    val hasHeight = !constraints.hasBoundedHeight || constraints.maxHeight - buttonSpace >= minimumContent
    val hasWidth = !constraints.hasBoundedWidth || constraints.maxWidth >= minimumWidth
    return if (hasHeight && hasWidth) buttonSpace else 0
}

@Composable
private fun PageButtons(state: ScrollState, paging: RisoPaging, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val overlap = paging.overlapPx()
    val previousFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    var isPreviousFocused by remember { mutableStateOf(false) }
    var isNextFocused by remember { mutableStateOf(false) }
    val hasPrevious = state.canScrollBackward
    val hasNext = state.canScrollForward

    // Keep focus on the remaining enabled page button when reaching an end disables the focused one.
    if (isNextFocused && !hasNext && hasPrevious) {
        SideEffect { previousFocus.requestFocus() }
    } else if (isPreviousFocused && !hasPrevious && hasNext) {
        SideEffect { nextFocus.requestFocus() }
    }

    fun move(isForward: Boolean) {
        scope.launch { state.scrollTo(state.pageTarget(overlap = overlap, snap = paging.snap, isForward = isForward)) }
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        RisoIconButton(
            onClick = { move(isForward = false) },
            contentDescription = stringResource(R.string.riso_previous_page),
            modifier = Modifier
                .focusRequester(previousFocus)
                .onFocusChanged { isPreviousFocused = it.isFocused },
            enabled = hasPrevious,
        ) {
            RisoGlyph(glyph = RisoGlyphs.ArrowUp)
        }
        RisoIconButton(
            onClick = { move(isForward = true) },
            contentDescription = stringResource(R.string.riso_next_page),
            modifier = Modifier
                .focusRequester(nextFocus)
                .onFocusChanged { isNextFocused = it.isFocused },
            enabled = hasNext,
        ) {
            RisoGlyph(glyph = RisoGlyphs.ArrowDown)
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
