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
// Where the focus is gets read while measuring, so that it moving from one part to another measures the body again.
@Composable
@Suppress("LongParameterList")
internal fun ScaffoldBody(
    contentWidth: Dp,
    editing: ScaffoldEditing,
    stackedPaneFraction: Float?,
    topBar: (@Composable () -> Unit)?,
    floatingActionButton: (@Composable () -> Unit)?,
    bottomBar: (@Composable () -> Unit)?,
    panes: @Composable () -> Unit,
) {
    val screenPadding = RisoTheme.layout.screenPadding
    val gap = RisoTheme.spacing.medium
    val paneGap = RisoTheme.layout.paneGap
    val focus = editing.focus
    Layout(
        contents = listOf(
            { if (topBar != null) DockedSlot(focus = focus, area = ScaffoldArea.TopBar, content = topBar) },
            panes,
            {
                if (floatingActionButton != null) {
                    DockedSlot(focus = focus, area = ScaffoldArea.Action, content = floatingActionButton)
                }
            },
            { if (bottomBar != null) DockedSlot(focus = focus, area = ScaffoldArea.BottomBar, content = bottomBar) },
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
        val editorPx = editing.editorHeight.roundToPx()
        val slots = listOf(top, action, bottom).map { it.singleOrNull() }
        val space = if (editorPx > 0) {
            measureEditingSlots(
                slots = slots,
                constraints = slotConstraints,
                padding = paddingPx,
                gap = gapPx,
                edited = editedPart(
                    focused = focus.area,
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

// A slot docked above or below the panes, which tells the scaffold while the focus is inside it. The action goes to
// the end of its slot, and a bar starts where the panes do.
@Composable
private fun DockedSlot(focus: ScaffoldFocus, area: ScaffoldArea, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.scaffoldFocus(focus = focus, area = area),
        contentAlignment = if (area == ScaffoldArea.Action) Alignment.CenterEnd else Alignment.TopStart,
    ) {
        content()
    }
}

// The docked slots in the order the body measures and places them.
private val DOCKED_AREAS = listOf(ScaffoldArea.TopBar, ScaffoldArea.Action, ScaffoldArea.BottomBar)

private fun Placeable.PlacementScope.placeScaffold(space: ScaffoldSpace, panes: Placeable, left: Int) {
    val (topSlot, actionSlot, bottomSlot) = threeSlots(space.slots)
    val paneTop = space.padding + topSlot.height
    val actionTop = paneTop + panes.height
    topSlot.placeable?.place(x = left, y = space.padding)
    panes.place(x = left, y = paneTop)
    actionSlot.placeable?.place(x = left, y = actionTop + actionSlot.gap)
    bottomSlot.placeable?.place(x = left, y = actionTop + actionSlot.height + bottomSlot.gap)
}

// What has the focus while the keyboard is open, which keeps its room before anything else does: the docked slot at
// this place among the slots, or the panes, with this height between them. No slot and no height when the focus is
// somewhere else.
private data class EditedPart(val slot: Int, val paneHeight: Int)

private fun editedPart(
    focused: ScaffoldArea?,
    editorHeight: Int,
    availableHeight: Int,
    stackedPaneFraction: Float?,
    paneGap: Int,
): EditedPart {
    val slot = DOCKED_AREAS.indexOf(focused)
    // With the focus outside the panes, they have no more claim on the height than with the keyboard closed. A pane
    // keeps the editing height for its page buttons too: without it, a bar could come back as they take the focus
    // from a field above them, and leave them no room.
    val pane = focused?.pane ?: return EditedPart(slot = slot, paneHeight = 0)
    // Stacked panes share their height after the gap, so the pane with the focus gets the editing height only when
    // the two have that many times its share between them. The other pane's share doesn't count: a small pane that
    // isn't being edited would otherwise take the room of every bar.
    val share = stackedPaneFraction?.let { if (pane == RisoPane.Primary) it.toDouble() else 1.0 - it }
    val bothPanes = if (share == null) editorHeight.toDouble() else ceil(editorHeight / share) + paneGap
    return EditedPart(slot = slot, paneHeight = bothPanes.coerceAtMost(availableHeight.toDouble()).toInt())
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

// With the keyboard open, give what's being edited its room first: the panes their editing height, or the docked slot
// with the focus all of its own, which it keeps even when nothing else fits. Then place the other slots in order while
// they fit, so that Back stays available when it can, and set aside the ones that don't.
@Suppress("AvoidVarsExceptWithDelegate")
private fun measureEditingSlots(
    slots: List<Measurable?>,
    constraints: Constraints,
    padding: Int,
    gap: Int,
    edited: EditedPart,
): ScaffoldSpace {
    var available = constraints.maxHeight - edited.paneHeight
    val editedSlot = slots.getOrNull(edited.slot)?.measure(constraints)
    available -= editedSlot?.height ?: 0
    val visible = slots.mapIndexed { index, slot ->
        if (index == edited.slot) {
            editedSlot
        } else {
            val placeable = slot?.run { measure(constraints).takeIf { it.height <= available } }
            available -= placeable?.height ?: 0
            placeable
        }
    }
    val verticalPadding = minOf(a = padding, b = available / 2)
    available -= verticalPadding * 2
    val measured = visible.map { placeable ->
        val slotGap = if (placeable != null && placeable.height > 0) minOf(a = gap, b = available) else 0
        available -= slotGap
        ScaffoldSlot(placeable, slotGap)
    }
    return ScaffoldSpace(slots = measured, padding = verticalPadding, paneHeight = edited.paneHeight + available)
}
