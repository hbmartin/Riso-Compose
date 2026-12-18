// The template enums only exist to configure the templates in this file.
@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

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
 * optional action docked at the bottom end, below the panes, so pane content never sits underneath it.
 *
 * By default each pane scrolls vertically. Pass `false` for [scrollPanes] when a pane scrolls itself, for example with
 * a `LazyColumn`, which needs a bounded height.
 *
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the scaffold.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param scrollPanes Whether the scaffold scrolls each pane vertically. When `false`, the panes get a bounded height
 * and handle their own scrolling.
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
    floatingActionButton: (@Composable () -> Unit)? = null,
    secondaryPane: (@Composable () -> Unit)? = null,
) {
    val background = RisoTheme.colors.background
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = background,
    ) { innerPadding ->
        ProvideRisoBackdrop(fill = background) {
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
                    primaryPane = { ScaffoldPane(scroll = scrollPanes, content = primaryPane) },
                    secondaryPane = secondaryPane?.let { pane ->
                        {
                            ScaffoldPane(scroll = scrollPanes, content = pane)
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
}

@Composable
private fun ScaffoldPane(scroll: Boolean, content: @Composable () -> Unit) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (scroll) Modifier.verticalScroll(scrollState) else Modifier),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraLarge),
    ) {
        content()
    }
}

/**
 * A large outlined dialog with a title, one or two panes arranged by [RisoAdaptivePaneLayout], and end-aligned
 * dismiss and confirm actions, which wrap onto another line when they don't fit side by side.
 *
 * The dialog takes [RisoLayoutTokens.dialogWidthFraction] of the window's width, up to
 * [RisoLayoutTokens.dialogMaxWidth], and [RisoLayoutTokens.dialogHeightFraction] of its height. A tap outside its
 * outline calls [onDismissRequest]. The panes take the height the title and actions leave. When a small dialog can't
 * fit everything, the panes keep at least [RisoLayoutTokens.minimumTouchTarget] of height and the whole dialog scrolls,
 * so every action stays reachable.
 *
 * @param onDismissRequest Called when the user dismisses the dialog, including by tapping outside it.
 * @param title The dialog's title.
 * @param primaryPane The primary pane's content.
 * @param modifier The modifier applied to the dialog's outlined surface.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param secondaryPane The secondary pane's content, or `null` for a single pane.
 * @param confirmButton The confirm action, placed last.
 * @param dismissButton The dismiss action, placed before the confirm action.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoPickerDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
    confirmButton: @Composable RowScope.() -> Unit = {},
    dismissButton: @Composable RowScope.() -> Unit = {},
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The surface is the dialog's only content, so the window around it counts as outside the dialog.
        val layout = RisoTheme.layout
        RisoSurface(
            // Bound the size first, so the caller's modifier, even fillMaxSize(), works within the capped size and can
            // still ask for a smaller surface. The surface fills whatever room is left.
            modifier = Modifier
                .fractionOfWindow(
                    widthFraction = layout.dialogWidthFraction,
                    heightFraction = layout.dialogHeightFraction,
                    maxWidth = layout.dialogMaxWidth,
                )
                .then(modifier)
                .fillMaxSize(),
            borderWidth = RisoTheme.borders.strong,
        ) {
            PickerBody(
                title = title,
                panes = {
                    RisoAdaptivePaneLayout(
                        modifier = Modifier.fillMaxWidth(),
                        layoutMode = layoutMode,
                        activePane = activePane,
                        primaryPane = primaryPane,
                        secondaryPane = secondaryPane,
                    )
                },
                actions = {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(
                            space = RisoTheme.spacing.small,
                            alignment = Alignment.End,
                        ),
                        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
                    ) {
                        dismissButton()
                        confirmButton()
                    }
                },
            )
        }
    }
}

// The picker's title, panes and actions, top to bottom. The panes take the height the title and actions leave, but
// never less than a touch target. When a small dialog can't fit all three, the whole body scrolls instead, so the panes
// stay usable and every action stays reachable.
@Composable
private fun PickerBody(title: @Composable () -> Unit, panes: @Composable () -> Unit, actions: @Composable () -> Unit) {
    val gap = RisoTheme.spacing.medium
    val minimumPaneHeight = RisoTheme.layout.minimumTouchTarget
    Layout(
        contents = listOf(title, panes, actions),
        modifier = Modifier
            .fillMaxSize()
            .padding(gap)
            .verticalScroll(state = rememberScrollState(), overscrollEffect = null),
    ) { (titleNodes, paneNodes, actionNodes), constraints ->
        // The scroll leaves its viewport's height as the minimum. A title gets at most that height. The actions get
        // a finite height they never fill, so FlowRow drops none of their rows, yet a scroll inside one can measure.
        val viewport = constraints.minHeight
        val nodeConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val titlePlaceables = titleNodes.map { node -> node.measure(nodeConstraints.copy(maxHeight = viewport)) }
        val actionPlaceables = actionNodes.map { node -> node.measure(nodeConstraints.withFiniteHeight()) }
        val gapPx = gap.roundToPx()
        val gaps = gapPx * (titleNodes.size + paneNodes.size + actionNodes.size - 1).coerceAtLeast(0)
        val paneHeight = maxOf(
            a = viewport - gaps - (titlePlaceables + actionPlaceables).sumOf { placeable -> placeable.height },
            b = minimumPaneHeight.roundToPx(),
        )
        val paneConstraints = nodeConstraints.copy(minHeight = paneHeight, maxHeight = paneHeight)
        val placeables = titlePlaceables + paneNodes.map { node -> node.measure(paneConstraints) } + actionPlaceables
        val tops = placeables.runningFold(initial = 0) { top, placeable -> top + placeable.height + gapPx }
        val height = placeables.sumOf { placeable -> placeable.height } + gaps
        layout(width = constraints.maxWidth, height = constraints.constrainHeight(height)) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(x = 0, y = tops[index]) }
        }
    }
}

// Sizes to a fraction of the incoming bounds, capping the width at maxWidth. The fraction applies to the window, not
// to the capped width, which fillMaxWidth followed by widthIn could not express.
private fun Modifier.fractionOfWindow(widthFraction: Float, heightFraction: Float, maxWidth: Dp): Modifier =
    layout { measurable, constraints ->
        val width = constraints.constrainWidth(
            minOf(a = (constraints.maxWidth * widthFraction).roundToInt(), b = maxWidth.roundToPx()),
        )
        val height = constraints.constrainHeight((constraints.maxHeight * heightFraction).roundToInt())
        val placeable = measurable.measure(Constraints(maxWidth = width, maxHeight = height))
        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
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
