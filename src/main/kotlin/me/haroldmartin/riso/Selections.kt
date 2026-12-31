package me.haroldmartin.riso

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp

/**
 * A square checkbox with no ripple.
 *
 * @param checked Whether the box is checked.
 * @param onCheckedChange Called with the new state when clicked, or `null` when a surrounding row handles clicks.
 * @param modifier The modifier applied to the checkbox.
 * @param enabled Whether the checkbox can be toggled.
 */
@Composable
public fun RisoCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val color = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled
    val resolvedModifier = if (onCheckedChange != null) {
        modifier
            .sizeIn(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(enabled = enabled, role = Role.Checkbox) {
                onCheckedChange(!checked)
            }
            .semantics {
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            }
            .ringSpace()
    } else {
        modifier
    }
    Box(modifier = resolvedModifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(RisoTheme.layout.checkboxSize)
                .clip(RisoTheme.shapes.control)
                .background(RisoTheme.colors.surface)
                .border(RisoTheme.borders.standard, color, RisoTheme.shapes.control),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                RisoGlyph(
                    glyph = RisoGlyphKind.Check,
                    modifier = Modifier.size(RisoTheme.layout.checkMarkSize),
                    color = color,
                )
            }
        }
    }
}

/**
 * A full-width, clickable row led by a [RisoCheckbox]. The whole row toggles the state.
 * The row keeps its mark and its label [RisoSpacing.small] from its edges, which leaves room for the focus ring, and
 * uses spare height for the ring's top and bottom bands.
 *
 * @param checked Whether the box is checked.
 * @param onCheckedChange Called with the new state when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param enabled Whether the row can be toggled.
 * @param content The row's label, placed after the checkbox.
 */
@Composable
public fun RisoCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    ControlRow(
        role = Role.Checkbox,
        onClick = { onCheckedChange(!checked) },
        state = { toggleableState = ToggleableState(checked) },
        mark = { RisoCheckbox(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = modifier,
        enabled = enabled,
        content = content,
    )
}

/**
 * An outlined switch whose thumb sits at the end and fills with the content color when checked. Set
 * [RisoShapes.switch] to make every switch of a theme round.
 *
 * @param checked Whether the switch is on.
 * @param onCheckedChange Called with the new state when clicked, or `null` when a surrounding row handles clicks.
 * @param modifier The modifier applied to the switch.
 * @param enabled Whether the switch can be toggled.
 */
@Composable
public fun RisoSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = RisoTheme.colors
    val layout = RisoTheme.layout
    val outline = if (enabled) colors.outline else colors.disabled
    val fill = when {
        !checked -> colors.surface
        enabled -> colors.content
        else -> colors.disabled
    }
    val thumbInset = ((layout.switchHeight - layout.switchThumbSize) / 2).coerceAtLeast(0.dp)
    val resolvedModifier = if (onCheckedChange != null) {
        modifier
            .sizeIn(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(enabled = enabled, role = Role.Switch) {
                onCheckedChange(!checked)
            }
            .semantics {
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            }
            .ringSpace()
    } else {
        modifier
    }
    Box(modifier = resolvedModifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(width = layout.switchWidth, height = layout.switchHeight)
                .clip(RisoTheme.shapes.switch)
                .background(colors.surface)
                .border(RisoTheme.borders.standard, outline, RisoTheme.shapes.switch),
        ) {
            Box(
                modifier = Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(thumbInset)
                    .size(layout.switchThumbSize)
                    .clip(RisoTheme.shapes.switch)
                    .background(fill)
                    .border(RisoTheme.borders.standard, outline, RisoTheme.shapes.switch),
            )
        }
    }
}

/**
 * A full-width, clickable row led by a [RisoSwitch]. The whole row toggles the state.
 * The row keeps its mark and its label [RisoSpacing.small] from its edges, which leaves room for the focus ring, and
 * uses spare height for the ring's top and bottom bands.
 *
 * @param checked Whether the switch is on.
 * @param onCheckedChange Called with the new state when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param enabled Whether the row can be toggled.
 * @param content The row's label, placed after the switch.
 */
@Composable
public fun RisoSwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    ControlRow(
        role = Role.Switch,
        onClick = { onCheckedChange(!checked) },
        state = { toggleableState = ToggleableState(checked) },
        mark = { RisoSwitch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = modifier,
        enabled = enabled,
        content = content,
    )
}

// The selected dot's radius as a fraction of the radio button's diameter.
private const val SELECTED_DOT_FRACTION = 0.25f

/**
 * A circular radio button. The selected state shows a filled center in the content color.
 *
 * @param selected Whether this option is selected.
 * @param onClick Called when clicked, or `null` when a surrounding row handles clicks.
 * @param modifier The modifier applied to the radio button.
 * @param enabled Whether the radio button can be clicked.
 */
@Composable
public fun RisoRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = RisoTheme.colors
    val ringColor = if (enabled) colors.outline else colors.disabled
    val dotColor = if (enabled) colors.content else colors.disabled
    val radioBorderWidth = RisoTheme.borders.standard
    val resolvedModifier = if (onClick != null) {
        modifier
            .sizeIn(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics {
                this.selected = selected
                if (!enabled) disabled()
            }
            .ringSpace()
    } else {
        modifier
    }
    Box(modifier = resolvedModifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(RisoTheme.layout.radioButtonSize)) {
            drawCircle(color = colors.surface)
            drawCircle(
                color = ringColor,
                style = Stroke(width = radioBorderWidth.toPx()),
            )
            if (selected) {
                drawCircle(color = dotColor, radius = size.minDimension * SELECTED_DOT_FRACTION)
            }
        }
    }
}

/**
 * A full-width, clickable row led by a [RisoRadioButton].
 * The row keeps its mark and its label [RisoSpacing.small] from its edges, which leaves room for the focus ring, and
 * uses spare height for the ring's top and bottom bands.
 *
 * @param selected Whether this option is selected.
 * @param onClick Called when the row is clicked.
 * @param modifier The modifier applied to the row.
 * @param enabled Whether the row can be clicked.
 * @param content The row's label, placed after the radio button.
 */
@Composable
public fun RisoRadioRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    ControlRow(
        role = Role.RadioButton,
        onClick = onClick,
        state = { this.selected = selected },
        mark = { RisoRadioButton(selected = selected, onClick = null, enabled = enabled) },
        modifier = modifier,
        enabled = enabled,
        content = content,
    )
}

/**
 * A vertical group of [RisoRadioRow]s, exactly one of which is selected.
 *
 * @param T The type of the options.
 * @param options The options, in display order.
 * @param selected The current option. If several options equal it, only the first is shown selected.
 * @param onSelectionChange Called with the option the user clicks.
 * @param modifier The modifier applied to the group.
 * @param enabled Whether the options can be clicked.
 * @param label The group's label, or `null` or blank for none.
 * @param optionContent Draws the label of an option.
 */
@Composable
@Suppress("LongParameterList")
public fun <T> RisoRadioGroup(
    options: List<T>,
    selected: T,
    onSelectionChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    optionContent: @Composable RowScope.(T) -> Unit,
) {
    val selectedIndex = options.indexOf(selected)
    LabeledGroup(label = label, enabled = enabled, modifier = modifier) {
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        ) {
            options.forEachIndexed { index, option ->
                RisoRadioRow(
                    selected = index == selectedIndex,
                    onClick = { onSelectionChange(option) },
                    enabled = enabled,
                ) {
                    optionContent(option)
                }
            }
        }
    }
}
