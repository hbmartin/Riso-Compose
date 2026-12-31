package me.haroldmartin.riso

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import java.util.concurrent.atomic.AtomicBoolean
import android.R as AndroidR

// Room for one option above the page buttons in the dialog.
private const val DIALOG_ROWS = 3

/**
 * A field that shows the chosen option and opens a dialog to choose another, for a form or for more options than fit
 * on the screen. The dialog lists the options by pages, starting at the current one. One tap chooses an option and
 * closes it, so the display redraws only once.
 *
 * It's one element for accessibility, announced with its label, value and error.
 *
 * @param T The type of the options.
 * @param options The options, in display order. Because `null` means nothing is chosen, a `null` entry can't be shown
 * as selected; use a non-null sentinel value instead.
 * @param selected The current option, or `null` when nothing is chosen yet. If several options equal it, only the
 * first is shown selected.
 * @param onSelectionChange Called with the option the user picks, just before the dialog asks to close.
 * @param label The field's label, also shown as the dialog's title.
 * @param expanded Whether the dialog is open.
 * @param onExpandedChange Called with the new state when the field is clicked, an option is picked, the dialog is
 * dismissed or the field is disabled while [expanded].
 * @param modifier The modifier applied to the whole field.
 * @param enabled Whether the field can be clicked. Disabling it closes the dialog.
 * @param placeholder The text shown in italics while no option is selected.
 * @param isError Whether the choice is invalid. The outline becomes strong and an error glyph appears.
 * @param supportingText The text below the field. In the error state, explain here how to fix the choice.
 * @param keys Whether Page Up and Page Down, and the volume keys, turn the dialog's pages. A volume key that can't turn
 * the page still changes the volume. When false, the volume keys always do, and Page Up and Page Down move focus as the
 * up and down arrow keys do, which is Compose's default.
 * @param optionLabel Returns the text shown for an option.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoSelectField(
    options: List<T>,
    selected: T?,
    onSelectionChange: (T) -> Unit,
    label: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    keys: Boolean = true,
    optionLabel: @Composable (T) -> String,
) {
    // Null means nothing is chosen, even when the options can be null.
    val selectedIndex = if (selected == null) -1 else options.indexOf(selected)
    val display = fieldDisplay(
        isEnabled = enabled,
        label = label,
        placeholder = placeholder,
        isError = isError,
        supportingText = supportingText,
        showErrorGlyph = null,
        showFallbackError = null,
        leading = null,
        trailing = { RisoGlyph(glyph = RisoGlyphKind.Ellipsis) },
    )
    SelectFieldBox(
        display = display,
        value = if (selectedIndex in options.indices) optionLabel(options[selectedIndex]) else null,
        modifier = modifier,
        onClick = { onExpandedChange(true) },
    )
    // Otherwise the dialog would open again on its own once the field is enabled.
    CloseWhenDisabled(isClosingDisabled = expanded && !enabled, onClose = { onExpandedChange(false) })
    if (expanded && enabled) {
        SelectDialog(
            title = label,
            optionCount = options.size,
            selectedIndex = selectedIndex,
            keys = keys,
            onDismiss = { onExpandedChange(false) },
            onSelect = { index ->
                if (index in options.indices) onSelectionChange(options[index])
                onExpandedChange(false)
            },
            optionLabel = { index -> if (index in options.indices) optionLabel(options[index]) else "" },
        )
    }
}

/**
 * A [RisoSelectField] that keeps track of its own dialog.
 *
 * @param T The type of the options.
 * @param options The options, in display order. Because `null` means nothing is chosen, a `null` entry can't be shown
 * as selected; use a non-null sentinel value instead.
 * @param selected The current option, or `null` when nothing is chosen yet. If several options equal it, only the
 * first is shown selected.
 * @param onSelectionChange Called with the option the user picks.
 * @param label The field's label, also shown as the dialog's title.
 * @param modifier The modifier applied to the whole field.
 * @param enabled Whether the field can be clicked.
 * @param placeholder The text shown in italics while no option is selected.
 * @param isError Whether the choice is invalid. The outline becomes strong and an error glyph appears.
 * @param supportingText The text below the field. In the error state, explain here how to fix the choice.
 * @param keys Whether Page Up and Page Down, and the volume keys, turn the dialog's pages. A volume key that can't turn
 * the page still changes the volume. When false, the volume keys always do, and Page Up and Page Down move focus as the
 * up and down arrow keys do, which is Compose's default.
 * @param optionLabel Returns the text shown for an option.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoSelectField(
    options: List<T>,
    selected: T?,
    onSelectionChange: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    keys: Boolean = true,
    optionLabel: @Composable (T) -> String,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    RisoSelectField(
        options = options,
        selected = selected,
        onSelectionChange = onSelectionChange,
        label = label,
        expanded = isExpanded,
        onExpandedChange = { isExpanded = it },
        modifier = modifier,
        enabled = enabled,
        placeholder = placeholder,
        isError = isError,
        supportingText = supportingText,
        keys = keys,
        optionLabel = optionLabel,
    )
}

// Looks like a text field, but the whole of it is one button. The ring follows the box, not the label.
@Composable
private fun SelectFieldBox(display: FieldDisplay, value: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var isFocused by remember { mutableStateOf(false) }
    val contentColor = if (display.isEnabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    Column(
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = display.isEnabled,
                role = Role.DropdownList,
                onClick = onClick,
            )
            .semantics { if (display.error != null) error(display.error) },
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Text(
                text = display.label.orEmpty(),
                modifier = Modifier.padding(bottom = RisoTheme.spacing.extraSmall),
                style = RisoTheme.typography.label,
            )
            InputBox(
                border = display.outline(),
                shape = RisoTheme.shapes.control,
                glyphColor = contentColor.takeIf { display.isGlyphShown },
                maxLines = Int.MAX_VALUE,
                isFocused = { isFocused },
                leading = null,
                trailing = display.trailing,
            ) {
                Text(
                    text = value ?: display.placeholder.orEmpty(),
                    style = RisoTheme.typography.body,
                    fontStyle = if (value == null) FontStyle.Italic else null,
                )
            }
            display.supportingText?.let { text ->
                // An error is announced already.
                val semantics = if (display.error != null) Modifier.clearAndSetSemantics {} else Modifier
                Text(
                    text = text,
                    modifier = semantics.padding(top = RisoTheme.spacing.extraSmall),
                    style = RisoTheme.typography.supporting,
                )
            }
        }
    }
}

@Composable
@Suppress("LongParameterList")
private fun SelectDialog(
    title: String,
    optionCount: Int,
    selectedIndex: Int,
    keys: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    optionLabel: @Composable (Int) -> String,
) {
    val indices = remember(optionCount) { List(optionCount) { index -> index } }
    RisoPickerDialog(
        onDismissRequest = onDismiss,
        title = title,
        primaryPane = {
            val list = rememberRisoPagedListState(initialIndex = selectedIndex.coerceAtLeast(minimumValue = 0))
            // The caller has no way to add this inside the dialog's own window.
            RisoPageKeys(pager = list, enabled = keys)
            RisoPagedColumn(
                items = indices,
                itemKey = { index -> index },
                modifier = Modifier.selectableGroup(),
                state = list,
                keys = keys,
            ) { index ->
                RisoRadioRow(selected = index == selectedIndex, onClick = { onSelect(index) }) {
                    Text(optionLabel(index))
                }
            }
        },
        dismiss = RisoPickerAction(label = stringResource(AndroidR.string.cancel), onClick = onDismiss),
        // The dialog's body pages too when it's taller than the window, and gets the keys the list leaves alone.
        paging = RisoPaging(keys = keys),
        minimumPaneHeight = RisoTheme.layout.minimumTouchTarget * DIALOG_ROWS,
    )
}

@Composable
private fun CloseWhenDisabled(isClosingDisabled: Boolean, onClose: () -> Unit) {
    val hasNotifiedClose = remember(isClosingDisabled) { AtomicBoolean(false) }
    if (isClosingDisabled) {
        SideEffect {
            if (hasNotifiedClose.compareAndSet(false, true)) onClose()
        }
    }
}
