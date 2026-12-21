@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * An outlined text field backed by a [TextFieldState]. Focus shows the focus ring inside the outline. An error shows a
 * strong outline and, unless turned off, [RisoGlyphs.Error] at the end of the input box. It is announced on the
 * editable field with [supportingText], or with a generic localized message when there is none, which is also shown
 * below the box unless turned off. The label is announced with the editable field whenever any part of the field is
 * on screen, whether or not the field has text.
 *
 * @param state Holds the text and selection. Create it with `rememberTextFieldState()`.
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param isError Whether the current text is invalid.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param showErrorGlyph Whether an error draws [RisoGlyphs.Error], or `null` for [RisoFieldTokens.showErrorGlyph].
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
            modifier = FieldIntrinsicLimits.labelSemantics(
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
                    isFocused = isFocused,
                    innerTextField = innerTextField,
                )
            }
            supporting(supportingTranslation, contentColor, isError)
        }
    }
}

// The outlined box around the editor, with the error glyph at its end when glyphColor isn't null.
@Composable
private fun InputBox(
    border: BorderStroke,
    shape: Shape,
    glyphColor: Color?,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val glyphSpace = if (glyphColor != null) RisoTheme.layout.glyphSize + RisoTheme.spacing.small else 0.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoFocusRing(outline = shape, isFocused = isFocused)
            .border(border = border, shape = shape)
            .padding(RisoTheme.spacing.small),
        contentAlignment = Alignment.CenterStart,
    ) {
        // The editor comes first, so adding or removing the glyph after it never recreates it. Filling the bounded
        // width while propagating minWidth keeps BiDi/TextAlign intact, while remaining a no-op in unbounded rows.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = glyphSpace),
            propagateMinConstraints = true,
        ) { innerTextField() }
        if (glyphColor != null) {
            RisoGlyph(glyph = RisoGlyphs.Error, modifier = Modifier.align(Alignment.CenterEnd), color = glyphColor)
        }
    }
}

// Column uses a child's natural height as the limit for a width query. With thousands of lines that
// height can exceed what Compose can encode in Constraints. Limit only the intrinsic queries, so a
// scrolling parent can still measure the full field at unbounded height.
private data object FieldIntrinsicLimits : ModifierNodeElement<FieldIntrinsicLimitsNode>() {
    override fun create(): FieldIntrinsicLimitsNode = FieldIntrinsicLimitsNode()

    override fun update(node: FieldIntrinsicLimitsNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "fieldIntrinsicLimits"
    }
}

private class FieldIntrinsicLimitsNode :
    Modifier.Node(),
    LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val child = measurable.measure(constraints)
        return layout(width = child.width, height = child.height) { child.place(x = 0, y = 0) }
    }

    // Clamp the incoming height so the inner Column doesn't pass an unrepresentable child height to InputBox's padding.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicSize(
            total = measurable.minIntrinsicWidth(
                height.coerceIn(minimumValue = 0, maximumValue = MAX_CONSTRAINTS_DIMENSION),
            ).toLong(),
            otherAxis = height,
        )

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicSize(
            total = measurable.maxIntrinsicWidth(
                height.coerceIn(minimumValue = 0, maximumValue = MAX_CONSTRAINTS_DIMENSION),
            ).toLong(),
            otherAxis = height,
        )

    // A parent using IntrinsicSize turns the reported height back into a finite constraint and may add padding or
    // siblings around the field.
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicSize(total = measurable.minIntrinsicHeight(width).toLong(), otherAxis = width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicSize(total = measurable.maxIntrinsicHeight(width).toLong(), otherAxis = width)
}
