package me.haroldmartin.riso

import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

private val SECRET_KEYBOARD = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)

/**
 * A one-line [RisoTextField] for a password or another secret. Every character shows as a dot, including the one just
 * typed: showing it for a moment, the way Android usually does, would cost the display a second refresh for every key.
 * The text can't be copied or cut while it's hidden.
 *
 * To let the user check what they typed, keep [isRevealed] in your own state and switch it from a control beside the
 * field, such as a [RisoCheckboxRow] labeled "Show password".
 *
 * @param state Holds the text and selection. Create it with `TextFieldState()` in a `ViewModel` rather than
 * `rememberTextFieldState()`, which writes the text to the saved instance state.
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param isRevealed Whether the text shows as typed instead of as dots.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param placeholder An example or hint shown in italics while [state] is empty, or `null` for none.
 * @param isError Whether the current text is invalid.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param showErrorGlyph Whether an error draws [RisoGlyphKind.Error] where the field has room for it, or `null` for
 * [RisoFieldTokens.showErrorGlyph].
 * @param showFallbackError Whether an error without [supportingText] shows a generic message, or `null` for
 * [RisoFieldTokens.showFallbackError].
 * @param leading Content before the text, or `null` for none, as in [RisoTextField].
 * @param trailing Content after the text, or `null` for none, as in [RisoTextField].
 * @param keyboardOptions The software keyboard options. The default turns off suggestions and autocorrection.
 * @param onKeyboardAction Handles the keyboard's action button, or `null` for the default behavior.
 * @param inputTransformation Filters or changes what the user types before it reaches [state], or `null` for none.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoSecureTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    isRevealed: Boolean = false,
    enabled: Boolean = true,
    label: String? = null,
    placeholder: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    showErrorGlyph: Boolean? = null,
    showFallbackError: Boolean? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = SECRET_KEYBOARD,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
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
        maxLines = 1,
        modifier = modifier,
    ) { fieldModifier, style ->
        BasicSecureTextField(
            state = state,
            modifier = fieldModifier,
            enabled = enabled,
            inputTransformation = inputTransformation,
            textStyle = style.text,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            cursorBrush = style.cursor,
            decorator = style.decorator,
            textObfuscationMode = if (isRevealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        )
    }
}
