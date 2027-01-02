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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isFinite
import kotlin.math.ceil

// Choose which slots to place without removing them from the composition, so the keyboard never resets their state.
// Where the focus is gets read while measuring, so that it moving from one part to another measures the body again.
// The field that a pane keeps room for is looked up with the keyboard closed too: the answer depends on the one
// before it.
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
        val slots = listOf(top, action, bottom).map { it.singleOrNull() }
        val field = focus.editedField()
        val space = if (editing.hasKeyboard) {
            measureEditingSlots(
                slots = slots,
                constraints = slotConstraints,
                padding = paddingPx,
                gap = gapPx,
                edited = editedPart(
                    editing = editing,
                    field = field,
                    availableHeight = height,
                    stackedPaneFraction = stackedPaneFraction,
                    paneGap = paneGap,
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

// What the body gives room to before anything else while the keyboard is open. A pane with the focus keeps its
// height before the docked slots that don't have it are placed. With the focus outside the panes those slots come
// first, and the panes then take their floor of what is left before the padding and the gaps do. A single pane, or
// panes side by side, take up to the floor. Stacked panes take all of it or none: they share it after their gap, so
// less than what gives the larger one a touch target would cost the padding to show a strip of each.
private data class EditedPart(
    val slot: Int,
    val paneHeight: Int,
    val paneFloor: Int = 0,
    val isFloorWhole: Boolean = false,
)

private fun EditedPart.floorWithin(available: Int): Int =
    if (isFloorWhole && paneFloor > available) 0 else minOf(a = paneFloor, b = available)

private fun Density.editedPart(
    editing: ScaffoldEditing,
    field: ScaffoldEditor?,
    availableHeight: Int,
    stackedPaneFraction: Float?,
    paneGap: Dp,
): EditedPart {
    val focused = editing.focus.area
    val slot = DOCKED_AREAS.indexOf(focused)
    val gap = paneGap.roundToPx().coerceAtLeast(minimumValue = 0)
    val pane = focused?.pane
    if (pane == null) {
        val largerShare = stackedPaneFraction?.let { maxOf(a = it.toDouble(), b = 1.0 - it) }
        val floor = heightForPanes(editing.touchTarget.roundToPx().coerceAtLeast(0), largerShare, gap)
        return EditedPart(slot = slot, paneHeight = 0, paneFloor = floor.toInt(), isFloorWhole = largerShare != null)
    }

    // Keep at least the editing height, which a pane's focused page buttons keep too. A field taller than that keeps
    // its whole height while the body has that much to give. One that is taller than the body can't be shown whole
    // whatever is set aside for it, so it gets the editing height like any other, and the bars keep their places.
    val share = stackedPaneFraction?.let { if (pane == RisoPane.Primary) it.toDouble() else 1.0 - it }
    val editorHeight = editing.editorHeight.roundToPx()
    val wholeField = heightForPanes(maxOf(a = editorHeight, b = field?.height ?: 0), share, gap)
    val paneHeight = if (wholeField <= availableHeight) wholeField else heightForPanes(editorHeight, share, gap)
    return EditedPart(slot = slot, paneHeight = paneHeight.coerceAtMost(availableHeight.toDouble()).toInt())
}

// The height the panes need between them for one of them to get this height. Stacked panes share their height after
// the gap, so the pane gets it only when the two have that many times its share. The other pane's share doesn't
// count: a small pane that isn't being edited would otherwise take the room of every bar.
private fun heightForPanes(height: Int, stackedShare: Double?, gap: Int): Double =
    if (stackedShare == null) height.toDouble() else ceil(height / stackedShare) + gap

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
// they fit, so that Back stays available when it can, and set aside the ones that don't. What is left goes to the
// panes' floor, then to the padding, then to the gaps, and the rest to the panes.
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
    val paneFloor = edited.floorWithin(available)
    available -= paneFloor
    val verticalPadding = minOf(a = padding, b = available / 2)
    available -= verticalPadding * 2
    val measured = visible.map { placeable ->
        val slotGap = if (placeable != null && placeable.height > 0) minOf(a = gap, b = available) else 0
        available -= slotGap
        ScaffoldSlot(placeable, slotGap)
    }
    return ScaffoldSpace(
        slots = measured,
        padding = verticalPadding,
        paneHeight = edited.paneHeight + paneFloor + available,
    )
}
