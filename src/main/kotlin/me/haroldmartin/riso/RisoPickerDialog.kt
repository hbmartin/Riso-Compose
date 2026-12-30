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
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

/**
 * A text title, one or two bounded panes and up to three end-aligned actions in a [RisoDialog].
 * Buttons stack in reading order when they cannot share a line. The panes keep at least one
 * [RisoLayoutTokens.minimumTouchTarget] of height. The whole dialog body scrolls by pages when necessary.
 * The dialog fixes the pane area's height and passes bounded constraints to each pane, so a pane shouldn't set an
 * explicit height of its own and handles its own scrolling: [Modifier.risoVerticalScroll][risoVerticalScroll] pages a
 * form like the rest of Riso, while a lazy list scrolls continuously. Accessibility services hear the title as a
 * heading and as the dialog's name. Open the picker from a [RisoActionRow]. Use [RisoDialog] directly for custom
 * titles or controls.
 *
 * @param onDismissRequest Requests dismissal on a tap outside the surface, and on Back unless [onBack] takes it.
 * @param title The localized title.
 * @param primaryPane The main choices or form.
 * @param modifier Applied to the dialog surface inside the window limits.
 * @param layoutMode How [RisoAdaptivePaneLayout] arranges the panes within their available area.
 * @param activePane The visible pane in single-pane mode when both panes are supplied.
 * @param secondaryPane Optional additional choices or details.
 * @param dismiss Optional standard action, placed between [auxiliary] and [confirm]. Its callback controls dismissal.
 * @param confirm Optional emphasized action, placed last. Its callback controls dismissal.
 * @param paging How the dialog body moves by pages when the title, panes and actions overflow it. It
 * doesn't reach into the panes' own scrolling.
 * @param auxiliary Optional standard action placed before [dismiss] and [confirm], such as "Clear" or "Today". Its
 * callback decides whether to close the dialog. Disable it rather than removing it when it doesn't apply, so the other
 * buttons don't move.
 * @param minimumPaneHeight The least height of each pane, including when stacked. The minimum is always at least
 * [RisoLayoutTokens.minimumTouchTarget].
 * The dialog body scrolls when it doesn't fit. A [RisoPagedColumn] needs about three touch targets for a row and its
 * page buttons.
 * @param primaryPaneFraction The primary pane's share of the length two panes divide between them: the width side by
 * side, or the height when stacked. The secondary pane gets the rest. Half by default. If the requested split
 * would need a stack taller than Compose can measure, the picker uses equal shares.
 * @param maxContentWidth The widest the panes get together, centered in the dialog. When unspecified, a pane with the
 * full width to itself, which is a single pane or either stacked pane, stops at [RisoLayoutTokens.singlePaneMaxWidth].
 * Pass [Dp.Infinity] for panes as wide as the dialog. The dialog's own width doesn't change.
 * @param onBack Called by a Back button before the title, by the system's Back and by the Escape key, for a picker
 * that was opened from another one: show the other one again. Without it there is no button, and the system's Back
 * and Escape call [onDismissRequest], as a tap outside the surface always does. Adding Back opens the nested
 * page at the top. Removing it restores the previous page's scroll position.
 * @throws IllegalArgumentException If [minimumPaneHeight] is negative or infinite, [primaryPaneFraction] isn't more
 * than 0 and less than 1, or [maxContentWidth] isn't more than zero.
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
    auxiliary: RisoPickerAction? = null,
    minimumPaneHeight: Dp = 0.dp,
    primaryPaneFraction: Float = EQUAL_PANES,
    maxContentWidth: Dp = Dp.Unspecified,
    onBack: (() -> Unit)? = null,
) {
    require(minimumPaneHeight.value.isFinite() && minimumPaneHeight >= 0.dp) {
        "minimumPaneHeight must be finite and not negative"
    }
    requirePaneSizes(primaryPaneFraction = primaryPaneFraction, maxContentWidth = maxContentWidth)
    RisoDialogWindow(
        onDismissRequest = onDismissRequest,
        onBack = onBack,
        modifier = modifier,
        height = RisoDialogHeight.Fill,
    ) {
        val minimum = max(a = RisoTheme.layout.minimumTouchTarget, b = minimumPaneHeight)
        val mode = if (secondaryPane == null) RisoLayoutMode.SinglePane else layoutMode
        val fraction = LocalDensity.current.pickerFraction(
            layout = RisoTheme.layout,
            mode = mode,
            minimum = minimum,
            requested = primaryPaneFraction,
        )
        PickerContent(
            title = title,
            onBack = onBack,
            auxiliary = auxiliary,
            dismiss = dismiss,
            confirm = confirm,
            paging = paging,
            minimumPaneHeight = minimum,
            layoutMode = mode,
            primaryPaneFraction = fraction,
        ) {
            RisoAdaptivePaneLayout(
                primaryPane = primaryPane,
                layoutMode = layoutMode,
                activePane = activePane,
                primaryPaneFraction = fraction,
                maxContentWidth = maxContentWidth,
                secondaryPane = secondaryPane,
            )
        }
    }
}

// Internal so a screenshot can show it without a dialog window.
@Composable
@Suppress("LongParameterList")
internal fun PickerContent(
    title: String,
    onBack: (() -> Unit)?,
    auxiliary: RisoPickerAction?,
    dismiss: RisoPickerAction?,
    confirm: RisoPickerAction?,
    paging: RisoPaging,
    minimumPaneHeight: Dp,
    layoutMode: RisoLayoutMode = RisoLayoutMode.SinglePane,
    primaryPaneFraction: Float = EQUAL_PANES,
    panes: @Composable () -> Unit,
) {
    val spacing = RisoTheme.spacing
    val layout = RisoTheme.layout
    val measurePolicy = remember(spacing, layout, layoutMode, primaryPaneFraction, minimumPaneHeight) {
        PickerContentMeasurePolicy(
            inset = spacing.medium,
            actionGap = spacing.small,
            minimumPaneHeight = minimumPaneHeight,
            layout = layout,
            layoutMode = layoutMode,
            primaryFraction = primaryPaneFraction,
        )
    }
    val parentScroll = rememberScrollState()
    val bodyScroll = if (onBack == null) parentScroll else rememberScrollState()
    Layout(
        contents = listOf(
            { PickerHeader(title = title, onBack = onBack) },
            panes,
            { PickerActions(auxiliary = auxiliary, dismiss = dismiss, confirm = confirm) },
        ),
        modifier = Modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
            .intrinsicLimits()
            .pagedVerticalScroll(state = bodyScroll, paging = paging),
        measurePolicy = measurePolicy,
    )
}

// Intrinsics size the dialog from its title, buttons and minimum pane height without probing the pane slot,
// which holds a SubcomposeLayout and arbitrary caller content.
private class PickerContentMeasurePolicy(
    private val inset: Dp,
    private val actionGap: Dp,
    private val minimumPaneHeight: Dp,
    private val layout: RisoLayoutTokens,
    private val layoutMode: RisoLayoutMode,
    private val primaryFraction: Float,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (headerNodes, paneNodes, actionNodes) = measurables
        // fillMaxSize leaves the viewport height as the minimum inside the scroll. Only the Back button, the title and
        // the buttons measure at natural height. Caller content always receives finite constraints.
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val boundedContentWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - insetPx * 2).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val natural = Constraints(maxWidth = boundedContentWidth)
        val back = headerNodes.backButton()?.measure(natural)
        val titleInset = pickerTitleInset(backWidth = back?.width, gap = gapPx, width = boundedContentWidth)
        val heading = headerNodes.title().measure(
            Constraints(maxWidth = widthAfter(inset = titleInset, width = boundedContentWidth)),
        )
        val buttons = actionNodes.map { it.measure(natural) }
        val width = if (constraints.hasBoundedWidth) {
            boundedContentWidth
        } else {
            val actionsWidth = actionLineWidth(widths = buttons.map { it.width }, gap = gapPx)
            layoutSize(total = maxOf(a = titleInset.toLong() + heading.width, b = actionsWidth))
        }
        val header = pickerHeader(
            back = back?.asButton(),
            titleHeight = heading.height,
            inset = insetPx,
            gap = gapPx,
            width = boundedContentWidth,
        )
        val actions = buttons.map { it.asButton() }

        fun bodyAt(minimum: Int): PickerLayout = pickerLayout(
            contentWidth = width,
            viewportHeight = constraints.minHeight,
            titleHeight = header.height,
            buttons = actions,
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = minimum,
            isWidthBounded = constraints.hasBoundedWidth,
        )
        val naturalBody = bodyAt(minimumPaneHeight.roundToPx())
        val required = paneMinimum(width = width, height = naturalBody.paneHeight)
        val body = if (required > naturalBody.paneHeight) bodyAt(required) else naturalBody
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
            header.back?.let { position -> back?.placeRelative(x = position.start, y = position.top) }
            heading.placeRelative(x = header.title.start, y = header.title.top)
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
        val (headerNodes, _, actionNodes) = measurables
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val safeHeight = intrinsicCrossAxis(height)
        val backWidth = headerNodes.backButton()?.minIntrinsicWidth(safeHeight) ?: 0
        val titleWidth = maxOf(a = backWidth, b = headerNodes.title().minIntrinsicWidth(safeHeight)).toLong()
        val actionsWidth = actionNodes.maxOfOrNull { it.minIntrinsicWidth(safeHeight) } ?: 0
        return pickerWidth(
            contentWidth = maxOf(a = titleWidth, b = actionsWidth.toLong()),
            inset = insetPx,
            height = height,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (headerNodes, _, actionNodes) = measurables
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val safeHeight = intrinsicCrossAxis(height)
        val titleWidth = titleInset(headerNodes) + headerNodes.title().maxIntrinsicWidth(safeHeight)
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
        val (headerNodes, _, actionNodes) = measurables
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val contentWidth = if (width == Constraints.Infinity) {
            Constraints.Infinity
        } else {
            (width - insetPx * 2).coerceAtLeast(minimumValue = 0)
        }
        val back = headerNodes.backButton()?.let { button ->
            PickerLayout.Button(
                width = button.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = contentWidth),
                height = button.measureHeight(Constraints.Infinity),
            )
        }
        val titleInset = pickerTitleInset(backWidth = back?.width, gap = gapPx, width = contentWidth)
        val titleWidth = widthAfter(inset = titleInset, width = contentWidth)
        val header = pickerHeader(
            back = back,
            titleHeight = headerNodes.title().measureHeight(intrinsicCrossAxis(titleWidth)),
            inset = insetPx,
            gap = gapPx,
            width = contentWidth,
        )
        val buttons = actionNodes.map { action ->
            val buttonWidth = action.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = contentWidth)
            PickerLayout.Button(width = buttonWidth, height = action.measureHeight(intrinsicCrossAxis(buttonWidth)))
        }
        val totalHeight = pickerMinimumHeight(
            contentWidth = contentWidth,
            titleHeight = header.height,
            buttons = buttons,
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = paneMinimum(width = contentWidth, height = minimumPaneHeight.roundToPx()),
        )
        return intrinsicSize(total = totalHeight, otherAxis = width, isUnbounded = false)
    }

    // Resolve Auto in the space left by the header and footer before adding any scrollable height for a stack.
    private fun IntrinsicMeasureScope.paneMinimum(width: Int, height: Int): Int {
        val minimum = minimumPaneHeight.roundToPx().coerceAtLeast(minimumValue = 0)
        val arrangement = layout.paneArrangement(
            layoutMode = layoutMode,
            hasSecondaryPane = layoutMode != RisoLayoutMode.SinglePane,
            width = width.toDp(),
            height = height.toDp(),
        )
        if (arrangement != PaneArrangement.Stacked) return minimum
        val stacked = sharedLength(
            primary = minimum,
            secondary = minimum,
            gap = layout.paneGap.roundToPx().coerceAtLeast(minimumValue = 0),
            primaryFraction = primaryFraction,
        )
        return stacked.coerceAtMost(maximumValue = MAX_CONSTRAINTS_DIMENSION.toLong()).toInt()
    }

    // What the Back button and the gap after it take from the title's line.
    private fun IntrinsicMeasureScope.titleInset(headerNodes: List<IntrinsicMeasurable>): Long {
        val backWidth = headerNodes.backButton()?.maxIntrinsicWidth(Constraints.Infinity)
        return pickerTitleInset(backWidth = backWidth, gap = actionGap.roundToPx().coerceAtLeast(minimumValue = 0))
            .toLong()
    }
}

// The header slot holds the Back button, when there is one, and then the title.
private fun <T> List<T>.title(): T = checkNotNull(lastOrNull())

private fun <T> List<T>.backButton(): T? = if (size > 1) firstOrNull() else null

private fun Placeable.asButton(): PickerLayout.Button = PickerLayout.Button(width = width, height = height)

// The width left after an inset, when there is a limit to take it from.
private fun widthAfter(inset: Int, width: Int): Int =
    if (width == Constraints.Infinity) width else (width - inset).coerceAtLeast(minimumValue = 0)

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
    // Disabling the focused action would drop focus out of the dialog's buttons.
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
        PickerButton(
            action = dismiss,
            emphasis = RisoButtonEmphasis.Standard,
            modifier = Modifier.focusRequester(dismissFocus),
        )
    }
    if (confirm != null) {
        PickerButton(
            action = confirm,
            emphasis = RisoButtonEmphasis.Strong,
            modifier = Modifier.focusRequester(confirmFocus),
        )
    }
}

// The Back button comes first, so focus and accessibility services reach it before the title.
@Composable
@Suppress("MultipleEmitters")
private fun PickerHeader(title: String, onBack: (() -> Unit)?) {
    if (onBack != null) {
        RisoIconButton(onClick = onBack, contentDescription = stringResource(R.string.riso_back)) {
            RisoGlyph(glyph = RisoGlyphKind.ArrowBack)
        }
    }
    Text(text = title, modifier = Modifier.semantics { heading() }, style = RisoTheme.typography.title)
}

@Composable
private fun PickerButton(action: RisoPickerAction, emphasis: RisoButtonEmphasis, modifier: Modifier = Modifier) {
    RisoButton(onClick = action.onClick, modifier = modifier, enabled = action.enabled, emphasis = emphasis) {
        Text(text = action.label)
    }
}
