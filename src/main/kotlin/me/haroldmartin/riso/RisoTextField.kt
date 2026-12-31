package me.haroldmartin.riso

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.then
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * An outlined text field backed by a [TextFieldState]. Focus shows the focus ring inside the outline, and the input box
 * pads its text by at least [RisoSpacing.small] plus corner clearance for fixed corners in [RisoShapes.control]
 * (percentage corners widen only the sides, by what they need in a one-line box, because the box wraps its text height;
 * use fixed corners for rounded or pill fields with several lines). An error shows a strong outline and, unless turned
 * off, [RisoGlyphKind.Error] at the end of the input box. A narrow field gives up corner clearance to leave room for
 * its text and the glyph beside it, and hides the glyph when there still isn't enough. The error is announced on the
 * editable field with [supportingText], or with a generic localized message when there is none, which is also shown
 * below the box unless turned off. The label is announced with the editable field whenever any part of the field is on
 * screen, whether or not the field has text. The caret stays steady, because every blink would refresh the display.
 *
 * For a password, use [RisoSecureTextField].
 *
 * @param state Holds the text and selection. Create it with `rememberTextFieldState()`.
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param isError Whether the current text is invalid.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param showErrorGlyph Whether an error draws [RisoGlyphKind.Error] where the field has room for it, or `null` for
 * [RisoFieldTokens.showErrorGlyph].
 * @param showFallbackError Whether an error without [supportingText] shows the generic message, or `null` for
 * [RisoFieldTokens.showFallbackError].
 * @param lineLimits Whether the field stays on one line or how many lines it shows.
 * @param keyboardOptions The software keyboard options.
 * @param onKeyboardAction Handles the keyboard's action button, or `null` for the default behavior.
 * @param inputTransformation Filters or changes what the user types before it reaches [state], or `null` for none.
 * @param outputTransformation Changes how the text is displayed without changing [state], for example to format a
 * number, or `null` for none.
 * @param readOnly Whether the text can be focused, selected and copied but not edited.
 * @param placeholder An example or hint shown in italics while [state] is empty, or `null` for none. It disappears as
 * soon as the user types, so put anything they still need then in [label] or [supportingText].
 * @param leading Content before the text, such as a search glyph or a currency sign, or `null` for none. It inherits
 * the field's content color and text style. The field grows to fit content taller than its text, and keeps a round
 * glyph up to [RisoLayoutTokens.glyphSize] clear of percentage corners. Use fixed corners with a square or taller one.
 * @param trailing Content after the text, such as a unit or a button that clears the field, or `null` for none. It
 * follows the same rules as [leading]. An error glyph goes after it.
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
    readOnly: Boolean = false,
    placeholder: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    DecoratedField(
        state = state,
        display = fieldDisplay(
            isEnabled = enabled,
            label = label,
            placeholder = placeholder,
            isError = isError,
            supportingText = supportingText,
            showErrorGlyph = showErrorGlyph,
            showFallbackError = showFallbackError,
            leading = leading,
            trailing = trailing,
        ),
        maxLines = lineLimits.maxLines(),
        modifier = modifier,
    ) { fieldModifier, style ->
        BasicTextField(
            state = state,
            modifier = fieldModifier,
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = style.text,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            cursorBrush = style.cursor,
            outputTransformation = outputTransformation,
            decorator = style.decorator,
        )
    }
}

/**
 * An outlined text field for text the caller holds as a [String]. It looks and works like the [RisoTextField] that
 * takes a [TextFieldState], and it always shows [value]: an edit that [onValueChange] doesn't answer by passing the
 * new text is taken back, and a different text replaces it.
 *
 * Set the text you pass as [value] inside [onValueChange] itself, in Compose state or in a `MutableStateFlow` you
 * collect on the main thread. The field compares the two before the next frame. A value that arrives later, from a
 * database, over the network or through a flow that changes threads, loses what the user typed in the meantime and
 * restarts the keyboard's suggestions on every key. With a holder like that, use the [TextFieldState] overload.
 *
 * The cursor and the selection stay with the field. A value set from outside leaves them where they were, as far as
 * the new text reaches. After an edit you answer with a different text, the cursor stays as far from the end of the
 * text as the edit left it, if the text after it is the same. The field keeps them and the undo history in the saved
 * instance state, with the text they belong to.
 *
 * Undo and redo step through the texts you passed, and [onValueChange] hears of each step as it does of an edit. A
 * step it refuses isn't taken. One it answers with a different text ends the history.
 *
 * @param value The text to show.
 * @param onValueChange Called with the new text when the user edits it. Pass that text, or the one to show in its
 * place, as [value].
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param isError Whether the current text is invalid.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param showErrorGlyph Whether an error draws [RisoGlyphKind.Error] where the field has room for it, or `null` for
 * [RisoFieldTokens.showErrorGlyph].
 * @param showFallbackError Whether an error without [supportingText] shows the generic message, or `null` for
 * [RisoFieldTokens.showFallbackError].
 * @param lineLimits Whether the field stays on one line or how many lines it shows.
 * @param keyboardOptions The software keyboard options.
 * @param onKeyboardAction Handles the keyboard's action button, or `null` for the default behavior.
 * @param inputTransformation Filters or changes what the user types before [onValueChange] hears of it, or `null` for
 * none. An edit it refuses doesn't disturb the keyboard, as one that [onValueChange] refuses does.
 * @param outputTransformation Changes how the text is displayed without changing [value], for example to format a
 * number, or `null` for none.
 * @param readOnly Whether the text can be focused, selected and copied but not edited.
 * @param placeholder An example or hint shown in italics while [value] is empty, or `null` for none.
 * @param leading Content before the text, such as a search glyph or a currency sign, or `null` for none.
 * @param trailing Content after the text, such as a unit or a button that clears the field, or `null` for none. An
 * error glyph goes after it.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoTextField(
    value: String,
    onValueChange: (String) -> Unit,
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
    readOnly: Boolean = false,
    placeholder: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val controlled = rememberControlledText(value = value, onValueChange = onValueChange)
    RisoTextField(
        state = controlled.field,
        modifier = modifier,
        enabled = enabled,
        label = label,
        isError = isError,
        supportingText = supportingText,
        showErrorGlyph = showErrorGlyph,
        showFallbackError = showFallbackError,
        lineLimits = lineLimits,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        inputTransformation = remember(key1 = inputTransformation, key2 = controlled) {
            inputTransformation?.then(controlled.report) ?: controlled.report
        },
        outputTransformation = outputTransformation,
        readOnly = readOnly,
        placeholder = placeholder,
        leading = leading,
        trailing = trailing,
    )
}

// The most lines the field shows at a time, however long its text is.
private fun TextFieldLineLimits.maxLines(): Int = when (this) {
    is TextFieldLineLimits.SingleLine -> 1
    is TextFieldLineLimits.MultiLine -> maxHeightInLines
}
