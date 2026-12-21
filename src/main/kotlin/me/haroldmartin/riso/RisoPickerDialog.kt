package me.haroldmartin.riso

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth

/**
 * A text title, one or two bounded panes and up to two end-aligned actions in a [RisoDialog].
 * Buttons stack in reading order when they cannot share a line. The panes keep at least one
 * [RisoLayoutTokens.minimumTouchTarget] of height. The whole dialog body scrolls by pages when necessary.
 * The dialog fixes the pane area's height and passes bounded constraints to each pane, so a pane shouldn't set an
 * explicit height of its own and handles its own scrolling: [Modifier.risoVerticalScroll][risoVerticalScroll] pages a
 * form like the rest of Riso, while a lazy list scrolls continuously. Accessibility services hear the title as a
 * heading and as the dialog's name. Open the picker from a [RisoActionRow]. Use [RisoDialog] directly for custom
 * titles or controls.
 *
 * @param onDismissRequest Requests dismissal on Back or a tap outside the surface.
 * @param title The localized title.
 * @param primaryPane The main choices or form.
 * @param modifier Applied to the dialog surface inside the window limits.
 * @param layoutMode How [RisoAdaptivePaneLayout] arranges the panes within their available area.
 * @param activePane The visible pane in single-pane mode when both panes are supplied.
 * @param secondaryPane Optional additional choices or details.
 * @param dismiss Optional standard action, placed first. Its callback controls dismissal.
 * @param confirm Optional emphasized action, placed last. Its callback controls dismissal.
 * @param paging How the dialog body moves by pages when the title, panes and actions overflow it. It
 * doesn't reach into the panes' own scrolling.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoPickerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    primaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
    dismiss: RisoPickerAction? = null,
    confirm: RisoPickerAction? = null,
    paging: RisoPaging = RisoPaging(),
) {
    RisoPickerDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        primaryPane = primaryPane,
        auxiliary = null,
        modifier = modifier,
        layoutMode = layoutMode,
        activePane = activePane,
        secondaryPane = secondaryPane,
        dismiss = dismiss,
        confirm = confirm,
        paging = paging,
    )
}

/**
 * A [RisoPickerDialog] with an optional auxiliary footer action. Keep supplying the auxiliary action when it
 * is disabled to reserve its place. A paged pane may request extra minimum height for its page controls.
 *
 * @param onDismissRequest Requests dismissal on Back or a tap outside the surface.
 * @param title The localized title.
 * @param primaryPane The main choices or form.
 * @param auxiliary Optional action placed before dismiss and confirm.
 * @param modifier Applied to the dialog surface inside the window limits.
 * @param layoutMode How to arrange the panes.
 * @param activePane The pane shown when only one fits.
 * @param secondaryPane Optional additional choices or details.
 * @param dismiss Optional dismiss action.
 * @param confirm Optional emphasized action, placed last.
 * @param minimumPaneHeight The least height reserved for pane content and its controls, or [Dp.Unspecified]
 * to use the theme's minimum touch target. The dialog body can scroll to fit this height and its footer.
 * @param paging How the dialog body moves by pages when it overflows.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoPickerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    primaryPane: @Composable () -> Unit,
    auxiliary: RisoPickerAction?,
    modifier: Modifier = Modifier,
    layoutMode: RisoLayoutMode = RisoLayoutMode.Auto,
    activePane: RisoPane = RisoPane.Primary,
    secondaryPane: (@Composable () -> Unit)? = null,
    dismiss: RisoPickerAction? = null,
    confirm: RisoPickerAction? = null,
    minimumPaneHeight: Dp = Dp.Unspecified,
    paging: RisoPaging = RisoPaging(),
) {
    val isThemeMinimum = minimumPaneHeight == Dp.Unspecified
    val isValidMinimum = minimumPaneHeight.value.isFinite() && minimumPaneHeight.value >= 0f
    require(isThemeMinimum || isValidMinimum)
    val touchTarget = RisoTheme.layout.minimumTouchTarget
    val paneMinimum = if (isThemeMinimum) touchTarget else maxOf(a = touchTarget, b = minimumPaneHeight)
    RisoDialog(onDismissRequest = onDismissRequest, modifier = modifier) {
        PickerContent(
            title = title,
            auxiliary = auxiliary,
            dismiss = dismiss,
            confirm = confirm,
            paging = paging,
            minimumPaneHeight = paneMinimum,
        ) {
            RisoAdaptivePaneLayout(
                primaryPane = primaryPane,
                layoutMode = layoutMode,
                activePane = activePane,
                secondaryPane = secondaryPane,
            )
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun PickerContent(
    title: String,
    auxiliary: RisoPickerAction?,
    dismiss: RisoPickerAction?,
    confirm: RisoPickerAction?,
    paging: RisoPaging,
    minimumPaneHeight: Dp,
    panes: @Composable () -> Unit,
) {
    val spacing = RisoTheme.spacing
    val measurePolicy = remember(key1 = spacing.medium, key2 = spacing.small, key3 = minimumPaneHeight) {
        PickerContentMeasurePolicy(
            inset = spacing.medium,
            actionGap = spacing.small,
            minimumPaneHeight = minimumPaneHeight,
        )
    }
    Layout(
        contents = listOf(
            { Text(text = title, modifier = Modifier.semantics { heading() }, style = RisoTheme.typography.title) },
            panes,
            { PickerActions(auxiliary = auxiliary, dismiss = dismiss, confirm = confirm) },
        ),
        modifier = Modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
            .intrinsicLimits()
            .pagedVerticalScroll(state = rememberScrollState(), paging = paging),
        measurePolicy = measurePolicy,
    )
}

// Intrinsics size the dialog from its title, buttons and minimum pane height without probing the pane slot,
// which holds a SubcomposeLayout and arbitrary caller content.
private class PickerContentMeasurePolicy(
    private val inset: Dp,
    private val actionGap: Dp,
    private val minimumPaneHeight: Dp,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (titleNodes, paneNodes, actionNodes) = measurables
        // fillMaxSize leaves the viewport height as the minimum inside the scroll. Only the title and
        // buttons measure at natural height. Caller content always receives finite constraints.
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val boundedContentWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - insetPx * 2).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val natural = Constraints(maxWidth = boundedContentWidth)
        val heading = checkNotNull(titleNodes.singleOrNull()).measure(natural)
        val buttons = actionNodes.map { it.measure(natural) }
        val width = if (constraints.hasBoundedWidth) {
            boundedContentWidth
        } else {
            val actionsWidth = actionLineWidth(widths = buttons.map { it.width }, gap = gapPx)
            layoutSize(total = maxOf(a = heading.width.toLong(), b = actionsWidth))
        }
        val body = pickerLayout(
            contentWidth = width,
            viewportHeight = constraints.minHeight,
            titleHeight = heading.height,
            buttons = buttons.map { PickerLayout.Button(width = it.width, height = it.height) },
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = minimumPaneHeight.roundToPx().coerceAtLeast(minimumValue = 0),
            isWidthBounded = constraints.hasBoundedWidth,
        )
        val paneWidth = width.coerceAtMost(maximumValue = MAX_CONSTRAINTS_DIMENSION)
        val paneSize = Constraints.fitPrioritizingWidth(
            minWidth = paneWidth,
            maxWidth = paneWidth,
            minHeight = body.paneHeight,
            maxHeight = body.paneHeight,
        )
        val pane = checkNotNull(paneNodes.singleOrNull()).measure(paneSize)
        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            constraints.constrainWidth(layoutSize(total = width.toLong() + insetPx.toLong() * 2))
        }
        return layout(width = layoutWidth, height = body.height) {
            heading.placeRelative(x = insetPx, y = insetPx)
            pane.placeRelative(x = insetPx, y = body.paneTop)
            buttons.forEachIndexed { index, button ->
                val position = body.actions[index]
                button.placeRelative(x = position.start, y = position.top)
            }
        }
    }

    // Buttons can stack vertically when narrow, so the minimum width only needs the widest button.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (titleNodes, _, actionNodes) = measurables
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val safeHeight = intrinsicCrossAxis(height)
        val titleWidth = checkNotNull(titleNodes.singleOrNull()).minIntrinsicWidth(safeHeight)
        val actionsWidth = actionNodes.maxOfOrNull { it.minIntrinsicWidth(safeHeight) } ?: 0
        return pickerWidth(
            contentWidth = maxOf(a = titleWidth, b = actionsWidth).toLong(),
            inset = insetPx,
            height = height,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (titleNodes, _, actionNodes) = measurables
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val safeHeight = intrinsicCrossAxis(height)
        val titleWidth = checkNotNull(titleNodes.singleOrNull()).maxIntrinsicWidth(safeHeight).toLong()
        val actionsWidth = actionLineWidth(widths = actionNodes.map { it.maxIntrinsicWidth(safeHeight) }, gap = gapPx)
        return pickerWidth(contentWidth = maxOf(a = titleWidth, b = actionsWidth), inset = insetPx, height = height)
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = intrinsicHeight(measurables = measurables, width = width) { availableWidth ->
        minIntrinsicHeight(availableWidth)
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = intrinsicHeight(measurables = measurables, width = width) { availableWidth ->
        maxIntrinsicHeight(availableWidth)
    }

    private fun IntrinsicMeasureScope.intrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
        measureHeight: IntrinsicMeasurable.(Int) -> Int,
    ): Int {
        val (titleNodes, _, actionNodes) = measurables
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val contentWidth = if (width == Constraints.Infinity) {
            Constraints.Infinity
        } else {
            (width - insetPx * 2).coerceAtLeast(minimumValue = 0)
        }
        val titleHeight = checkNotNull(titleNodes.singleOrNull()).measureHeight(intrinsicCrossAxis(contentWidth))
        val buttons = actionNodes.map { action ->
            val buttonWidth = action.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = contentWidth)
            PickerLayout.Button(width = buttonWidth, height = action.measureHeight(intrinsicCrossAxis(buttonWidth)))
        }
        val totalHeight = pickerMinimumHeight(
            contentWidth = contentWidth,
            titleHeight = titleHeight,
            buttons = buttons,
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = minimumPaneHeight.roundToPx().coerceAtLeast(minimumValue = 0),
        )
        return intrinsicSize(total = totalHeight, otherAxis = width, isUnbounded = false)
    }
}

private fun pickerWidth(contentWidth: Long, inset: Int, height: Int): Int =
    intrinsicSize(total = contentWidth + inset.toLong() * 2, otherAxis = height, isUnbounded = false)

private fun actionLineWidth(widths: List<Int>, gap: Int): Long {
    val gaps = (widths.size - 1).coerceAtLeast(minimumValue = 0).toLong() * gap
    return widths.fold(initial = gaps) { sum, width -> sum + width }
}

@Composable
@Suppress("MultipleEmitters")
private fun PickerActions(auxiliary: RisoPickerAction?, dismiss: RisoPickerAction?, confirm: RisoPickerAction?) {
    val dismissFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    var isAuxiliaryFocused by remember { mutableStateOf(false) }
    if (isAuxiliaryFocused && auxiliary?.enabled == false) {
        SideEffect {
            if (dismiss?.enabled == true) {
                dismissFocus.requestFocus()
            } else if (confirm?.enabled == true) {
                confirmFocus.requestFocus()
            }
        }
    }
    if (auxiliary != null) {
        PickerButton(
            action = auxiliary,
            emphasis = RisoButtonEmphasis.Standard,
            modifier = Modifier.onFocusChanged { isAuxiliaryFocused = it.isFocused },
        )
    }
    if (dismiss != null) {
        PickerButton(dismiss, RisoButtonEmphasis.Standard, Modifier.focusRequester(dismissFocus))
    }
    if (confirm != null) {
        PickerButton(confirm, RisoButtonEmphasis.Strong, Modifier.focusRequester(confirmFocus))
    }
}

@Composable
private fun PickerButton(action: RisoPickerAction, emphasis: RisoButtonEmphasis, modifier: Modifier = Modifier) {
    RisoButton(onClick = action.onClick, modifier = modifier, enabled = action.enabled, emphasis = emphasis) {
        Text(text = action.label)
    }
}
