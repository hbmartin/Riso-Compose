@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp

private val DEFAULT_SEARCH_BODY_FONT_SIZE = 16.sp
private const val MIN_SEARCH_FIELD_EM_COUNT = 4f
private const val MIN_SEARCH_FIELD_TOUCH_TARGETS = 2

/**
 * A single-line search field backed by a [TextFieldState] with an explicit search submission and a trailing clear
 * button.
 *
 * The input delegates to [RisoTextField] with [TextFieldLineLimits.SingleLine] and [ImeAction.Search], keeping Riso's
 * steady caret, label association, and focus ring. Deliberate IME Search or unmodified physical Enter activations call
 * [onSearch] once with an exact snapshot of `state.text.toString()`, preserving text and selection and leaving
 * trimming, validation, focus, and keyboard dismissal to the caller. Enter does nothing with Shift or Ctrl, or while
 * the keyboard is still composing text.
 *
 * When [state] has text, a trailing [RisoIconButton] with [RisoGlyphKind.Close] appears; when empty, no clear control
 * is exposed to accessibility. Calling [onClear] only **requests** clearing: the caller owns [state] and must clear the
 * text (for example with `state.clearText()`) and update any applied query together. If clearing removes the focused
 * clear button, focus returns to the input. Side-by-side space is reserved so the label and editable box do not jump
 * when the button appears, and unusually narrow widths place the clear button below without clipping.
 *
 * For live filtering, observe distinct text values and use [onSearch] only as an explicit secondary action so the same
 * query is not run twice.
 *
 * @param state Holds the editable query and selection. Create it with `rememberTextFieldState()`.
 * @param label The localized label shown above the field and announced with the editable input.
 * @param onSearch Called once per deliberate IME Search or physical Enter activation with `state.text.toString()`.
 * @param onClear Called once when the user activates the clear button. Update [state] and any applied query together.
 * @param modifier The modifier applied to the whole search field, including its clear button.
 * @param enabled Whether the input and clear button respond to interaction. State-owner edits still render.
 * @param placeholder Optional hint shown in italics while [state] is empty, or `null` for none.
 * @param clearLabel The localized accessibility description for the trailing clear button.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoSearchField(
    state: TextFieldState,
    label: String,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    clearLabel: String = stringResource(R.string.riso_clear_search),
) {
    RisoSearchFieldContent(
        state = state,
        label = label,
        onSearch = onSearch,
        onClear = onClear,
        modifier = modifier,
        enabled = enabled,
        placeholder = placeholder,
        clearLabel = clearLabel,
    )
}

@Composable
@Suppress("LongParameterList")
internal fun RisoSearchFieldContent(
    state: TextFieldState,
    label: String,
    onSearch: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    clearLabel: String = stringResource(R.string.riso_clear_search),
    fieldFocus: FocusRequester = remember { FocusRequester() },
    clearFocus: FocusRequester = remember { FocusRequester() },
) {
    val hasText by remember(state) { derivedStateOf { state.text.isNotEmpty() } }
    var isClearFocused by remember { mutableStateOf(false) }
    val submitKeys = remember { SearchSubmitKeys() }
    val currentState by rememberUpdatedState(state)
    val isCurrentEnabled by rememberUpdatedState(enabled)
    val currentOnSearch by rememberUpdatedState(onSearch)
    val currentOnClear by rememberUpdatedState(onClear)
    val submit = remember {
        { if (isCurrentEnabled) currentOnSearch(currentState.text.toString()) }
    }
    if (!hasText && isClearFocused) {
        SideEffect {
            isClearFocused = false
            if (isCurrentEnabled) fieldFocus.requestFocus()
        }
    }
    Layout(
        contents = listOf(
            {
                RisoTextField(
                    state = state,
                    modifier = Modifier
                        .focusRequester(fieldFocus)
                        .onPreviewKeyEvent { event ->
                            submitKeys.onKey(
                                event = event,
                                isEnabled = isCurrentEnabled,
                                isComposing = currentState.composition != null,
                                onSubmit = submit,
                            )
                        },
                    enabled = enabled,
                    label = label,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = { submit() },
                    placeholder = placeholder,
                )
            },
            {
                if (hasText) {
                    RisoIconButton(
                        onClick = { if (isCurrentEnabled) currentOnClear() },
                        contentDescription = clearLabel,
                        modifier = Modifier
                            .focusRequester(clearFocus)
                            .onFocusChanged { isClearFocused = it.hasFocus },
                        enabled = enabled,
                    ) { RisoGlyph(glyph = RisoGlyphKind.Close) }
                }
            },
        ),
        modifier = modifier.intrinsicLimits(),
        measurePolicy = rememberSearchMeasurePolicy(),
    )
}

@Composable
private fun rememberSearchMeasurePolicy(): SearchFieldMeasurePolicy {
    val gap = RisoTheme.spacing.small.nonNegativeFinite()
    val touchTarget = RisoTheme.layout.minimumTouchTarget.nonNegativeFinite()
    val glyphSize = RisoTheme.layout.glyphSize.nonNegativeFinite()
    val reservedButtonWidth = max(a = touchTarget, b = glyphSize + gap * 2)
    val bodyFontSize = RisoTheme.typography.body.fontSize
        .takeIf { it.isSp && it.value.isFinite() && it.value > 0f }
        ?: DEFAULT_SEARCH_BODY_FONT_SIZE
    val emWidth = with(LocalDensity.current) { bodyFontSize.toDp().nonNegativeFinite() }
    val minimumFieldWidth = max(
        a = touchTarget * MIN_SEARCH_FIELD_TOUCH_TARGETS,
        b = emWidth * MIN_SEARCH_FIELD_EM_COUNT,
    )
    return remember(key1 = gap, key2 = reservedButtonWidth, key3 = minimumFieldWidth) {
        SearchFieldMeasurePolicy(
            gap = gap,
            reservedButtonWidth = reservedButtonWidth,
            minimumFieldWidth = minimumFieldWidth,
        )
    }
}

@Suppress("NoCallbacksInFunctions")
internal class SearchSubmitKeys {
    @Suppress("AvoidVarsExceptWithDelegate")
    private var activeKeys: Set<Key> = emptySet()

    fun onKey(event: KeyEvent, isEnabled: Boolean, isComposing: Boolean, onSubmit: () -> Unit): Boolean {
        if (event.key != Key.Enter && event.key != Key.NumPadEnter) return false
        return when (event.type) {
            KeyEventType.KeyDown -> onKeyDown(
                event = event,
                isEnabled = isEnabled,
                isComposing = isComposing,
                onSubmit = onSubmit,
            )

            KeyEventType.KeyUp -> onKeyUp(event.key)

            else -> false
        }
    }

    // Takes every press that the text field would submit by itself: it does so for Shift+Enter and Ctrl+Enter, while
    // the keyboard is composing text, and again for each repeat of a held key.
    private fun onKeyDown(event: KeyEvent, isEnabled: Boolean, isComposing: Boolean, onSubmit: () -> Unit): Boolean {
        val isTaken = isEnabled && !event.isAltPressed && !event.isMetaPressed
        activeKeys = if (isTaken) activeKeys + event.key else activeKeys - event.key
        val isModified = event.isCtrlPressed || event.isShiftPressed
        val isDeliberate = event.nativeKeyEvent.repeatCount == 0 && !isModified && !isComposing
        if (isTaken && isDeliberate) onSubmit()
        return isTaken
    }

    private fun onKeyUp(key: Key): Boolean {
        val isActive = key in activeKeys
        activeKeys = activeKeys - key
        return isActive
    }
}

private class SearchFieldMeasurePolicy(
    private val gap: Dp,
    private val reservedButtonWidth: Dp,
    private val minimumFieldWidth: Dp,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (fieldNodes, clearNodes) = twoSlots(measurables)
        val fieldNode = checkNotNull(fieldNodes.singleOrNull())
        val clearNode = clearNodes.singleOrNull()
        val gapPx = gap.roundToPx().coerceAtLeast(minimumValue = 0)
        val reservedPx = reservedButtonWidth.roundToPx().coerceAtLeast(minimumValue = 0)
        val isStacked = isStackedWidth(
            width = constraints.maxWidth,
            gapPx = gapPx,
            reservedPx = reservedPx,
            minFieldPx = minimumFieldWidth.roundToPx().coerceAtLeast(minimumValue = 0),
        )
        return if (isStacked) {
            measureStacked(fieldNode = fieldNode, clearNode = clearNode, constraints = constraints, gapPx = gapPx)
        } else {
            measureSideBySide(
                fieldNode = fieldNode,
                clearNode = clearNode,
                constraints = constraints,
                gapPx = gapPx,
                reservedPx = reservedPx,
            )
        }
    }

    private fun MeasureScope.measureSideBySide(
        fieldNode: Measurable,
        clearNode: Measurable?,
        constraints: Constraints,
        gapPx: Int,
        reservedPx: Int,
    ): MeasureResult {
        val clear = clearNode?.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
        val trailingPx = maxOf(a = reservedPx, b = clear?.width ?: 0)
        val fieldConstraints = if (constraints.hasBoundedWidth) {
            val fieldMaxW = (constraints.maxWidth - gapPx - trailingPx).coerceAtLeast(minimumValue = 0)
            val fieldMinW = (constraints.minWidth - gapPx - trailingPx).coerceIn(
                minimumValue = 0,
                maximumValue = fieldMaxW,
            )
            Constraints(minWidth = fieldMinW, maxWidth = fieldMaxW, minHeight = 0, maxHeight = constraints.maxHeight)
        } else {
            Constraints(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0, maxHeight = constraints.maxHeight)
        }
        val field = fieldNode.measure(fieldConstraints)
        val width = constraints.constrainWidth(layoutSize(total = field.width.toLong() + gapPx + trailingPx))
        val height = constraints.constrainHeight(maxOf(a = field.height, b = clear?.height ?: 0))
        return layout(width = width, height = height) {
            field.placeRelative(x = 0, y = 0)
            clear?.let { button ->
                button.placeRelative(
                    x = (width - button.width).coerceAtLeast(minimumValue = 0),
                    y = (field.height - button.height).coerceAtLeast(minimumValue = 0),
                )
            }
        }
    }

    private fun MeasureScope.measureStacked(
        fieldNode: Measurable,
        clearNode: Measurable?,
        constraints: Constraints,
        gapPx: Int,
    ): MeasureResult {
        val field = fieldNode.measure(
            Constraints(
                minWidth = constraints.minWidth,
                maxWidth = constraints.maxWidth,
                minHeight = 0,
                maxHeight = constraints.maxHeight,
            ),
        )
        val clear = clearNode?.measure(Constraints(maxWidth = constraints.maxWidth))
        val width = constraints.constrainWidth(maxOf(a = field.width, b = clear?.width ?: 0))
        val totalHeight = if (clear != null) {
            layoutSize(total = field.height.toLong() + gapPx + clear.height)
        } else {
            field.height
        }
        val height = constraints.constrainHeight(totalHeight)
        return layout(width = width, height = height) {
            field.placeRelative(x = 0, y = 0)
            clear?.let { button ->
                button.placeRelative(
                    x = (width - button.width).coerceAtLeast(minimumValue = 0),
                    y = field.height + gapPx,
                )
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (fieldNodes, clearNodes) = twoSlots(measurables)
        val safeHeight = intrinsicCrossAxis(height)
        val fieldWidth = checkNotNull(fieldNodes.singleOrNull()).minIntrinsicWidth(safeHeight)
        val clearWidth = clearNodes.singleOrNull()?.minIntrinsicWidth(safeHeight) ?: 0
        return intrinsicSize(
            total = maxOf(a = fieldWidth, b = clearWidth).toLong(),
            otherAxis = height,
            isUnbounded = fieldWidth == Constraints.Infinity || clearWidth == Constraints.Infinity,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (fieldNodes, clearNodes) = twoSlots(measurables)
        val safeHeight = intrinsicCrossAxis(height)
        val gapPx = gap.roundToPx().coerceAtLeast(minimumValue = 0)
        val reservedPx = reservedButtonWidth.roundToPx().coerceAtLeast(minimumValue = 0)
        val fieldWidth = checkNotNull(fieldNodes.singleOrNull()).maxIntrinsicWidth(safeHeight)
        val clearWidth = clearNodes.singleOrNull()?.maxIntrinsicWidth(safeHeight) ?: 0
        val trailingPx = maxOf(a = reservedPx, b = clearWidth)
        return intrinsicSize(
            total = fieldWidth.toLong() + gapPx + trailingPx,
            otherAxis = height,
            isUnbounded = fieldWidth == Constraints.Infinity || clearWidth == Constraints.Infinity,
        )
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
        val (fieldNodes, clearNodes) = twoSlots(measurables)
        val fieldNode = checkNotNull(fieldNodes.singleOrNull())
        val clearNode = clearNodes.singleOrNull()
        val gapPx = gap.roundToPx().coerceAtLeast(minimumValue = 0)
        val reservedPx = reservedButtonWidth.roundToPx().coerceAtLeast(minimumValue = 0)
        val minFieldPx = minimumFieldWidth.roundToPx().coerceAtLeast(minimumValue = 0)
        val isStacked = isStackedWidth(width = width, gapPx = gapPx, reservedPx = reservedPx, minFieldPx = minFieldPx)
        val total = if (isStacked) {
            val fieldH = fieldNode.measureHeight(intrinsicCrossAxis(width))
            val clearH = clearNode?.measureHeight(intrinsicCrossAxis(width)) ?: 0
            if (clearNode != null) fieldH.toLong() + gapPx + clearH else fieldH.toLong()
        } else {
            val fieldWidth = if (width == Constraints.Infinity) {
                Constraints.Infinity
            } else {
                (width - gapPx - reservedPx).coerceAtLeast(minimumValue = 0)
            }
            val fieldH = fieldNode.measureHeight(intrinsicCrossAxis(fieldWidth))
            val clearH = clearNode?.measureHeight(intrinsicCrossAxis(reservedPx)) ?: 0
            maxOf(a = fieldH, b = clearH).toLong()
        }
        return intrinsicSize(total = total, otherAxis = width, isUnbounded = false)
    }
}

private fun isStackedWidth(width: Int, gapPx: Int, reservedPx: Int, minFieldPx: Int): Boolean =
    width != Constraints.Infinity && width.toLong() < minFieldPx.toLong() + gapPx + reservedPx
