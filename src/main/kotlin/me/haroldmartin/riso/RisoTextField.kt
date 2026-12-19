package me.haroldmartin.riso

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.clearTextSubstitution
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.isShowingTextSubstitution
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setTextSubstitution
import androidx.compose.ui.semantics.showTextSubstitution
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.textSubstitution
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

/**
 * An outlined text field backed by a [TextFieldState]. Focus shows the focus ring inside the outline. An error shows a
 * strong outline and is announced on the editable field with [supportingText], or with a generic localized message
 * when there is none. The label is announced with the editable field whenever any part of the field is on screen,
 * whether or not the field has text.
 *
 * @param state Holds the text and selection. Create it with `rememberTextFieldState()`.
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param isError Whether the current text is invalid.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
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
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    val fallbackErrorMessage = stringResource(R.string.riso_invalid_input)
    val errorMessage = if (isError) supportingText ?: fallbackErrorMessage else null

    BasicTextField(
        state = state,
        // The decorated field is one semantics node, so the editable text, label and error are announced together.
        modifier = modifier.semantics { if (errorMessage != null) error(errorMessage) },
        enabled = enabled,
        inputTransformation = inputTransformation,
        textStyle = RisoTheme.typography.body.copy(color = contentColor),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(contentColor),
        outputTransformation = outputTransformation,
        decorator = { innerTextField ->
            TextFieldDecoration(
                label = label,
                supportingText = supportingText,
                isError = isError,
                enabled = enabled,
                interactionSource = interactionSource,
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
    enabled: Boolean,
    interactionSource: InteractionSource,
    innerTextField: @Composable () -> Unit,
) {
    val colors = RisoTheme.colors
    val contentColor = if (enabled) colors.content else colors.disabled
    val borderColor = if (enabled) colors.outline else colors.disabled
    val borderWidth = if (isError) RisoTheme.borders.strong else RisoTheme.borders.standard
    val shape = RisoTheme.shapes.control
    val focused = interactionSource.collectIsFocusedAsState()
    val labelTranslation = remember(label) { label?.let(::TextTranslation) }
    val supportingTranslation = remember(supportingText) { supportingText?.let(::TextTranslation) }
    // A new label rebuilds the labelled block, and the supporting text moves into the new one instead of being
    // recreated, so it keeps its node and any translation shown in it.
    val supporting = remember {
        movableContentOf { translation: TextTranslation?, color: Color, isErrorText: Boolean ->
            // Keyed on its text, so a late translation of an old supporting text finds no node.
            if (translation != null) {
                key(translation.source) {
                    SupportingText(translation = translation, color = color, isError = isErrorText)
                }
            }
        }
    }
    FieldLayout(
        drawnLabel = {
            if (labelTranslation != null) {
                Text(
                    text = labelTranslation.shown,
                    color = contentColor,
                    style = RisoTheme.typography.label,
                    // The labelled block announces the label, its translation included, so it's announced once.
                    modifier = Modifier
                        .clearAndSetSemantics {}
                        .padding(bottom = RisoTheme.spacing.extraSmall),
                )
            }
        },
        inputBox = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
                    .risoFocusRing(outline = shape) { focused.value }
                    .border(width = borderWidth, color = borderColor, shape = shape)
                    .padding(RisoTheme.spacing.small),
                contentAlignment = Alignment.CenterStart,
            ) {
                innerTextField()
            }
        },
        // Keyed on the label: Android sends a translation response to a node's id, so a late response for an old
        // label finds no node instead of translating the new one. The input box stays outside, so it's never moved:
        // it keeps its focus, and its ring.
        labelledBlock = {
            key(label) {
                LabelledBlock(
                    modifier = Modifier.labelSemantics(
                        label = labelTranslation,
                        supporting = supportingTranslation,
                        isError = isError,
                    ),
                ) {
                    supporting(supportingTranslation, contentColor, isError)
                }
            }
        },
    )
}

// Lays the field out like a Column: the drawn label, the input box, then the supporting text, which sits inside the
// labelled block. The block covers the whole field at the caller's size, so its label stays visible to accessibility
// while any part of the field is on screen. A taller minimum from the caller applies to the whole field, below the
// supporting text.
@Composable
private fun FieldLayout(
    drawnLabel: @Composable () -> Unit,
    inputBox: @Composable () -> Unit,
    labelledBlock: @Composable () -> Unit,
) {
    Layout(contents = listOf(labelledBlock, drawnLabel, inputBox), measurePolicy = FieldLayoutPolicy)
}

// The field's contents are the labelled block, the drawn label and the input box. Its intrinsic size is theirs stacked,
// so asking it never runs the measurement below.
private val FieldLayoutPolicy = object : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (blockNodes, labelNodes, boxNodes) = measurables
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val labels = labelNodes.map { node -> node.measure(loose) }
        val boxes = boxNodes.map { node -> node.measure(loose.below(labels.sumOf { label -> label.height })) }
        val rows = labels + boxes
        val tops = rows.runningFold(initial = 0) { top, row -> top + row.height }
        val top = tops[rows.size]
        // The block reports the supporting text's height, so the field knows its height before measuring the block.
        // When the caller bounds the field's height, or sets a minimum taller than its content, the block fills the
        // field. Otherwise, as in a scrolling form, the block is as tall as its content, measured without a bound. Its
        // constraints are clamped to what Constraints can hold, so a pathological size can't throw.
        val natural = top + blockNodes.sumOf { block -> block.maxIntrinsicHeight(width = constraints.maxWidth) }
        val blockHeight = if (constraints.hasBoundedHeight || constraints.minHeight > natural) {
            constraints.constrainHeight(natural)
        } else {
            Constraints.Infinity
        }
        val blockTop = top.coerceAtMost(blockHeight)
        val blockConstraints = Constraints.fitPrioritizingWidth(
            minWidth = constraints.constrainWidth(rows.maxOfOrNull { row -> row.width } ?: 0),
            maxWidth = constraints.maxWidth,
            minHeight = blockTop,
            maxHeight = blockHeight,
        )
        // What clamping took off the block's minimum: the block is placed that much lower, so its content still starts
        // below the input box.
        val shift = blockTop - blockConstraints.minHeight
        val blocks = blockNodes.map { node -> node.measure(blockConstraints) }
        return layout(
            width = blocks.maxOfOrNull { block -> block.width } ?: blockConstraints.minWidth,
            height = constraints.constrainHeight(blocks.maxOfOrNull { block -> block.height + shift } ?: top),
        ) {
            blocks.forEach { block -> block.placeRelative(x = 0, y = shift) }
            rows.forEachIndexed { index, row -> row.placeRelative(x = 0, y = tops[index]) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int = measurables.flatten().maxOfOrNull { measurable -> measurable.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int = measurables.flatten().maxOfOrNull { measurable -> measurable.maxIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = measurables.flatten().sumOf { measurable -> measurable.minIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = measurables.flatten().sumOf { measurable -> measurable.maxIntrinsicHeight(width) }
}

// The field's label for accessibility, holding the supporting text. Compose drops a node from accessibility when later
// siblings cover all of it, but never because of its own children, so the label stays while only the supporting text
// shows.
@Composable
private fun LabelledBlock(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier, measurePolicy = LabelledBlockPolicy)
}

// Measured with the label and input box's height as its minimum height and the field's height as its maximum: it
// places its content below the minimum and is as tall as the maximum, so it covers the whole field. Without a maximum
// it's as tall as its content. It reports only its content's size, so the field can find its height first.
private val LabelledBlockPolicy = object : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val top = constraints.minHeight
        val placeables = measurables.map { measurable ->
            measurable.measure(constraints.copy(minWidth = 0, minHeight = 0).below(top))
        }
        val tops = placeables.runningFold(initial = top) { y, placeable -> y + placeable.height }
        val bottom = tops[placeables.size]
        return layout(
            width = constraints.constrainWidth(placeables.maxOfOrNull { placeable -> placeable.width } ?: 0),
            height = if (constraints.hasBoundedHeight) constraints.maxHeight else bottom,
        ) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(x = 0, y = tops[index]) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOfOrNull { measurable -> measurable.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOfOrNull { measurable -> measurable.maxIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.sumOf { measurable -> measurable.minIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.sumOf { measurable -> measurable.maxIntrinsicHeight(width) }
}

// What's left of these constraints below a given height, like a Column gives each child.
private fun Constraints.below(height: Int): Constraints =
    if (hasBoundedHeight) copy(maxHeight = (maxHeight - height).coerceAtLeast(minHeight)) else this

// The label's semantics, on the node that holds the whole field. TalkBack reads a content description before text and
// then skips the node's children, so while the label's translation shows, the description carries the supporting text
// as it shows too. An error's supporting text is already announced as the field's error, so it's left out.
private fun Modifier.labelSemantics(label: TextTranslation?, supporting: TextTranslation?, isError: Boolean): Modifier {
    if (label == null) return this
    val description = listOfNotNull(label.shown, supporting?.takeUnless { isError }?.shown)
    return semantics(properties = label.translatableSemantics(description = description.joinToString(", ")))
}

@Composable
private fun SupportingText(translation: TextTranslation, color: Color, isError: Boolean) {
    // Read only when accessibility asks for it, so a new layout doesn't recompose the text.
    val layout = remember { mutableStateOf<TextLayoutResult?>(null) }
    // An error's supporting text is already announced as the field's error, so don't read it twice. Otherwise the
    // text takes its translation itself, and keeps Text's layout action, which accessibility services use to find each
    // character on screen and to move through the text line by line. While the translation shows, the layout, what's
    // drawn and what's read are all the translation, so they still match.
    val semantics = if (isError) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier.clearAndSetSemantics {
            translation.translatableSemantics(description = translation.shown)()
            getTextLayoutResult { results -> layout.value?.let(results::add) ?: false }
        }
    }
    Text(
        text = translation.shown,
        color = color,
        style = RisoTheme.typography.supporting,
        onTextLayout = { result -> layout.value = result },
        modifier = semantics.padding(top = RisoTheme.spacing.extraSmall),
    )
}

// A text and Android's view translation of it: the translated text, once it arrives, and whether it's shown.
private class TextTranslation(val source: String) {
    var substitution by mutableStateOf<String?>(null)
    var isShowing by mutableStateOf(false)

    // The translation while it's shown, else the source text.
    val shown: String
        get() = substitution?.takeIf { isShowing } ?: source
}

// The semantics of a text that takes Android's view translation itself, so what's drawn and what TalkBack reads both
// follow it. A Compose Text that took the translation would draw it but keep announcing the original. The text stays
// the source: it's what Android's view translation and content capture read. TalkBack reads a content description
// before text, so while the translation shows, the given description carries it instead. Read while composing, so
// showing or clearing the translation recomposes and refreshes these semantics.
private fun TextTranslation.translatableSemantics(description: String): SemanticsPropertyReceiver.() -> Unit {
    val translation = this
    val translated = substitution
    val isShowingTranslation = translated != null && isShowing
    return {
        text = AnnotatedString(translation.source)
        if (isShowingTranslation) contentDescription = description
        if (translated != null) textSubstitution = AnnotatedString(translated)
        isShowingTextSubstitution = isShowingTranslation
        setTextSubstitution { substitution ->
            translation.substitution = substitution.text
            true
        }
        showTextSubstitution { show ->
            translation.isShowing = show
            translation.substitution != null
        }
        clearTextSubstitution {
            translation.substitution = null
            translation.isShowing = false
            true
        }
    }
}
