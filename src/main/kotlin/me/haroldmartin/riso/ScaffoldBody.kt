@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
    val editorCheck = remember(focus) { ScaffoldEditorCheck() }
    editorCheck.Observe()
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
            editingSpace(
                slots = slots,
                constraints = slotConstraints,
                padding = paddingPx,
                gap = gapPx,
                editing = editing,
                primaryFraction = stackedPaneFraction,
                paneGap = paneGap.roundToPx().coerceAtLeast(0),
                editorCheck = editorCheck.takeUnless { isLookingAhead },
            )
        } else {
            if (!isLookingAhead) {
                editorCheck.clear()
                focus.recordBodyMeasure(hasKeyboard = false)
            }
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

@Suppress("LongParameterList")
private fun Density.editingSpace(
    slots: List<Measurable?>,
    constraints: Constraints,
    padding: Int,
    gap: Int,
    editing: ScaffoldEditing,
    primaryFraction: Float?,
    paneGap: Int,
    editorCheck: ScaffoldEditorCheck?,
): ScaffoldSpace {
    val focus = editing.focus
    val focused = focus.area
    val available = constraints.maxHeight
    val docked = EditingSlots(
        slots = slots,
        constraints = constraints,
        editedSlot = DOCKED_AREAS.indexOf(focused),
        padding = padding,
        gap = gap,
    )
    val pane = focused?.pane
    if (pane == null) {
        editorCheck?.clear()
        if (editorCheck != null) focus.recordBodyMeasure(hasKeyboard = true)
        val touchTarget = editing.touchTarget.roundToPx().coerceAtLeast(0)
        return docked.space(paneHeight = 0, floor = UnfocusedPaneFloor(touchTarget, primaryFraction, paneGap))
    }

    val field = focus.editorIn(focused)
    val layout = field?.let { editor ->
        ScaffoldEditorLayout(
            field = editor,
            constraints = constraints,
            primaryFraction = primaryFraction,
            paneGap = paneGap,
            padding = padding,
            slotGap = gap,
            dockedHeights = docked.heights,
        )
    }
    val editingHeight = editing.editorHeight.roundToPx()
    val minimum = heightForPanes(
        height = editingHeight,
        available = available,
        primaryFraction = primaryFraction,
        gap = paneGap,
        pane = pane,
    )
    // Always the height the field has now. A height kept from an earlier pane would hold the pane there.
    val fieldHeight = field?.height ?: focus.pageButtonHeight
    val whole = fieldHeight.takeIf { it > editingHeight }?.let { height ->
        heightForPanes(
            height = height,
            available = available,
            primaryFraction = primaryFraction,
            gap = paneGap,
            pane = pane,
        )
    }
    val smaller = docked.space(paneHeight = minimum ?: available)
    val full = whole?.let { docked.space(paneHeight = it, editorReservation = fieldHeight) } ?: smaller
    val chosen = editorCheck?.chooseSpace(layout = layout, full = full, smaller = smaller, pane = pane) ?: full
    if (editorCheck != null) {
        focus.recordBodyMeasure(hasKeyboard = true, field = field, height = chosen.editorReservation)
    }
    return chosen
}

// The field's height can take the room of a bar, or only of the padding and the gaps. Either is a reason to find
// out whether the height is the pane's to give: a pane that kept room for it would stay as tall as it was.
private fun ScaffoldEditorCheck.chooseSpace(
    layout: ScaffoldEditorLayout?,
    full: ScaffoldSpace,
    smaller: ScaffoldSpace,
    pane: RisoPane,
): ScaffoldSpace {
    val isTakingRoom = full.padding != smaller.padding || full.slots != smaller.slots
    if (layout == null || !isTakingRoom) {
        clear()
        return full
    }
    val smallerPane = focusedPaneHeight(
        total = smaller.paneHeight,
        primaryFraction = layout.primaryFraction,
        gap = layout.paneGap,
        pane = pane,
    )
    return if (triesSmallerPane(layout = layout, smallerPane = smallerPane)) smaller else full
}

private fun focusedPaneHeight(total: Int, primaryFraction: Float?, gap: Int, pane: RisoPane): Int {
    if (primaryFraction == null) return total
    val split = splitPaneLength(total = total, gap = gap, primaryFraction = primaryFraction)
    return if (pane == RisoPane.Primary) split.primary else split.secondary
}

// A single pane or side-by-side panes can take part of a touch target. Stacked panes need enough to fit a whole
// target after their gap. When the panes share equally, keep both targets if they fit, even if one needs a pixel more.
private data class UnfocusedPaneFloor(val touchTarget: Int, val primaryFraction: Float?, val gap: Int)

private fun unfocusedPaneFloor(floor: UnfocusedPaneFloor, available: Int): Int {
    val (touchTarget, primaryFraction, gap) = floor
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

private data class ScaffoldSpace(
    val slots: List<ScaffoldSlot>,
    val padding: Int,
    val paneHeight: Int,
    val editorReservation: Int = 0,
)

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

// Measure the focused docked slot first. Reuse the same placeables when comparing the room available for the editor.
private class EditingSlots(
    slots: List<Measurable?>,
    constraints: Constraints,
    private val editedSlot: Int,
    private val padding: Int,
    private val gap: Int,
) {
    private val height = constraints.maxHeight
    private val edited = slots.getOrNull(editedSlot)?.measure(constraints)
    private val placeables = slots.mapIndexed { index, slot ->
        if (index == editedSlot) edited else slot?.measure(constraints)
    }

    val heights: List<Int?> get() = placeables.map { it?.height }

    // Give what is being edited its room first. Then place the other slots in order while they fit. What is left goes
    // to the panes' floor, then to the padding and gaps, and the rest to the panes.
    @Suppress("AvoidVarsExceptWithDelegate")
    fun space(paneHeight: Int, floor: UnfocusedPaneFloor? = null, editorReservation: Int = 0): ScaffoldSpace {
        var available = height - paneHeight - (edited?.height ?: 0)
        val visible = placeables.mapIndexed { index, slot ->
            if (index == editedSlot) {
                slot
            } else {
                val placeable = slot?.takeIf { it.height <= available }
                available -= placeable?.height ?: 0
                placeable
            }
        }
        val paneFloor = floor?.let { unfocusedPaneFloor(it, available) } ?: 0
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
            paneHeight = paneHeight + paneFloor + available,
            editorReservation = editorReservation,
        )
    }
}
