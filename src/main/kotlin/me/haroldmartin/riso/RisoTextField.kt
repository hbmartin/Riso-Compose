package me.haroldmartin.riso

import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics

/**
 * An outlined text field backed by a [TextFieldState]. Focus shows a strong accent outline; errors show a strong
 * outline and are announced through [supportingText].
 *
 * @param state Holds the text and selection. Create it with `rememberTextFieldState()`.
 * @param modifier The modifier applied to the field and its labels.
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
    var isFocused by remember { mutableStateOf(false) }
    val colors = RisoTheme.colors
    val borderColor = when {
        !enabled -> colors.disabled
        isFocused -> colors.accent
        else -> colors.outline
    }
    val borderWidth = if (isFocused || isError) RisoTheme.borders.strong else RisoTheme.borders.standard
    val contentColor = if (enabled) colors.content else colors.disabled
    val semanticsModifier = if (isError && supportingText != null) {
        Modifier.semantics { error(supportingText) }
    } else {
        Modifier
    }

    Column(modifier = modifier.then(semanticsModifier)) {
        if (label != null) {
            Text(
                text = label,
                color = contentColor,
                style = RisoTheme.typography.label,
                modifier = Modifier.padding(bottom = RisoTheme.spacing.extraSmall),
            )
        }
        BasicTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
                .onFocusChanged { focusState -> isFocused = focusState.isFocused }
                .clip(RisoTheme.shapes.control)
                .border(borderWidth, borderColor, RisoTheme.shapes.control)
                .padding(RisoTheme.spacing.small),
            enabled = enabled,
            inputTransformation = inputTransformation,
            textStyle = RisoTheme.typography.body.copy(color = contentColor),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            cursorBrush = SolidColor(contentColor),
            outputTransformation = outputTransformation,
        )
        if (supportingText != null) {
            Text(
                text = supportingText,
                color = contentColor,
                style = RisoTheme.typography.supporting,
                modifier = Modifier.padding(top = RisoTheme.spacing.extraSmall),
            )
        }
    }
}
