package me.haroldmartin.riso

import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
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
    val labelTranslation = remember(label) { label?.let(::TextTranslation) }
    val supportingTranslation = remember(supportingText) { supportingText?.let(::TextTranslation) }
    // A new label rebuilds the labelled column, and the input box and the supporting text move into the new one
    // instead of being recreated: the editor keeps its focus and state, and the supporting text its node and
    // translation.
    val inputBox = remember { movableContentOf { content: @Composable () -> Unit -> content() } }
    val supporting = remember {
        movableContentOf { translation: TextTranslation?, color: Color, isErrorText: Boolean ->
            // Keyed on its text, so a late translation of an old supporting text finds no node.
            if (translation != null) {
                key(translation.source) {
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
            modifier = Modifier.labelSemantics(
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
            }
            supporting(supportingTranslation, contentColor, isError)
        }
    }
}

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
    // An error's supporting text is already announced as the field's error, so don't read it twice.
    val semantics = if (isError) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier.clearAndSetSemantics(properties = translation.translatableSemantics(description = translation.shown))
    }
    Text(
        text = translation.shown,
        color = color,
        style = RisoTheme.typography.supporting,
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
