package me.haroldmartin.riso

import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.maxTextLength
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

private const val DEFAULT_PIN_LENGTH = 4
private val PIN_KEYBOARD = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done)

// The cells show where the next digit goes, so the text beneath them needs no selection of its own.
private val NO_SELECTION_COLORS = TextSelectionColors(
    handleColor = Color.Transparent,
    backgroundColor = Color.Transparent,
)

/**
 * A field for a PIN or a one-time code, with a box for each digit. Every keystroke redraws only the box it fills and
 * the next one. It's a single field for the keyboard, for pasting and for accessibility services.
 *
 * It takes only digits, up to [length] of them, and drops anything else from pasted text. The digits show as dots
 * unless [isRevealed], and can't be copied or cut while hidden. New digits always go at the end.
 *
 * To act as soon as the last digit is in, collect `snapshotFlow { state.text }` until it has [length] characters.
 *
 * Use [RisoNumberEntry] for quantities entered with an on-screen number pad.
 *
 * @param state Holds the digits. Create it with `TextFieldState()` in a `ViewModel` rather than
 * `rememberTextFieldState()`, which writes them to the saved instance state.
 * @param modifier The modifier applied to the whole field, including its label and supporting text.
 * @param length How many digits the PIN has. Must be positive.
 * @param isRevealed Whether the digits show instead of dots, for a one-time code for example.
 * @param enabled Whether the field accepts input.
 * @param label The label shown above the field, or `null` for none.
 * @param isError Whether the PIN is wrong. The boxes get a strong outline and, unless turned off, an error glyph
 * appears after them.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param showErrorGlyph Whether an error draws [RisoGlyphKind.Error] after the boxes, or `null` for
 * [RisoFieldTokens.showErrorGlyph].
 * @param showFallbackError Whether an error without [supportingText] shows the generic message, or `null` for
 * [RisoFieldTokens.showFallbackError].
 * @param onKeyboardAction Handles the keyboard's Done button, or `null` for the default behavior.
 * @throws IllegalArgumentException If [length] isn't positive.
 */
@Composable
public fun RisoPinField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    length: Int = DEFAULT_PIN_LENGTH,
    isRevealed: Boolean = false,
    enabled: Boolean = true,
    label: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    showErrorGlyph: Boolean? = null,
    showFallbackError: Boolean? = null,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    require(length > 0) { "length must be positive" }
    LaunchedEffect(state) {
        snapshotFlow { state.selection != TextRange(state.text.length) }.collect { isElsewhere ->
            if (isElsewhere) state.edit { placeCursorAtEnd() }
        }
    }
    CompositionLocalProvider(LocalTextSelectionColors provides NO_SELECTION_COLORS) {
        DecoratedField(
            state = state,
            display = fieldDisplay(
                isEnabled = enabled,
                label = label,
                placeholder = null,
                isError = isError,
                supportingText = supportingText,
                showErrorGlyph = showErrorGlyph,
                showFallbackError = showFallbackError,
                leading = null,
                trailing = null,
            ),
            maxLines = 1,
            modifier = modifier,
            box = { display, isFocused, innerTextField ->
                PinCells(
                    digits = PinDigits(state = state, length = length, isRevealed = isRevealed),
                    display = display,
                    isFocused = isFocused,
                    innerTextField = innerTextField,
                )
            },
        ) { fieldModifier, style ->
            BasicSecureTextField(
                state = state,
                modifier = fieldModifier,
                enabled = enabled,
                inputTransformation = PinTransformation(length),
                textStyle = style.text,
                keyboardOptions = PIN_KEYBOARD,
                onKeyboardAction = onKeyboardAction,
                cursorBrush = style.cursor,
                decorator = style.decorator,
                textObfuscationMode = if (isRevealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            )
        }
    }
}

// Keeps the first digits of what was typed or pasted, written the way a server expects them.
private data class PinTransformation(private val maxDigits: Int) : InputTransformation {
    override fun SemanticsPropertyReceiver.applySemantics() {
        maxTextLength = maxDigits
    }

    override fun TextFieldBuffer.transformInput() {
        val typed = asCharSequence().toString()
        val digits = typed.mapNotNull { it.digitToIntOrNull() }.take(maxDigits).joinToString(separator = "")
        if (digits != typed) replace(start = 0, end = typed.length, text = digits)
    }
}
