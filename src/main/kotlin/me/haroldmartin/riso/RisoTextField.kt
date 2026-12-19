package me.haroldmartin.riso

import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.clearTextSubstitution
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.isShowingTextSubstitution
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setTextSubstitution
import androidx.compose.ui.semantics.showTextSubstitution
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.textSubstitution
import androidx.compose.ui.text.AnnotatedString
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
    val translation = remember(label) { label?.let(::LabelTranslation) }
    // A new label rebuilds the labelled block, and the supporting text moves into the new one instead of being
    // recreated, so it keeps its node and any translation shown in it.
    val supporting = remember {
        movableContentOf { text: String?, color: Color, isErrorText: Boolean ->
            if (text != null) SupportingText(text = text, color = color, isError = isErrorText)
        }
    }
    FieldLayout(
        drawnLabel = {
            if (translation != null) {
                Text(
                    text = translation.shown,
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
                    .indication(interactionSource, rememberRisoFocusIndication(shape = shape, outlined = true))
                    .border(width = borderWidth, color = borderColor, shape = shape)
                    .padding(RisoTheme.spacing.small),
                contentAlignment = Alignment.CenterStart,
            ) {
                innerTextField()
            }
        },
        // Keyed on the label: Android sends a translation response to a node's id, so a late response for an old
        // label finds no node instead of translating the new one. The input box stays outside, so it keeps its focus.
        labelledBlock = {
            key(label) {
                LabelledBlock(translation = translation, spokenSupportingText = supportingText.takeUnless { isError }) {
                    supporting(supportingText, contentColor, isError)
                }
            }
        },
    )
}

@Composable
private fun SupportingText(text: String, color: Color, isError: Boolean) {
    Text(
        text = text,
        color = color,
        style = RisoTheme.typography.supporting,
        // An error's supporting text is already announced as the field's error, so don't read it twice.
        modifier = (if (isError) Modifier.clearAndSetSemantics {} else Modifier)
            .padding(top = RisoTheme.spacing.extraSmall),
    )
}

// Lays the field out like a Column: the drawn label, the input box, then the supporting text, which sits inside the
// labelled block. The block covers all three, so its label stays visible to accessibility while any part of the field
// is on screen. A taller minimum from the caller applies to the whole field, below the supporting text.
@Composable
private fun FieldLayout(
    drawnLabel: @Composable () -> Unit,
    inputBox: @Composable () -> Unit,
    labelledBlock: @Composable () -> Unit,
) {
    Layout(contents = listOf(labelledBlock, drawnLabel, inputBox)) { (blockNodes, labelNodes, boxNodes), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val labels = labelNodes.map { node -> node.measure(loose) }
        val boxes = boxNodes.map { node -> node.measure(loose.below(labels.sumOf { label -> label.height })) }
        val rows = labels + boxes
        val tops = rows.runningFold(initial = 0) { top, row -> top + row.height }
        // The block starts at the field's top and puts the supporting text right below the label and input box, so its
        // minimum height is their height, not the field's minimum.
        val blockConstraints = Constraints(
            minWidth = constraints.constrainWidth(rows.maxOfOrNull { row -> row.width } ?: 0),
            maxWidth = constraints.maxWidth,
            minHeight = tops[rows.size].coerceAtMost(constraints.maxHeight),
            maxHeight = constraints.maxHeight,
        )
        val blocks = blockNodes.map { node -> node.measure(blockConstraints) }
        layout(
            width = blocks.maxOfOrNull { block -> block.width } ?: blockConstraints.minWidth,
            height = constraints.constrainHeight(
                blocks.maxOfOrNull { block -> block.height } ?: blockConstraints.minHeight,
            ),
        ) {
            blocks.forEach { block -> block.placeRelative(x = 0, y = 0) }
            rows.forEachIndexed { index, row -> row.placeRelative(x = 0, y = tops[index]) }
        }
    }
}

// The field's label for accessibility, holding the supporting text. Compose drops a node from accessibility when later
// siblings cover all of it, but never because of its own children, so the label stays while only the supporting text
// shows. Measured with the label and input box's height as its minimum height, it places its content below it.
@Composable
private fun LabelledBlock(
    translation: LabelTranslation?,
    spokenSupportingText: String?,
    content: @Composable () -> Unit,
) {
    val semantics = if (translation != null) {
        Modifier.labelSemantics(translation = translation, spokenSupportingText = spokenSupportingText)
    } else {
        Modifier
    }
    Layout(content = content, modifier = semantics) { nodes, constraints ->
        val top = constraints.minHeight
        val placeables = nodes.map { node ->
            node.measure(constraints.copy(minWidth = 0, minHeight = 0).below(top))
        }
        val tops = placeables.runningFold(initial = top) { y, placeable -> y + placeable.height }
        layout(
            width = constraints.constrainWidth(placeables.maxOfOrNull { placeable -> placeable.width } ?: 0),
            height = constraints.constrainHeight(tops[placeables.size]),
        ) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(x = 0, y = tops[index]) }
        }
    }
}

// What's left of these constraints below a given height, like a Column gives each child.
private fun Constraints.below(height: Int): Constraints =
    if (hasBoundedHeight) copy(maxHeight = (maxHeight - height).coerceAtLeast(minHeight)) else this

// A label and Android's view translation of it: the translated text, once it arrives, and whether it's shown.
private class LabelTranslation(val label: String) {
    var substitution by mutableStateOf<String?>(null)
    var isShowing by mutableStateOf(false)

    // The translation while it's shown, else the original label.
    val shown: String
        get() = substitution?.takeIf { isShowing } ?: label
}

// The label node takes Android's view translation itself, and both the drawn label and the label TalkBack reads
// follow it. A Compose Text that took the translation would draw it but keep announcing the original.
private fun Modifier.labelSemantics(translation: LabelTranslation, spokenSupportingText: String?): Modifier {
    // Read while composing, so showing or clearing the translation recomposes and refreshes these semantics.
    val shown = translation.shown
    val translated = translation.substitution
    val isShowingTranslation = translated != null && translation.isShowing
    return semantics {
        // The text stays the original: it's what Android's view translation and content capture read. TalkBack reads
        // a content description before text, so while the translation is shown it carries that instead. TalkBack
        // then skips this node's children, so the description also carries the supporting text it holds.
        text = AnnotatedString(translation.label)
        if (isShowingTranslation) {
            contentDescription = listOfNotNull(shown, spokenSupportingText).joinToString(separator = ", ")
        }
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
