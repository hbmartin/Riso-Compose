package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight

/**
 * A [RisoButton] that represents one exclusive choice. When selected it shows a strong outline, a bold label and a
 * check.
 *
 * @param selected Whether this choice is the current one.
 * @param onClick Called when the choice is clicked.
 * @param modifier The modifier applied to the button.
 * @param enabled Whether the choice can be clicked.
 * @param content The choice's label.
 */
@Composable
public fun RisoChoiceButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    RisoButton(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        enabled = enabled,
        role = Role.RadioButton,
        emphasis = if (selected) RisoButtonEmphasis.Strong else RisoButtonEmphasis.Standard,
    ) {
        if (selected) {
            RisoGlyph(
                glyph = RisoGlyphs.Check,
                modifier = Modifier
                    .padding(end = RisoTheme.spacing.extraSmall)
                    .size(RisoTheme.layout.checkMarkSize),
            )
        }
        content()
    }
}

/**
 * A labeled group of [RisoChoiceButton]s, exactly one of which is selected.
 *
 * @param T The type of the options.
 * @param options The options, in display order.
 * @param selected The current option. If several options equal it, only the first is shown selected. If none does,
 * every option is shown unselected.
 * @param onSelectionChange Called with the option the user clicks.
 * @param modifier The modifier applied to the group.
 * @param enabled Whether the options can be clicked.
 * @param label The group's label, or `null` for none. Accessibility services announce it as the group's name.
 * @param paging How the options move by pages when they are taller than the group's bounded height.
 * @param optionLabel Returns the text shown for an option.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoOptionGroup(
    options: List<T>,
    selected: T,
    onSelectionChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    paging: RisoPaging = RisoPaging(),
    optionLabel: @Composable (T) -> String,
) {
    val selectedIndex = options.indexOf(selected)
    OptionGroupLayout(label = label, paging = paging, modifier = modifier) {
        options.forEachIndexed { index, option ->
            RisoChoiceButton(
                selected = index == selectedIndex,
                onClick = { onSelectionChange(option) },
                enabled = enabled,
            ) {
                Text(optionLabel(option))
            }
        }
    }
}

/**
 * A labeled group of [RisoChoiceButton]s built from text and value pairs, exactly one of which is selected.
 *
 * @param T The type of the option values.
 * @param options The options as display text and value, in display order.
 * @param selected The current value. If several options have it, only the first is shown selected. If none does,
 * every option is shown unselected.
 * @param onSelectionChange Called with the value of the option the user clicks.
 * @param modifier The modifier applied to the group.
 * @param enabled Whether the options can be clicked.
 * @param label The group's label, or `null` for none. Accessibility services announce it as the group's name.
 * @param paging How the options move by pages when they are taller than the group's bounded height.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoOptionGroup(
    options: List<Pair<String, T>>,
    selected: T,
    onSelectionChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    paging: RisoPaging = RisoPaging(),
) {
    val selectedIndex = options.indexOfFirst { (_, value) -> value == selected }
    OptionGroupLayout(label = label, paging = paging, modifier = modifier) {
        options.forEachIndexed { index, (text, value) ->
            RisoChoiceButton(
                selected = index == selectedIndex,
                onClick = { onSelectionChange(value) },
                enabled = enabled,
            ) {
                Text(text)
            }
        }
    }
}

// The label is drawn above the choices but announced as the name of their group, so it's read once, on entering the
// group. Like the color chooser, the choices scroll within a bounded height instead of leaving out rows.
@Composable
private fun OptionGroupLayout(
    label: String?,
    paging: RisoPaging,
    modifier: Modifier = Modifier,
    choices: @Composable FlowRowScope.() -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        if (label != null) {
            Text(
                text = label,
                modifier = Modifier.clearAndSetSemantics {},
                style = RisoTheme.typography.label,
                fontWeight = FontWeight.Bold,
            )
        }
        FlowRow(
            modifier = Modifier
                .scrollWithinBoundedHeight(state = rememberScrollState(), paging = paging)
                .selectableGroup()
                .semantics { if (label != null) contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
            content = choices,
        )
    }
}
