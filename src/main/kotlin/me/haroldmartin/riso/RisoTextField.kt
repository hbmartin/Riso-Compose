package me.haroldmartin.riso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp

// Fractions of the body font size for the text in a narrow field: room for two digits, for which the field gives up
// corner clearance, and one digit plus the cursor, without which it hides the error glyph.
private val DEFAULT_BODY_FONT_SIZE = 16.sp
private const val WANTED_TEXT_WIDTH_FACTOR = 1.5f
private const val MINIMUM_TEXT_WIDTH_FACTOR = 0.75f
private val SAMPLE_LINE = AnnotatedString("0")
private val EMPTY_SAMPLE_LINE = AnnotatedString("")
private val TWO_SAMPLE_LINES = AnnotatedString("0\n0")
private val TWO_SAMPLE_LINES_EMPTY_LAST = AnnotatedString("0\n")
private val THREE_SAMPLE_LINES = AnnotatedString("0\n0\n0")
private val THREE_SAMPLE_LINES_EMPTY_LAST = AnnotatedString("0\n0\n")

// One, two and three lines, each with and without an empty last line.
private const val SAMPLE_COUNT = 6

/**
 * An outlined text field backed by a [TextFieldState]. Focus shows the focus ring inside the outline, and the input box
 * pads its text by at least [RisoSpacing.small] plus corner clearance for fixed corners in [RisoShapes.control]
 * (percentage corners widen only the sides, by what they need in a one-line box, because the box wraps its text height;
 * use fixed corners for rounded or pill fields with several lines). An error shows a strong outline and, unless turned
 * off, [RisoGlyphs.Error] at the end of the input box. A narrow field gives up corner clearance to leave room for its
 * text and the glyph beside it, and hides the glyph when there still isn't enough. The error is announced on the
 * editable field with [supportingText], or with a generic localized message when there is none, which is also shown
 * below the box unless turned off. The label is announced with the editable field whenever any part of the field is on
 * screen, whether or not the field has text.
 *
 * @param state Holds the text and selection. Create it with `rememberTextFieldState()`.
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param isError Whether the current text is invalid.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param showErrorGlyph Whether an error draws [RisoGlyphs.Error] where the field has room for it, or `null` for
 * [RisoFieldTokens.showErrorGlyph].
 * @param showFallbackError Whether an error without [supportingText] shows the generic message, or `null` for
 * [RisoFieldTokens.showFallbackError].
 * @param lineLimits Whether the field stays on one line or how many lines it shows.
 * @param keyboardOptions The software keyboard options.
 * @param onKeyboardAction Handles the keyboard's action button, or `null` for the default behavior.
 * @param inputTransformation Filters or changes what the user types before it reaches [state], or `null` for none.
 * @param outputTransformation Changes how the text is displayed without changing [state], for example to format a
 * number, or `null` for none.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    showErrorGlyph: Boolean? = null,
    showFallbackError: Boolean? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val contentColor = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    val fields = RisoTheme.fields
    val fallbackErrorMessage = stringResource(R.string.riso_invalid_input)
    val visibleSupportingText = supportingText?.takeIf { it.isNotBlank() }
    val errorMessage = if (isError) visibleSupportingText ?: fallbackErrorMessage else null
    val isFallbackShown = showFallbackError ?: fields.showFallbackError
    val shownSupportingText = visibleSupportingText ?: errorMessage?.takeIf { isFallbackShown }
    val isGlyphWanted = showErrorGlyph ?: fields.showErrorGlyph
    val isGlyphShown = isError && isGlyphWanted

    BasicTextField(
        state = state,
        // The decorated field is one semantics node, so the editable text, label and error are announced together.
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { if (errorMessage != null) error(errorMessage) },
        enabled = enabled,
        inputTransformation = inputTransformation,
        textStyle = RisoTheme.typography.body.copy(color = contentColor),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        cursorBrush = SolidColor(contentColor),
        outputTransformation = outputTransformation,
        decorator = { innerTextField ->
            TextFieldDecoration(
                label = label,
                supportingText = shownSupportingText,
                isError = isError,
                showErrorGlyph = isGlyphShown,
                enabled = enabled,
                maxLines = lineLimits.maxLines(),
                isFocused = { isFocused },
                innerTextField = innerTextField,
            )
        },
    )
}

@Composable
@Suppress("LongParameterList")
private fun TextFieldDecoration(
    label: String?,
    supportingText: String?,
    isError: Boolean,
    showErrorGlyph: Boolean,
    enabled: Boolean,
    maxLines: Int,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val colors = RisoTheme.colors
    val contentColor = if (enabled) colors.content else colors.disabled
    val borderColor = if (enabled) colors.outline else colors.disabled
    val borderWidth = if (isError) RisoTheme.borders.strong else RisoTheme.borders.standard
    val shape = RisoTheme.shapes.control
    val labelTranslation = remember(label) { label?.let(::TextTranslation) }
    // The field announces errors in the source language. An error has no helper translation actions, so
    // discard any substitution on the role change, even if the text is identical.
    val supportingTranslation = remember(supportingText, isError) { supportingText?.let(::TextTranslation) }
    // A new label rebuilds the labelled column, and the input box and the supporting text move into the new one
    // instead of being recreated: the editor keeps its focus and state, and the supporting text its node and
    // translation.
    val inputBox = remember { movableContentOf { content: @Composable () -> Unit -> content() } }
    val supporting = remember {
        movableContentOf { translation: TextTranslation?, color: Color, isErrorText: Boolean ->
            if (translation != null) {
                // Give each helper its own node so late Android responses cannot target a later helper.
                key(translation) {
                    SupportingText(
                        translation = translation,
                        color = color,
                        isError = isErrorText,
                    )
                }
            }
        }
    }
    // Keyed on the label: Android sends a translation response to a node's id, so a late response for an old label
    // finds no node instead of translating the new one. The labelled column holds the whole field at the caller's size,
    // so its label stays visible to accessibility while any part of the field is on screen: Compose drops a node when
    // later siblings cover all of it, but never because of its own children.
    key(label) {
        Column(
            modifier = Modifier.intrinsicLimits().labelSemantics(
                label = labelTranslation,
                supporting = supportingTranslation,
                isError = isError,
            ),
        ) {
            if (labelTranslation != null) {
                Text(
                    text = labelTranslation.shown,
                    color = contentColor,
                    style = RisoTheme.typography.label,
                    // The column announces the label, its translation included, so it's announced once.
                    modifier = Modifier
                        .clearAndSetSemantics {}
                        .padding(bottom = RisoTheme.spacing.extraSmall),
                )
            }
            inputBox {
                InputBox(
                    border = BorderStroke(width = borderWidth, color = borderColor),
                    shape = shape,
                    glyphColor = contentColor.takeIf { showErrorGlyph },
                    maxLines = maxLines,
                    isFocused = isFocused,
                    innerTextField = innerTextField,
                )
            }
            supporting(supportingTranslation, contentColor, isError)
        }
    }
}

// The most lines the field shows at a time, however long its text is.
private fun TextFieldLineLimits.maxLines(): Int = when (this) {
    is TextFieldLineLimits.SingleLine -> 1
    is TextFieldLineLimits.MultiLine -> maxHeightInLines
}

// The heights the input box clears its percentage corners at. The heights of one line of text and of two, and what each
// further line adds to them, are measured because they depend on the font, on how the style trims its line height, on
// Android's non-linear font scaling and on the layout direction: in a right-to-left layout, a second line can add more
// than the lines after it. Each is the taller of the lines with and without an empty last line, which Compose trims
// differently. Multi-line heights are only measured when a multi-line field shows an error glyph.
@Composable
private fun percentageSideClearance(style: TextStyle, glyphSize: Dp, maxLines: Int): PercentageSideClearance {
    // The heights aren't remembered: a font that loads later recomposes this with the same measurer and style. The
    // measurer's cache keeps them until then, and measures again once the font has loaded.
    val measurer = rememberTextMeasurer(cacheSize = SAMPLE_COUNT)
    val oneLine = maxOf(
        a = measurer.measure(text = SAMPLE_LINE, style = style).size.height,
        b = measurer.measure(text = EMPTY_SAMPLE_LINE, style = style).size.height,
    )
    val multiline = if (maxLines > 1 && glyphSize > 0.dp) {
        val twoFilled = measurer.measure(text = TWO_SAMPLE_LINES, style = style).size.height
        val twoEmptyLast = measurer.measure(text = TWO_SAMPLE_LINES_EMPTY_LAST, style = style).size.height
        val threeFilled = measurer.measure(text = THREE_SAMPLE_LINES, style = style).size.height
        val threeEmptyLast = measurer.measure(text = THREE_SAMPLE_LINES_EMPTY_LAST, style = style).size.height
        val addedLine = maxOf(a = threeFilled - twoFilled, b = threeEmptyLast - twoEmptyLast)
        maxOf(a = twoFilled, b = twoEmptyLast) to addedLine
    } else {
        0 to 0
    }
    val minimumHeight = RisoTheme.layout.minimumTouchTarget
    return with(LocalDensity.current) {
        PercentageSideClearance(
            minimumHeight = minimumHeight,
            lineHeight = oneLine.toDp(),
            twoLineHeight = multiline.first.toDp(),
            addedLineHeight = multiline.second.toDp(),
            glyphDiameter = glyphSize,
            maxLines = maxLines,
        )
    }
}

// The outlined box around the editor, with the error glyph at its end when glyphColor isn't null and there's room.
@Composable
@Suppress("LongParameterList")
private fun InputBox(
    border: BorderStroke,
    shape: CornerBasedShape,
    glyphColor: Color?,
    maxLines: Int,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val body = RisoTheme.typography.body
    val bodyFontSize = body.fontSize
        .takeIf { it.isSp && it.value.isFinite() && it.value > 0f }
        ?: DEFAULT_BODY_FONT_SIZE
    val glyphSize = if (glyphColor != null) RisoTheme.layout.glyphSize.nonNegativeFinite() else 0.dp
    val glyphSpace = if (glyphColor != null) {
        glyphSize + RisoTheme.spacing.small.nonNegativeFinite()
    } else {
        0.dp
    }
    // Scale the font size before taking fractions of it: Android's non-linear font scaling isn't proportional.
    val emWidth = with(LocalDensity.current) { bodyFontSize.toDp().nonNegativeFinite() }
    val wantedText = emWidth * WANTED_TEXT_WIDTH_FACTOR
    val contentWidths = ContentWidths(
        required = glyphSpace + emWidth * MINIMUM_TEXT_WIDTH_FACTOR,
        wanted = glyphSpace + wantedText,
        reduced = wantedText,
    )
    val measurePolicy = remember(key1 = glyphSpace, key2 = contentWidths.required) {
        InputBoxMeasurePolicy(glyphSpace = glyphSpace, minimumWidth = contentWidths.required)
    }
    Layout(
        content = {
            // The editor comes first, so adding or removing the glyph after it never recreates it. Filling the bounded
            // width while propagating minWidth keeps BiDi/TextAlign intact, while remaining a no-op in unbounded rows.
            Box(modifier = Modifier.fillMaxWidth(), propagateMinConstraints = true) { innerTextField() }
            if (glyphColor != null) {
                RisoGlyph(glyph = RisoGlyphs.Error, color = glyphColor)
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoFocusRing(outline = shape, isFocused = isFocused)
            .clip(shape)
            .background(RisoTheme.colors.surface)
            .border(border = border, shape = shape)
            .ringClearancePadding(
                minimumPadding = RisoTheme.spacing.small,
                shape = shape,
                outlineWidth = RisoTheme.borders.strong,
                percentageSides = percentageSideClearance(
                    style = body,
                    glyphSize = glyphSize,
                    maxLines = maxLines,
                ),
                contentWidths = contentWidths,
            ),
        measurePolicy = measurePolicy,
    )
}

// Lays out the editor with an optional trailing error glyph that hides below minimumWidth. Width intrinsics reserve at
// least minimumWidth when the glyph is present so a parent sizing to intrinsic width keeps the glyph visible.
private class InputBoxMeasurePolicy(private val glyphSpace: Dp, private val minimumWidth: Dp) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val editor = checkNotNull(measurables.firstOrNull())
        val glyph = measurables.getOrNull(index = 1)
        val hasRoom = glyph != null && constraints.maxWidth >= minimumWidthPx()
        val endPadding = if (hasRoom) glyphSpacePx() else 0
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val editorPlaceable = editor.measure(loose.offset(horizontal = -endPadding))
        val glyphPlaceable = if (hasRoom) glyph.measure(loose) else null
        val width = constraints.constrainWidth(
            layoutSize(
                total = maxOf(
                    a = editorPlaceable.width.toLong() + endPadding,
                    b = (glyphPlaceable?.width ?: 0).toLong(),
                ),
            ),
        )
        val height = constraints.constrainHeight(
            maxOf(a = editorPlaceable.height, b = glyphPlaceable?.height ?: 0),
        )
        return layout(width = width, height = height) {
            editorPlaceable.placeRelative(
                x = 0,
                y = Alignment.CenterVertically.align(size = editorPlaceable.height, space = height),
            )
            glyphPlaceable?.placeRelative(
                x = width - glyphPlaceable.width,
                y = Alignment.CenterVertically.align(size = glyphPlaceable.height, space = height),
            )
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        intrinsicWidth(measurables = measurables, height = height) { child, safeHeight ->
            child.minIntrinsicWidth(safeHeight)
        }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        intrinsicWidth(measurables = measurables, height = height) { child, safeHeight ->
            child.maxIntrinsicWidth(safeHeight)
        }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        intrinsicHeight(measurables = measurables, width = width) { child, safeWidth ->
            child.minIntrinsicHeight(safeWidth)
        }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        intrinsicHeight(measurables = measurables, width = width) { child, safeWidth ->
            child.maxIntrinsicHeight(safeWidth)
        }

    private fun IntrinsicMeasureScope.intrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
        measure: (IntrinsicMeasurable, Int) -> Int,
    ): Int {
        val safeHeight = intrinsicCrossAxis(height)
        val editorWidth = measure(checkNotNull(measurables.firstOrNull()), safeHeight)
        val glyph = measurables.getOrNull(index = 1)
        return if (glyph == null || editorWidth == Constraints.Infinity) {
            editorWidth
        } else {
            val glyphWidth = measure(glyph, safeHeight)
            val total = maxOf(
                a = editorWidth.toLong() + glyphSpacePx(),
                b = maxOf(a = minimumWidthPx(), b = glyphWidth).toLong(),
            )
            total.coerceAtMost(maximumValue = (Constraints.Infinity - 1).toLong()).toInt()
        }
    }

    private fun IntrinsicMeasureScope.intrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
        measure: (IntrinsicMeasurable, Int) -> Int,
    ): Int {
        val safeWidth = intrinsicCrossAxis(width)
        val glyph = measurables.getOrNull(index = 1)
        val hasRoom = glyph != null && safeWidth >= minimumWidthPx()
        val editorWidth = if (hasRoom && safeWidth != Constraints.Infinity) {
            (safeWidth - glyphSpacePx()).coerceAtLeast(minimumValue = 0)
        } else {
            safeWidth
        }
        val editorHeight = measure(checkNotNull(measurables.firstOrNull()), editorWidth)
        val glyphHeight = if (hasRoom) measure(glyph, safeWidth) else 0
        return maxOf(a = editorHeight, b = glyphHeight)
    }

    private fun Density.glyphSpacePx(): Int = glyphSpace.nonNegativeFinite().roundToPx()

    private fun Density.minimumWidthPx(): Int = minimumWidth.nonNegativeFinite().roundToPx()
}
