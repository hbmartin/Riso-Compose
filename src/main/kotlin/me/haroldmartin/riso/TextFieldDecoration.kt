@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.collectLatest

// What a field shows around its editor, with the theme's defaults filled in. The error is what's announced. The
// supporting text is what's drawn below the field.
@Immutable
internal data class FieldDisplay(
    val isEnabled: Boolean,
    val label: String?,
    val placeholder: String?,
    val error: String?,
    val supportingText: String?,
    val isGlyphShown: Boolean,
    val leading: (@Composable () -> Unit)?,
    val trailing: (@Composable () -> Unit)?,
)

@Composable
@ReadOnlyComposable
internal fun FieldDisplay.outline(): BorderStroke = BorderStroke(
    width = if (error != null) RisoTheme.borders.strong else RisoTheme.borders.standard,
    color = if (isEnabled) RisoTheme.colors.outline else RisoTheme.colors.disabled,
)

// How an editor draws inside its field.
@Immutable
internal data class FieldStyle(val text: TextStyle, val cursor: Brush, val decorator: TextFieldDecorator)

@Composable
@Suppress("LongParameterList")
internal fun fieldDisplay(
    isEnabled: Boolean,
    label: String?,
    placeholder: String?,
    isError: Boolean,
    supportingText: String?,
    showErrorGlyph: Boolean?,
    showFallbackError: Boolean?,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
): FieldDisplay {
    val fields = RisoTheme.fields
    val fallbackError = stringResource(R.string.riso_invalid_input)
    val visibleSupportingText = supportingText?.takeIf { it.isNotBlank() }
    val error = if (isError) visibleSupportingText ?: fallbackError else null
    val isFallbackShown = showFallbackError ?: fields.showFallbackError
    val isGlyphWanted = showErrorGlyph ?: fields.showErrorGlyph
    return FieldDisplay(
        isEnabled = isEnabled,
        label = label,
        placeholder = placeholder,
        error = error,
        supportingText = visibleSupportingText ?: error?.takeIf { isFallbackShown },
        isGlyphShown = isError && isGlyphWanted,
        leading = leading,
        trailing = trailing,
    )
}

// Draws a field's editor: the outlined box, its slots and its focus ring.
internal typealias FieldBox = @Composable (
    display: FieldDisplay,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) -> Unit

// Gives an editor Riso's text style, steady caret, label, outline, focus ring and error, whichever editor it is. A box
// replaces the outlined box around the text.
@Composable
internal fun DecoratedField(
    state: TextFieldState,
    display: FieldDisplay,
    maxLines: Int,
    modifier: Modifier = Modifier,
    box: FieldBox? = null,
    editor: @Composable (Modifier, FieldStyle) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val isEmpty by remember(state) { derivedStateOf { state.text.isEmpty() } }
    val contentColor = if (display.isEnabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    // Every blink would refresh the display.
    CompositionLocalProvider(LocalCursorBlinkEnabled provides false) {
        editor(
            // The decorated field is one semantics node, so the editable text, label and error are announced together.
            modifier
                .revealInScaffold(
                    isFocused = isFocused,
                    modifier = Modifier.onFocusChanged { isFocused = it.isFocused },
                )
                .semantics { if (display.error != null) error(display.error) },
            FieldStyle(
                text = RisoTheme.typography.body.copy(color = contentColor),
                cursor = SolidColor(contentColor),
                decorator = { innerTextField ->
                    TextFieldDecoration(display = display) {
                        if (box != null) {
                            box(display, { isFocused }, innerTextField)
                        } else {
                            TextBox(
                                display = display,
                                maxLines = maxLines,
                                isEmpty = isEmpty,
                                isFocused = { isFocused },
                                innerTextField = innerTextField,
                            )
                        }
                    }
                },
            ),
        )
    }
}

// Tells the scaffold pane the field is in how tall it is and whether it has the focus, so the pane can keep room for
// it above the keyboard. A dialog or a popup that a pane opens is composed inside the pane and shown in a window of
// its own, and a field in it isn't the pane's: it would take the place of the pane's own field, which keeps the focus
// in its window and so never reports it again when the other window closes.
@Composable
private fun Modifier.revealInScaffold(isFocused: Boolean, modifier: Modifier): Modifier {
    val view = LocalView.current
    val pane = LocalScaffoldPaneEditing.current?.takeIf { it.view === view } ?: return then(modifier)
    val field = remember(pane) { ScaffoldEditor(pane.area) }
    DisposableEffect(pane, field) {
        onDispose { pane.focus.removeEditor(field) }
    }
    val tracked = modifier.onFocusChanged { pane.focus.editorFocusChanged(field, it.isFocused) }
    val viewport = pane.viewport
    return if (viewport != null) {
        then(tracked).scaffoldEditorHeight(field = field)
            .revealWhenKeyboardResizes(field = field, isFocused = isFocused) { viewport.intValue }
    } else {
        val caller = remember { ScaffoldCallerConstraints() }
        scaffoldCallerConstraints(caller)
            .then(tracked)
            .scaffoldEditorHeight(field = field, caller = caller)
    }
}

// Compose reveals the focused editor. Reveal the label and outline with it when an IME resizes the pane.
@Composable
private fun Modifier.revealWhenKeyboardResizes(
    field: ScaffoldEditor,
    isFocused: Boolean,
    viewportHeight: () -> Int,
): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val currentViewportHeight by rememberUpdatedState(viewportHeight)
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(key1 = isFocused, key2 = field, key3 = keyboard to density) {
        if (isFocused) {
            snapshotFlow {
                val visible = currentViewportHeight()
                val height = field.height
                (visible to height).takeIf { height in 1..visible && keyboard.getBottom(density) > 0 }
            }.collectLatest { bounds ->
                if (bounds != null) requester.bringIntoView()
            }
        }
    }
    return bringIntoViewRequester(requester)
}

@Composable
private fun TextFieldDecoration(display: FieldDisplay, box: @Composable () -> Unit) {
    val colors = RisoTheme.colors
    val contentColor = if (display.isEnabled) colors.content else colors.disabled
    val isError = display.error != null
    val labelTranslation = remember(display.label) { display.label?.let(::TextTranslation) }
    // The field announces errors in the source language. An error has no helper translation actions, so
    // discard any substitution on the role change, even if the text is identical.
    val supportingTranslation = remember(display.supportingText, isError) {
        display.supportingText?.let(::TextTranslation)
    }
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
    key(display.label) {
        Column(
            modifier = Modifier.intrinsicLimits().labelSemantics(
                label = labelTranslation,
                supporting = supportingTranslation,
                isError = isError,
            ),
        ) {
            if (labelTranslation != null) FieldLabel(text = labelTranslation.shown, color = contentColor)
            inputBox(box)
            supporting(supportingTranslation, contentColor, isError)
        }
    }
}

@Composable
private fun TextBox(
    display: FieldDisplay,
    maxLines: Int,
    isEmpty: Boolean,
    isFocused: () -> Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val contentColor = if (display.isEnabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    InputBox(
        border = display.outline(),
        shape = RisoTheme.shapes.control,
        glyphColor = contentColor.takeIf { display.isGlyphShown },
        maxLines = maxLines,
        isFocused = isFocused,
        leading = display.leading?.let { leading -> { SlotContent(contentColor, leading) } },
        trailing = display.trailing?.let { trailing -> { SlotContent(contentColor, trailing) } },
    ) {
        innerTextField()
        display.placeholder?.takeIf { isEmpty }?.let { text ->
            Placeholder(text = text, color = contentColor, maxLines = maxLines)
        }
    }
}

// The labelled column announces the label, its translation included, so it's announced once.
@Composable
private fun FieldLabel(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        style = RisoTheme.typography.label,
        modifier = Modifier
            .clearAndSetSemantics {}
            .padding(bottom = RisoTheme.spacing.extraSmall),
    )
}

@Composable
private fun SlotContent(color: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides color) {
        ProvideTextStyle(value = RisoTheme.typography.body, content = content)
    }
}

// Italic rather than gray, since an e-ink display renders gray text as a coarse dither.
@Composable
private fun Placeholder(text: String, color: Color, maxLines: Int) {
    Text(
        text = text,
        color = color,
        style = RisoTheme.typography.body.copy(fontStyle = FontStyle.Italic),
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
    )
}
