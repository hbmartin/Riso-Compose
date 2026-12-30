package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction

private const val NO_ENTRY = -1

/**
 * A text field for a list of entries, such as the guests of an event or the tags of a note. The entries stand above
 * the field as chips, and a click on a chip removes its entry. Suggestions stand below the field, each a button that
 * adds one.
 *
 * The caller holds the entries and the text. The keyboard's action button and an unmodified Enter call [onAdd] with
 * the text as it stands, unless it is blank. Add an entry there and clear the field, or leave the text and set
 * [isError] when it can't be an entry:
 *
 * ```
 * val text = rememberTextFieldState()
 * RisoChipField(
 *     entries = guests,
 *     onAdd = { name ->
 *         guests += name.trim()
 *         text.clearText()
 *     },
 *     onRemove = { guests -= it },
 *     state = text,
 *     label = "Guests",
 * ) { it }
 * ```
 *
 * Nothing but a chip removes an entry: Backspace in an empty field leaves the last one alone. When the chip that has
 * keyboard focus is removed, focus goes to the chip after it, or to the field when it was the last.
 *
 * Accessibility services hear a chip as a button that removes its entry, and a suggestion as a button that adds one.
 *
 * @param T The type of the entries and the suggestions.
 * @param entries The entries, in the order their chips stand in.
 * @param onAdd Called with the field's text when the user submits it. It isn't called for blank text, with Shift or
 * Ctrl held, or while the keyboard is still composing text. Trimming and checking the text are the caller's.
 * @param onRemove Called with an entry when its chip is clicked.
 * @param state Holds the text being typed. Create it with `rememberTextFieldState()`, and clear it in [onAdd].
 * @param label The label shown above the field and announced with it.
 * @param modifier The modifier applied to the chips, the field and the suggestions together.
 * @param enabled Whether the field accepts input and the chips and suggestions can be clicked.
 * @param suggestions Entries the user can add with one click, such as recent ones or those that match the text. Leave
 * out the ones that are entries already.
 * @param onSuggestionClick Called with a suggestion when it is clicked. Add it to [entries] there.
 * @param isError Whether the text can't be an entry as it stands.
 * @param supportingText Helper or error text shown below the field, or `null` for none.
 * @param placeholder An example shown in italics while the field is empty, or `null` for none.
 * @param entryLabel The text of an entry's chip and of a suggestion.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoChipField(
    entries: List<T>,
    onAdd: (String) -> Unit,
    onRemove: (T) -> Unit,
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    suggestions: List<T> = emptyList(),
    onSuggestionClick: (T) -> Unit = {},
    isError: Boolean = false,
    supportingText: String? = null,
    placeholder: String? = null,
    entryLabel: @Composable (T) -> String,
) {
    val fieldFocus = remember { FocusRequester() }
    var focusedEntry by remember { mutableIntStateOf(NO_ENTRY) }
    val isCurrentEnabled by rememberUpdatedState(enabled)
    // The chips aren't keyed, so the chip after a removed one takes its place and its focus. Only the last chip has
    // none after it, and its focus would be lost with it.
    if (focusedEntry >= entries.size) {
        SideEffect {
            focusedEntry = NO_ENTRY
            if (isCurrentEnabled) fieldFocus.requestFocus()
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small)) {
        if (entries.isNotEmpty()) {
            Chips {
                entries.forEachIndexed { index, entry ->
                    val name = entryLabel(entry)
                    Chip(
                        text = name,
                        description = stringResource(R.string.riso_remove_named, name),
                        glyph = RisoGlyphKind.Close,
                        enabled = enabled,
                        onClick = { onRemove(entry) },
                        modifier = Modifier.onFocusChanged { focus ->
                            if (focus.isFocused) {
                                focusedEntry = index
                            } else if (focusedEntry == index) {
                                focusedEntry = NO_ENTRY
                            }
                        },
                    )
                }
            }
        }
        EntryField(
            state = state,
            onAdd = onAdd,
            focus = fieldFocus,
            display = EntryFieldDisplay(
                label = label,
                isEnabled = enabled,
                isError = isError,
                supportingText = supportingText,
                placeholder = placeholder,
            ),
        )
        if (suggestions.isNotEmpty()) {
            Chips {
                suggestions.forEach { suggestion ->
                    val name = entryLabel(suggestion)
                    Chip(
                        text = name,
                        description = stringResource(R.string.riso_add_named, name),
                        glyph = RisoGlyphKind.Plus,
                        enabled = enabled,
                        onClick = { onSuggestionClick(suggestion) },
                    )
                }
            }
        }
    }
}

private data class EntryFieldDisplay(
    val label: String,
    val isEnabled: Boolean,
    val isError: Boolean,
    val supportingText: String?,
    val placeholder: String?,
)

// Submits the way RisoSearchField does: once for the keyboard's action button or an unmodified Enter, never for a
// held key or while the keyboard is composing text.
@Composable
private fun EntryField(
    state: TextFieldState,
    onAdd: (String) -> Unit,
    focus: FocusRequester,
    display: EntryFieldDisplay,
) {
    val submitKeys = remember { SearchSubmitKeys() }
    val currentState by rememberUpdatedState(state)
    val isCurrentEnabled by rememberUpdatedState(display.isEnabled)
    val currentOnAdd by rememberUpdatedState(onAdd)
    val submit = remember {
        {
            val text = currentState.text.toString()
            if (isCurrentEnabled && text.isNotBlank()) currentOnAdd(text)
        }
    }
    RisoTextField(
        state = state,
        modifier = Modifier
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                submitKeys.onKey(
                    event = event,
                    isEnabled = isCurrentEnabled,
                    isComposing = currentState.composition != null,
                    onSubmit = submit,
                )
            },
        enabled = display.isEnabled,
        label = display.label,
        isError = display.isError,
        supportingText = display.supportingText,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        onKeyboardAction = { submit() },
        placeholder = display.placeholder,
    )
}

@Composable
private fun Chips(content: @Composable () -> Unit) {
    val gap = Arrangement.spacedBy(RisoTheme.spacing.small)
    FlowRow(horizontalArrangement = gap, verticalArrangement = gap) { content() }
}

// A button whose glyph says what a click does: a cross after the text removes an entry, a plus before it adds one.
// The description says the same to accessibility services. A long text wraps and leaves the glyph its room.
@Composable
@Suppress("LongParameterList")
private fun Chip(
    text: String,
    description: String,
    glyph: RisoGlyphKind,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isGlyphFirst = glyph == RisoGlyphKind.Plus
    val glyphGap = RisoTheme.spacing.extraSmall
    val glyphSize = RisoTheme.layout.checkMarkSize
    RisoButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = description },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = RisoTheme.spacing.small, vertical = RisoTheme.spacing.extraSmall),
    ) {
        if (isGlyphFirst) RisoGlyph(glyph = glyph, modifier = Modifier.padding(end = glyphGap).size(glyphSize))
        Text(text = text, modifier = Modifier.weight(weight = 1f, fill = false))
        if (!isGlyphFirst) RisoGlyph(glyph = glyph, modifier = Modifier.padding(start = glyphGap).size(glyphSize))
    }
}
