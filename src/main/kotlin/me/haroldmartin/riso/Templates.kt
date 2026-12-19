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
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
 * so every action stays reachable. Each action is at least as tall as its content, so nothing in it clips, and the
 * dialog scrolls to any part that doesn't fit. An action that fills the height it's given gets the dialog's visible
 * height when its content is shorter. A scroll inside an action is as tall as its content, so the dialog scrolls it
 * instead, unless it can't report its height in advance, like a lazy list, which gets the visible height. Content that
 * reports an unbounded height without a finite minimum gets four times the visible height, and clips past it.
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
    confirmButton: @Composable () -> Unit = {},
    dismissButton: @Composable () -> Unit = {},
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
                    dismissButton()
                    confirmButton()
                },
            )
        }
    }
}

// The picker's title, panes and actions, top to bottom. The panes take the height the title and actions leave, but
// never less than a touch target. When a small dialog can't fit all three, the whole body scrolls instead, so the panes
// stay usable and every action stays reachable. The padding is laid out inside the scroll, so it scrolls with the
// content, the whole dialog height is the viewport, and a touch target fits in it even in a short dialog.
@Composable
private fun PickerBody(title: @Composable () -> Unit, panes: @Composable () -> Unit, actions: @Composable () -> Unit) {
    val gap = RisoTheme.spacing.medium
    val actionGap = RisoTheme.spacing.small
    val minimumPaneHeight = RisoTheme.layout.minimumTouchTarget
    Layout(
        contents = listOf(title, panes, actions),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(state = rememberScrollState(), overscrollEffect = null),
    ) { (titleNodes, paneNodes, actionNodes), constraints ->
        val gapPx = gap.roundToPx()
        // The scroll leaves its viewport's height, the height that shows, as the minimum. The title and actions are
        // measured against all of it, and the panes share what the padding leaves of it.
        val visible = constraints.minHeight
        val viewport = (visible - gapPx * 2).coerceAtLeast(minimumValue = 0)
        val width = (constraints.maxWidth - gapPx * 2).coerceAtLeast(minimumValue = 0)
        val titlePlaceables = titleNodes.map { node -> node.measureNaturally(width = width, visible = visible) }
        val actionLines = wrapActions(
            placeables = actionNodes.map { node -> node.measureNaturally(width = width, visible = visible) },
            width = width,
            gap = actionGap.roundToPx(),
        )
        // The actions count as one row, even when there are none, so the panes end the same gap above them.
        val gaps = gapPx * (titleNodes.size + paneNodes.size)
        val paneHeight = maxOf(
            a = viewport - gaps - titlePlaceables.sumOf { placeable -> placeable.height } - actionLines.height,
            b = minimumPaneHeight.roundToPx(),
        )
        val paneConstraints = Constraints(maxWidth = width, minHeight = paneHeight, maxHeight = paneHeight)
        val rows = titlePlaceables + paneNodes.map { node -> node.measure(paneConstraints) }
        val tops = rows.runningFold(initial = 0) { top, placeable -> top + placeable.height + gapPx }
        val actionsTop = gapPx + tops[rows.size]
        layout(
            width = constraints.maxWidth,
            height = constraints.constrainHeight(actionsTop + actionLines.height + gapPx),
        ) {
            rows.forEachIndexed { index, placeable -> placeable.placeRelative(x = gapPx, y = gapPx + tops[index]) }
            actionLines.placeables.forEachIndexed { index, placeable ->
                val offset = actionLines.offsets[index]
                placeable.placeRelative(x = gapPx + offset.x, y = actionsTop + offset.y)
            }
        }
    }
}

// Measures a title or an action as tall as its content, which the body scrolls to when it doesn't fit. Content that
// fills the height it's given gets the visible height, so it can't push the rest out of reach. A lazy list or
// BoxWithConstraints can't report its height, so it gets the visible height too. A height is usable when Constraints
// can hold it alongside the width. When the content's maximum height isn't usable, its minimum height is tried.
// Content that reports a finite height, just too tall to hold, gets the tallest height Constraints can hold: it still
// takes its real height, and a scroll inside it gets a finite bound. Content that reports no finite height at all gets
// a few screens of the visible height, enough for content a little taller than the dialog without composing every row
// of a lazy list or stretching a filling action over hundreds of screens.
private fun Measurable.measureNaturally(width: Int, visible: Int): Placeable {
    val tallest = Constraints.fitPrioritizingWidth(
        minWidth = 0,
        maxWidth = width,
        minHeight = 0,
        maxHeight = Constraints.Infinity - 1,
    )
    val maximum = maxIntrinsicHeightOrNull(width = width)
    val minimum = if (maximum != null && maximum > tallest.maxHeight) minIntrinsicHeightOrNull(width = width) else null
    val hasFiniteHeight = listOfNotNull(maximum, minimum).any { height -> height != Constraints.Infinity }
    val naturalHeight = when {
        maximum == null -> visible
        maximum <= tallest.maxHeight -> maximum
        minimum != null && minimum <= tallest.maxHeight -> minimum
        hasFiniteHeight -> tallest.maxHeight
        else -> (visible.toLong() * UNKNOWN_HEIGHT_SCREENS).coerceAtMost(tallest.maxHeight.toLong()).toInt()
    }
    return measure(tallest.copy(maxHeight = maxOf(a = visible, b = naturalHeight).coerceAtMost(tallest.maxHeight)))
}

// How many visible heights an action that reports no finite height gets.
private const val UNKNOWN_HEIGHT_SCREENS = 4

// Actions wrapped into lines: each line holds as many as fit side by side and is aligned to the end. The offsets are
// from the block's top start, and placeRelative mirrors them in a right-to-left layout.
private data class ActionLines(val placeables: List<Placeable>, val offsets: List<IntOffset>, val height: Int)

private fun wrapActions(placeables: List<Placeable>, width: Int, gap: Int): ActionLines {
    val lines = placeables.fold(initial = emptyList<List<Placeable>>()) { wrapped, placeable ->
        val line = wrapped.lastOrNull()
        if (line != null && line.sumOf { item -> item.width + gap } + placeable.width <= width) {
            wrapped.dropLast(1) + listOf(line + placeable)
        } else {
            wrapped + listOf(listOf(placeable))
        }
    }
    val lineTops = lines.runningFold(initial = 0) { top, line -> top + line.maxOf { item -> item.height } + gap }
    val offsets = lines.flatMapIndexed { lineIndex, line ->
        val lineWidth = line.sumOf { item -> item.width } + gap * (line.size - 1)
        val starts = line.runningFold(initial = width - lineWidth) { start, item -> start + item.width + gap }
        line.indices.map { index -> IntOffset(x = starts[index], y = lineTops[lineIndex]) }
    }
    val height = if (lines.isEmpty()) 0 else lineTops[lines.size] - gap
    return ActionLines(placeables = lines.flatten(), offsets = offsets, height = height)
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
