package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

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
                glyph = RisoGlyphKind.Check,
                modifier = Modifier
                    .padding(end = RisoTheme.spacing.extraSmall)
                    .size(RisoTheme.layout.checkMarkSize),
            )
        }
        content()
    }
}

/**
 * A [RisoButton] that is on or off, for choices that can each be on at once: the days an alarm repeats, or the kinds
 * of entry a list shows. When checked it shows a strong outline, a bold label and a check, like the selected
 * [RisoChoiceButton]. For one setting with its label beside it, use [RisoCheckboxRow] or [RisoSwitchRow].
 *
 * The button is always as large as its checked form, so checking it never moves the buttons around it. To measure
 * both forms, [content] is composed twice and only the active one is placed, so keep state and effects out of it.
 *
 * @param checked Whether the button is on.
 * @param onCheckedChange Called with the new value when the button is clicked.
 * @param modifier The modifier applied to the button.
 * @param enabled Whether the button can be clicked.
 * @param content The button's label.
 */
@Composable
public fun RisoToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    RisoButton(
        onClick = { onCheckedChange(!checked) },
        modifier = modifier.semantics { toggleableState = ToggleableState(checked) },
        enabled = enabled,
        role = Role.Checkbox,
        emphasis = if (checked) RisoButtonEmphasis.Strong else RisoButtonEmphasis.Standard,
    ) {
        val measurePolicy = remember(checked) { ToggleFormMeasurePolicy(shownIndex = if (checked) 0 else 1) }
        Layout(
            content = {
                ToggleForm(isChecked = true, isShown = checked, content = content)
                ToggleForm(isChecked = false, isShown = !checked, content = content)
            },
            measurePolicy = measurePolicy,
        )
    }
}

// One of a toggle button's two looks. The one that isn't shown is measured for size but never placed or announced.
@Composable
private fun ToggleForm(isChecked: Boolean, isShown: Boolean, content: @Composable RowScope.() -> Unit) {
    val weight = if (isChecked) FontWeight.Bold else RisoTheme.typography.label.fontWeight
    Row(
        modifier = if (isShown) Modifier else Modifier.clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isChecked) {
            RisoGlyph(
                glyph = RisoGlyphKind.Check,
                modifier = Modifier
                    .padding(end = RisoTheme.spacing.extraSmall)
                    .size(RisoTheme.layout.checkMarkSize),
            )
        }
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontWeight = weight)) {
            content()
        }
    }
}

// Sizes a toggle button's content to the larger of its checked and unchecked forms, placing only the active one.
private class ToggleFormMeasurePolicy(private val shownIndex: Int) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val relaxed = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(relaxed) }
        val width = constraints.constrainWidth(placeables.maxOfOrNull { it.width } ?: 0)
        val height = constraints.constrainHeight(placeables.maxOfOrNull { it.height } ?: 0)
        val shown = placeables.getOrNull(index = shownIndex)
        return layout(width = width, height = height) {
            if (shown != null) {
                val offset = Alignment.Center.align(
                    size = IntSize(width = shown.width, height = shown.height),
                    space = IntSize(width = width, height = height),
                    layoutDirection = layoutDirection,
                )
                shown.place(offset)
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOfOrNull { it.maxIntrinsicWidth(height) } ?: 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        measurables.maxOfOrNull { it.maxIntrinsicHeight(width) } ?: 0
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
 * @param label The group's label, or `null` or blank for none.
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
    OptionGroupLayout(label = label, enabled = enabled, paging = paging, modifier = modifier) {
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
 * @param label The group's label, or `null` or blank for none.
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
    OptionGroupLayout(label = label, enabled = enabled, paging = paging, modifier = modifier) {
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

// Like the color chooser, the choices scroll within a bounded height instead of dropping rows.
@Composable
private fun OptionGroupLayout(
    label: String?,
    enabled: Boolean,
    paging: RisoPaging,
    modifier: Modifier = Modifier,
    choices: @Composable FlowRowScope.() -> Unit,
) {
    LabeledGroup(label = label, enabled = enabled, modifier = modifier) {
        FlowRow(
            modifier = Modifier
                .scrollWithinBoundedHeight(state = rememberScrollState(), paging = paging)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
            content = choices,
        )
    }
}
