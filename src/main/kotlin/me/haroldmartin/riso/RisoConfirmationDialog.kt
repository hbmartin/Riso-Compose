@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

/**
 * A two-action confirmation dialog built on [RisoDialog] for verifying a single consequence before acting.
 *
 * The dialog displays [title] once as both its heading and accessibility pane title, followed by [message] in a
 * bounded [risoVerticalScroll] area and the cancel-then-confirm actions. Short copy wraps tightly instead of filling
 * the window height; long messages scroll by pages within the dialog's height limit, and on very short windows the
 * whole dialog body pages cleanly so both actions remain reachable. Buttons stack vertically in reading order when
 * they cannot share a line.
 *
 * To avoid accidental confirmation, opening, recomposition, rotation, Back, outside taps, and pressing Enter without
 * explicit confirm focus never invoke [confirm]. In keyboard mode, initial focus starts on the dismiss action without
 * moving accessibility focus away from the title in touch mode. The dialog neither mutates caller state nor hides
 * itself; dismissal and confirmation only invoke their respective callbacks.
 *
 * Use [RisoPickerDialog] for forms, selections, or three-action workflows, and [RisoDialog] for custom layouts.
 *
 * @param title The localized title displayed once as the dialog name and heading.
 * @param message The localized explanation of the action and any irreversible consequence.
 * @param confirm The emphasized confirmation action, including its label, click handler, and enabled state.
 * @param dismissLabel The localized label for the cancellation button that invokes [onDismissRequest].
 * @param onDismissRequest Called on dismiss button activation, Back, Escape, or a tap outside the dialog surface.
 * @param modifier Applied to the dialog surface inside the window limits.
 * @param paging How the message or the whole dialog scrolls when it overflows. The dialog takes its swipes itself:
 * [RisoPageSwipeMode.PassThrough] acts as [RisoPageSwipeMode.OnRelease] here, so a swipe turns a page when it ends,
 * or scrolls when [RisoPaging.snap] is off.
 */
@Composable
public fun RisoConfirmationDialog(
    title: String,
    message: String,
    confirm: RisoPickerAction,
    dismissLabel: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    paging: RisoPaging = RisoTheme.paging,
) {
    val isParentKeyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    RisoDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        height = RisoDialogHeight.FitContent,
    ) {
        CompositionLocalProvider(LocalRisoPaging provides paging.inDialog()) {
            ConfirmationDialogContent(
                title = title,
                message = message,
                confirm = confirm,
                dismissLabel = dismissLabel,
                onDismissRequest = onDismissRequest,
                isParentKeyboardMode = isParentKeyboardMode,
            )
        }
    }
}

@Composable
@Suppress("LongMethod")
internal fun ConfirmationDialogContent(
    title: String,
    message: String,
    confirm: RisoPickerAction,
    dismissLabel: String,
    onDismissRequest: () -> Unit,
    isWindowBehaviorEnabled: Boolean = true,
    isParentKeyboardMode: Boolean = false,
) {
    val spacing = RisoTheme.spacing
    val minimumMessageHeight = RisoTheme.layout.minimumTouchTarget
    val dialogScroll = rememberScrollState()
    val messageScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val viewportCap = remember { ViewportHeightCap() }
    val messageKeys = remember(key1 = messageScroll, key2 = scope) {
        PageKeyHandler(state = messageScroll, scope = scope)
    }
    val measurePolicy = remember(key1 = spacing.medium, key2 = spacing.small, key3 = minimumMessageHeight) {
        ConfirmationContentMeasurePolicy(
            inset = spacing.medium,
            actionGap = spacing.small,
            minimumMessageHeight = minimumMessageHeight,
            viewportCap = viewportCap,
        )
    }
    Layout(
        contents = listOf(
            { Text(text = title, modifier = Modifier.semantics { heading() }, style = RisoTheme.typography.title) },
            {
                ConfirmationMessage(
                    message = message,
                    scrollState = messageScroll,
                    dialogScroll = dialogScroll,
                    keyHandler = messageKeys,
                )
            },
            {
                ConfirmationActions(
                    dismissLabel = dismissLabel,
                    onDismissRequest = onDismissRequest,
                    confirm = confirm,
                    messageScroll = messageScroll,
                    dialogScroll = dialogScroll,
                    messageKeys = messageKeys,
                    isInitialKeyboardFocusEnabled = isWindowBehaviorEnabled,
                    isParentKeyboardMode = isParentKeyboardMode,
                )
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { paneTitle = title }
            .intrinsicLimits()
            .layout { measurable, constraints ->
                viewportCap.maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
                val placeable = measurable.measure(constraints)
                layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
            }
            .keyboardScroll(dialogScroll)
            .pagedVerticalScroll(state = dialogScroll, paging = RisoTheme.paging),
        measurePolicy = measurePolicy,
    )
}

// With hardware paging disabled an OnRelease scroll has no built-in keyboard movement. Arrow keys
// scroll the focused region by a line, then resume focus traversal at its edge. Tab always moves focus.
@Composable
private fun Modifier.keyboardScroll(scroll: ScrollState): Modifier {
    if (RisoTheme.paging.keys) return this
    val line = bodyLineHeightPx().coerceAtLeast(1)
    return onPreviewKeyEvent { event ->
        val delta = when (event.key) {
            Key.DirectionDown -> line
            Key.DirectionUp -> -line
            else -> 0
        }
        event.type == KeyEventType.KeyDown && delta != 0 && scroll.dispatchRawDelta(delta.toFloat()) != 0f
    }
}

@Composable
private fun ConfirmationMessage(
    message: String,
    scrollState: ScrollState,
    dialogScroll: ScrollState,
    keyHandler: PageKeyHandler,
) {
    val ringDepth = RisoTheme.borders.ringDepth()
    val isWholeDialogScrollableByKeyboard = !RisoTheme.paging.keys && dialogScroll.maxValue > 0
    // The scroll has a focus target of its own, so a ring around it can't see the message's.
    var isFocused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .extendBy(ringDepth)
            .risoFocusRing(outline = null) { isFocused }
            .padding(ringDepth)
            .keyboardScroll(scrollState)
            .pagedVerticalScroll(state = scrollState, paging = RisoTheme.paging, keyHandler = keyHandler)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable(enabled = scrollState.maxValue > 0 || isWholeDialogScrollableByKeyboard),
    ) {
        Text(text = message, style = RisoTheme.typography.body)
    }
}

// Draws past the bounds on every side. The dialog has room there for the ring, so the message stays in line with the
// title.
private fun Modifier.extendBy(depth: Dp): Modifier = layout { measurable, constraints ->
    val depthPx = depth.roundToPx().coerceAtLeast(minimumValue = 0)
    val extra = depthPx * 2
    val expanded = Constraints.fitPrioritizingWidth(
        minWidth = expandBound(size = constraints.minWidth, extra = extra),
        maxWidth = expandBound(size = constraints.maxWidth, extra = extra),
        minHeight = expandBound(size = constraints.minHeight, extra = extra),
        maxHeight = expandBound(size = constraints.maxHeight, extra = extra),
    )
    val placeable = measurable.measure(expanded)
    val width = constraints.constrainWidth(placeable.width - extra)
    val height = constraints.constrainHeight(placeable.height - extra)
    layout(width = width, height = height) { placeable.place(x = -depthPx, y = -depthPx) }
}

private fun expandBound(size: Int, extra: Int): Int = if (size == Constraints.Infinity) {
    Constraints.Infinity
} else {
    (size.toLong() + extra).coerceAtMost(maximumValue = MAX_CONSTRAINTS_DIMENSION.toLong()).toInt()
}

@Composable
@Suppress("LongParameterList", "MultipleEmitters")
private fun ConfirmationActions(
    dismissLabel: String,
    onDismissRequest: () -> Unit,
    confirm: RisoPickerAction,
    messageScroll: ScrollState,
    dialogScroll: ScrollState,
    messageKeys: PageKeyHandler,
    isInitialKeyboardFocusEnabled: Boolean,
    isParentKeyboardMode: Boolean,
) {
    val dismissFocus = remember { FocusRequester() }
    var isConfirmFocused by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }
    val inputMode = LocalInputModeManager.current
    val isKeyboardMode = inputMode.inputMode == InputMode.Keyboard
    val isLaidOut = dialogScroll.maxValue != Int.MAX_VALUE
    if (isInitialKeyboardFocusEnabled) {
        DisposableEffect(key1 = isLaidOut, key2 = isParentKeyboardMode) {
            if (isLaidOut && isParentKeyboardMode && !isKeyboardMode) {
                inputMode.requestInputMode(InputMode.Keyboard)
            }
            onDispose {}
        }
        DisposableEffect(key1 = isLaidOut, key2 = isKeyboardMode) {
            if (isLaidOut && isKeyboardMode && !hasRequestedInitialFocus) {
                hasRequestedInitialFocus = true
                if (dialogScroll.maxValue == 0) dismissFocus.requestFocus()
            }
            onDispose {}
        }
    }
    if (isConfirmFocused && !confirm.enabled) {
        SideEffect {
            isConfirmFocused = false
            dismissFocus.requestFocus()
        }
    }
    val pageKeyModifier = Modifier.pageKeys(state = messageScroll, paging = RisoTheme.paging, handler = messageKeys)
    RisoButton(
        onClick = onDismissRequest,
        modifier = Modifier.focusRequester(dismissFocus).then(pageKeyModifier),
        emphasis = RisoButtonEmphasis.Standard,
    ) { Text(text = dismissLabel) }
    RisoButton(
        onClick = confirm.onClick,
        modifier = Modifier.onFocusChanged { isConfirmFocused = it.isFocused }.then(pageKeyModifier),
        enabled = confirm.enabled,
        emphasis = RisoButtonEmphasis.Strong,
    ) { Text(text = confirm.label) }
}

private class ViewportHeightCap {
    @Suppress("AvoidVarsExceptWithDelegate")
    var maxHeight: Int = Int.MAX_VALUE
}

private class ConfirmationContentMeasurePolicy(
    private val inset: Dp,
    private val actionGap: Dp,
    private val minimumMessageHeight: Dp,
    private val viewportCap: ViewportHeightCap,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (titleNodes, messageNodes, actionNodes) = threeSlots(measurables)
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
        val messageNode = checkNotNull(messageNodes.singleOrNull())
        val width = if (constraints.hasBoundedWidth) {
            boundedContentWidth
        } else {
            val actionsWidth = confirmationActionLineWidth(widths = buttons.map { it.width }, gap = gapPx)
            val messageWidth = messageNode.maxIntrinsicWidth(Constraints.Infinity).toLong()
            layoutSize(total = maxOf(a = heading.width.toLong(), b = maxOf(a = actionsWidth, b = messageWidth)))
        }
        val body = computeBody(
            width = width,
            constraints = constraints,
            titleHeight = heading.height,
            buttonSizes = buttons.map { PickerLayout.Button(width = it.width, height = it.height) },
            messageNaturalHeight = messageNode.minIntrinsicHeight(intrinsicCrossAxis(width)),
            insetPx = insetPx,
            gapPx = gapPx,
        )
        val paneWidth = width.coerceAtMost(maximumValue = MAX_CONSTRAINTS_DIMENSION)
        val message = messageNode.measure(
            Constraints.fitPrioritizingWidth(
                minWidth = paneWidth,
                maxWidth = paneWidth,
                minHeight = body.paneHeight,
                maxHeight = body.paneHeight,
            ),
        )
        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            constraints.constrainWidth(layoutSize(total = width.toLong() + insetPx.toLong() * 2))
        }
        return layout(width = layoutWidth, height = body.height) {
            heading.placeRelative(x = insetPx, y = insetPx)
            message.placeRelative(x = insetPx, y = body.paneTop)
            buttons.forEachIndexed { index, button ->
                val position = body.actions[index]
                button.placeRelative(x = position.start, y = position.top)
            }
        }
    }

    @Suppress("LongParameterList")
    private fun MeasureScope.computeBody(
        width: Int,
        constraints: Constraints,
        titleHeight: Int,
        buttonSizes: List<PickerLayout.Button>,
        messageNaturalHeight: Int,
        insetPx: Int,
        gapPx: Int,
    ): PickerLayout {
        val floorPaneHeight = minOf(
            a = messageNaturalHeight,
            b = minimumMessageHeight.roundToPx().coerceAtLeast(minimumValue = 0),
        )
        val naturalHeight = pickerMinimumHeight(
            contentWidth = width,
            titleHeight = titleHeight,
            buttons = buttonSizes,
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = messageNaturalHeight,
        )
        val capHeight = viewportCap.maxHeight.toLong()
        val boundedViewport = minOf(a = naturalHeight, b = capHeight)
        val targetViewport = maxOf(a = constraints.minHeight.toLong(), b = boundedViewport)
        val minPinnedHeight = pickerMinimumHeight(
            contentWidth = width,
            titleHeight = titleHeight,
            buttons = buttonSizes,
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = floorPaneHeight,
        )
        // If title and actions already overflow the viewport cap, expand the message inside the outer dialog scroll
        // instead of trapping the reader inside a tiny nested scroll viewport.
        val isPinnedFit = minPinnedHeight <= targetViewport
        return pickerLayout(
            contentWidth = width,
            viewportHeight = layoutSize(total = targetViewport),
            titleHeight = titleHeight,
            buttons = buttonSizes,
            inset = insetPx,
            actionGap = gapPx,
            minimumPaneHeight = if (isPinnedFit) floorPaneHeight else messageNaturalHeight,
            isWidthBounded = constraints.hasBoundedWidth,
        )
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (titleNodes, messageNodes, actionNodes) = threeSlots(measurables)
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val safeHeight = intrinsicCrossAxis(height)
        val titleWidth = checkNotNull(titleNodes.singleOrNull()).minIntrinsicWidth(safeHeight)
        val messageWidth = checkNotNull(messageNodes.singleOrNull()).minIntrinsicWidth(safeHeight)
        val actionsWidth = actionNodes.maxOfOrNull { it.minIntrinsicWidth(safeHeight) } ?: 0
        val contentWidth = maxOf(a = titleWidth, b = maxOf(a = messageWidth, b = actionsWidth)).toLong()
        return intrinsicSize(total = contentWidth + insetPx.toLong() * 2, otherAxis = height, isUnbounded = false)
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (titleNodes, messageNodes, actionNodes) = threeSlots(measurables)
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val safeHeight = intrinsicCrossAxis(height)
        val titleWidth = checkNotNull(titleNodes.singleOrNull()).maxIntrinsicWidth(safeHeight).toLong()
        val messageWidth = checkNotNull(messageNodes.singleOrNull()).maxIntrinsicWidth(safeHeight).toLong()
        val actionsWidth = confirmationActionLineWidth(
            widths = actionNodes.map { it.maxIntrinsicWidth(safeHeight) },
            gap = gapPx,
        )
        val contentWidth = maxOf(a = titleWidth, b = maxOf(a = messageWidth, b = actionsWidth))
        return intrinsicSize(total = contentWidth + insetPx.toLong() * 2, otherAxis = height, isUnbounded = false)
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
        val (titleNodes, messageNodes, actionNodes) = threeSlots(measurables)
        val insetPx = inset.roundToPx().coerceAtLeast(minimumValue = 0)
        val gapPx = actionGap.roundToPx().coerceAtLeast(minimumValue = 0)
        val contentWidth = if (width == Constraints.Infinity) {
            Constraints.Infinity
        } else {
            (width - insetPx * 2).coerceAtLeast(minimumValue = 0)
        }
        val titleHeight = checkNotNull(titleNodes.singleOrNull()).measureHeight(intrinsicCrossAxis(contentWidth))
        val messageHeight = checkNotNull(messageNodes.singleOrNull()).measureHeight(intrinsicCrossAxis(contentWidth))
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
            minimumPaneHeight = messageHeight,
        )
        return intrinsicSize(total = totalHeight, otherAxis = width, isUnbounded = false)
    }
}

private fun confirmationActionLineWidth(widths: List<Int>, gap: Int): Long {
    val gaps = (widths.size - 1).coerceAtLeast(minimumValue = 0).toLong() * gap
    return widths.fold(initial = gaps) { sum, width -> sum + width }
}
