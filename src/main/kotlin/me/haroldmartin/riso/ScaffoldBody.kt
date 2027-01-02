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
        val slots = listOf(top, action, bottom).map { it.singleOrNull() }
        val space = if (editing.hasKeyboard) {
            measureEditingSlots(
                slots = slots,
                constraints = slotConstraints,
                padding = paddingPx,
                gap = gapPx,
                edited = editedPart(
                    editing = editing,
                    availableHeight = height,
                    stackedPaneFraction = stackedPaneFraction,
                    paneGap = paneGap,
                ),
            )
        } else {
            focus.recordBodyMeasure(hasKeyboard = false)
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
// first, and the panes then take their floor of what is left before the padding and the gaps do.
private data class EditedPart(val slot: Int, val paneHeight: Int, val paneFloor: (Int) -> Int = { 0 })

private fun Density.editedPart(
    editing: ScaffoldEditing,
    availableHeight: Int,
    stackedPaneFraction: Float?,
    paneGap: Dp,
): EditedPart {
    val focus = editing.focus
    val focused = focus.area
    val slot = DOCKED_AREAS.indexOf(focused)
    val gap = paneGap.roundToPx().coerceAtLeast(minimumValue = 0)
    val pane = focused?.pane
    if (pane == null) {
        focus.recordBodyMeasure(hasKeyboard = true)
        val touchTarget = editing.touchTarget.roundToPx().coerceAtLeast(0)
        return EditedPart(slot = slot, paneHeight = 0) { remaining ->
            unfocusedPaneFloor(
                touchTarget = touchTarget,
                available = remaining,
                primaryFraction = stackedPaneFraction,
                gap = gap,
            )
        }
    }

    // Keep at least the editing height, which a pane's focused page buttons keep too. A field taller than that keeps
    // its whole height while the body has that much to give. Otherwise use the editing height and let the bars fit
    // in the remaining room.
    val field = focus.editorIn(focused)
    val editorHeight = editing.editorHeight.roundToPx()
    val fieldHeight = field?.height ?: focus.pageButtonHeight
    val wholeField = fieldHeight.takeIf { it > editorHeight }?.let { height ->
        heightForPanes(
            height = height,
            available = availableHeight,
            primaryFraction = stackedPaneFraction,
            gap = gap,
            pane = pane,
        )
    }
    val paneHeight = wholeField
        ?: heightForPanes(
            height = editorHeight,
            available = availableHeight,
            primaryFraction = stackedPaneFraction,
            gap = gap,
            pane = pane,
        )
        ?: availableHeight
    focus.recordBodyMeasure(hasKeyboard = true, field = field, height = if (wholeField == null) 0 else fieldHeight)
    return EditedPart(slot = slot, paneHeight = paneHeight)
}

// A single pane or side-by-side panes can take part of a touch target. Stacked panes need enough to fit a whole
// target after their gap. When the panes share equally, keep both targets if they fit, even if one needs a pixel more.
private fun unfocusedPaneFloor(touchTarget: Int, available: Int, primaryFraction: Float?, gap: Int): Int {
    if (primaryFraction == null) return minOf(a = touchTarget, b = available)
    val both = if (primaryFraction == EQUAL_PANES) {
        heightForPanes(
            height = touchTarget,
            available = available,
            primaryFraction = primaryFraction,
            gap = gap,
            pane = RisoPane.Primary,
        )
    } else {
        null
    }
    return both
        ?: heightForPanes(
            height = touchTarget,
            available = available,
            primaryFraction = primaryFraction,
            gap = gap,
            pane = null,
        )
        ?: 0
}

// Find the least combined height that actually gives the chosen pane enough pixels. With no pane selected,
// either pane can meet the touch target. Each pane's share grows or stays the same as the total grows.
@Suppress("AvoidVarsExceptWithDelegate")
private fun heightForPanes(height: Int, available: Int, primaryFraction: Float?, gap: Int, pane: RisoPane?): Int? {
    if (primaryFraction == null) return height.takeIf { it <= available }

    fun fits(total: Int): Boolean {
        val split = splitPaneLength(total = total, gap = gap, primaryFraction = primaryFraction)
        val share = when (pane) {
            RisoPane.Primary -> split.primary
            RisoPane.Secondary -> split.secondary
            null -> maxOf(a = split.primary, b = split.secondary)
        }
        return share >= height
    }
    return if (fits(available)) {
        var low = height
        var high = available
        while (low < high) {
            val middle = low + (high - low) / 2
            if (fits(middle)) high = middle else low = middle + 1
        }
        low
    } else {
        null
    }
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
    val paneFloor = edited.paneFloor(available)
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
