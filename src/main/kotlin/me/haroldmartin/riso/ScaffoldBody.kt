@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isFinite
import kotlin.math.ceil

// Choose which slots to place without removing them from the composition, so the keyboard never resets their state.
@Composable
@Suppress("LongParameterList")
internal fun ScaffoldBody(
    contentWidth: Dp,
    editorHeight: Dp,
    stackedPaneFraction: Float?,
    topBar: (@Composable () -> Unit)?,
    floatingActionButton: (@Composable () -> Unit)?,
    bottomBar: (@Composable () -> Unit)?,
    panes: @Composable () -> Unit,
) {
    val screenPadding = RisoTheme.layout.screenPadding
    val gap = RisoTheme.spacing.medium
    val paneGap = RisoTheme.layout.paneGap
    Layout(
        contents = listOf(
            { if (topBar != null) Box { topBar() } },
            panes,
            {
                if (floatingActionButton != null) {
                    Box(contentAlignment = Alignment.CenterEnd) { floatingActionButton() }
                }
            },
            { if (bottomBar != null) Box { bottomBar() } },
        ),
        modifier = Modifier.fillMaxSize().imePadding(),
    ) { measurables, constraints ->
        val (top, paneNodes, action) = threeSlots(measurables.dropLast(1))
        val bottom = checkNotNull(measurables.lastOrNull())
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val paneWidth = if (contentWidth.isFinite) minOf(a = width, b = contentWidth.roundToPx()) else width
        val slotConstraints = constraints.copy(minWidth = paneWidth, maxWidth = paneWidth, minHeight = 0)
        val paddingPx = screenPadding.roundToPx()
        val gapPx = gap.roundToPx()
        val editorPx = editorHeight.roundToPx()
        val slots = listOf(top, action, bottom).map { it.singleOrNull() }
        val space = if (editorPx > 0) {
            measureEditingSlots(
                slots = slots,
                constraints = slotConstraints,
                padding = paddingPx,
                gap = gapPx,
                paneHeight = editingPaneHeight(
                    editorHeight = editorPx,
                    availableHeight = height,
                    stackedPaneFraction = stackedPaneFraction,
                    paneGap = paneGap.roundToPx(),
                ),
            )
        } else {
            measureSlots(slots = slots, constraints = slotConstraints, padding = paddingPx, gap = gapPx)
        }
        val panesPlaceable = checkNotNull(paneNodes.singleOrNull()).measure(
            slotConstraints.copy(minHeight = space.paneHeight, maxHeight = space.paneHeight),
        )
        val left = Alignment.CenterHorizontally.align(
            size = paneWidth,
            space = width,
            layoutDirection = layoutDirection,
        )
        layout(width = width, height = height) { placeScaffold(space = space, panes = panesPlaceable, left = left) }
    }
}

private fun Placeable.PlacementScope.placeScaffold(space: ScaffoldSpace, panes: Placeable, left: Int) {
    val (topSlot, actionSlot, bottomSlot) = threeSlots(space.slots)
    val paneTop = space.padding + topSlot.height
    val actionTop = paneTop + panes.height
    topSlot.placeable?.place(x = left, y = space.padding)
    panes.place(x = left, y = paneTop)
    actionSlot.placeable?.place(x = left, y = actionTop + actionSlot.gap)
    bottomSlot.placeable?.place(x = left, y = actionTop + actionSlot.height + bottomSlot.gap)
}

private fun editingPaneHeight(
    editorHeight: Int,
    availableHeight: Int,
    stackedPaneFraction: Float?,
    paneGap: Int,
): Int {
    if (stackedPaneFraction == null) return minOf(a = editorHeight, b = availableHeight)
    // Reserve the editing height in either pane after the gap and the split, up to the available space.
    val smallestShare = minOf(a = stackedPaneFraction.toDouble(), b = 1.0 - stackedPaneFraction)
    val bothPanes = ceil(editorHeight / smallestShare) + paneGap
    return bothPanes.coerceAtMost(availableHeight.toDouble()).toInt()
}

private data class ScaffoldSlot(val placeable: Placeable?, val gap: Int) {
    val height: Int get() = (placeable?.height ?: 0) + gap
}

private data class ScaffoldSpace(val slots: List<ScaffoldSlot>, val padding: Int, val paneHeight: Int)

// With the keyboard closed, give each bar its usual space in order, then give the remainder to the panes.
@Suppress("AvoidVarsExceptWithDelegate")
private fun measureSlots(slots: List<Measurable?>, constraints: Constraints, padding: Int, gap: Int): ScaffoldSpace {
    var remaining = (constraints.maxHeight - padding * 2).coerceAtLeast(0)
    val measured = slots.map { slot ->
        val placeable = slot?.measure(constraints.copy(maxHeight = remaining))
        remaining -= placeable?.height ?: 0
        val slotGap = if (placeable != null && placeable.height > 0) minOf(a = gap, b = remaining) else 0
        remaining -= slotGap
        ScaffoldSlot(placeable, slotGap)
    }
    return ScaffoldSpace(slots = measured, padding = padding, paneHeight = remaining)
}

// Leave room for editing before placing optional controls. Keep the top bar first so Back is available when it fits.
@Suppress("AvoidVarsExceptWithDelegate")
private fun measureEditingSlots(
    slots: List<Measurable?>,
    constraints: Constraints,
    padding: Int,
    gap: Int,
    paneHeight: Int,
): ScaffoldSpace {
    var available = constraints.maxHeight - paneHeight
    val visible = slots.map { slot ->
        val placeable = slot?.run { measure(constraints).takeIf { it.height <= available } }
        available -= placeable?.height ?: 0
        placeable
    }
    val verticalPadding = minOf(a = padding, b = available / 2)
    available -= verticalPadding * 2
    val measured = visible.map { placeable ->
        val slotGap = if (placeable != null && placeable.height > 0) minOf(a = gap, b = available) else 0
        available -= slotGap
        ScaffoldSlot(placeable, slotGap)
    }
    return ScaffoldSpace(slots = measured, padding = verticalPadding, paneHeight = paneHeight + available)
}
