package me.haroldmartin.riso

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
            .risoClickable(enabled = enabled, role = Role.Checkbox, roomYieldsToContent = true) {
                onCheckedChange(!checked)
            }
            .semantics {
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            }
    } else {
        modifier
    }
    Box(modifier = resolvedModifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(RisoTheme.spacing.large)
                .clip(RisoTheme.shapes.control)
                .border(RisoTheme.borders.standard, color, RisoTheme.shapes.control),
        ) {
            if (checked) {
                RisoGlyph(
                    glyph = RisoGlyphs.Check,
                    modifier = Modifier.fillMaxSize().padding(RisoTheme.spacing.extraSmall),
                    color = color,
                )
            }
        }
    }
}

/**
 * A full-width, clickable row led by a [RisoCheckbox]. The whole row toggles the state.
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = Role.Checkbox) {
                onCheckedChange(!checked)
            }
            .semantics(mergeDescendants = true) {
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            },
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoCheckbox(checked = checked, onCheckedChange = null, enabled = enabled)
        content()
    }
}

/**
 * An outlined switch whose thumb sits at the end when checked and fills with the accent color.
 *
 * @param checked Whether the switch is on.
 * @param onCheckedChange Called with the new state when clicked, or `null` when a surrounding row handles clicks.
 * @param modifier The modifier applied to the switch.
 * @param enabled Whether the switch can be toggled.
 */
@Composable
@Suppress("CognitiveComplexMethod")
public fun RisoSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = RisoTheme.colors
    val outline = if (enabled) colors.outline else colors.disabled
    val resolvedModifier = if (onCheckedChange != null) {
        modifier
            .sizeIn(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(enabled = enabled, role = Role.Switch, roomYieldsToContent = true) {
                onCheckedChange(!checked)
            }
            .semantics {
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            }
    } else {
        modifier
    }
    Box(modifier = resolvedModifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(width = RisoTheme.layout.minimumTouchTarget, height = RisoTheme.spacing.extraLarge)
                .clip(RisoTheme.shapes.control)
                .border(RisoTheme.borders.standard, outline, RisoTheme.shapes.control),
        ) {
            Box(
                modifier = Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(RisoTheme.spacing.extraSmall)
                    .size(RisoTheme.spacing.large)
                    .clip(RisoTheme.shapes.control)
                    .background(if (checked && enabled) colors.accent else colors.surface)
                    .border(RisoTheme.borders.standard, outline, RisoTheme.shapes.control),
            )
        }
    }
}

/**
 * A full-width, clickable row led by a [RisoSwitch]. The whole row toggles the state.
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = Role.Switch) {
                onCheckedChange(!checked)
            }
            .semantics(mergeDescendants = true) {
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            },
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
        content()
    }
}

/**
 * A circular radio button. The selected state shows a filled center in the accent color.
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
    val color = when {
        !enabled -> colors.disabled
        selected -> colors.accent
        else -> colors.outline
    }
    val radioBorderWidth = RisoTheme.borders.standard
    val resolvedModifier = if (onClick != null) {
        modifier
            .sizeIn(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(enabled = enabled, role = Role.RadioButton, roomYieldsToContent = true, onClick = onClick)
            .semantics {
                this.selected = selected
                if (!enabled) disabled()
            }
    } else {
        modifier
    }
    Box(modifier = resolvedModifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(RisoTheme.spacing.large)) {
            drawCircle(
                color = color,
                style = Stroke(width = radioBorderWidth.toPx()),
            )
            if (selected) {
                drawCircle(color = color, radius = size.minDimension * 0.25f)
            }
        }
    }
}

/**
 * A full-width, clickable row led by a [RisoRadioButton].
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                if (!enabled) disabled()
            },
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoRadioButton(selected = selected, onClick = null, enabled = enabled)
        content()
    }
}

/**
 * A vertical group of [RisoRadioRow]s, exactly one of which is selected.
 *
 * @param T The type of the options.
 * @param options The options, in display order.
 * @param selected The current option. If several options equal it, only the first is shown selected.
 * @param onSelectionChange Called with the option the user clicks.
 * @param modifier The modifier applied to the group.
 * @param optionContent Draws the label of an option.
 */
@Composable
public fun <T> RisoRadioGroup(
    options: List<T>,
    selected: T,
    onSelectionChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    optionContent: @Composable RowScope.(T) -> Unit,
) {
    val selectedIndex = options.indexOf(selected)
    Column(
        modifier = modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
    ) {
        options.forEachIndexed { index, option ->
            RisoRadioRow(
                selected = index == selectedIndex,
                onClick = { onSelectionChange(option) },
            ) {
                optionContent(option)
            }
        }
    }
}
