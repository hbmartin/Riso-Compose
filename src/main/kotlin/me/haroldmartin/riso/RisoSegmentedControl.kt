package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign

/**
 * A row of joined, equally wide segments, exactly one of which is selected. Use it for two to four short choices that
 * change what a screen shows, such as a list's filter. For more or longer choices, use [RisoOptionGroup], whose
 * buttons wrap, or [RisoSelectField], which takes one line however many there are.
 *
 * The selected segment shows a check, a bold label and a strong outline. The segments stack when a label doesn't fit
 * on one line, at a large text size for example. Selecting another never changes the arrangement.
 *
 * Use [RisoTabBar] for navigation between main screens.
 *
 * @param T The type of the options.
 * @param options The options, in display order.
 * @param selected The current option. If several options equal it, only the first is shown selected. If none does,
 * every option is shown unselected.
 * @param onSelectionChange Called with the option the user clicks.
 * @param modifier The modifier applied to the control.
 * @param enabled Whether the options can be clicked.
 * @param label The control's label, or `null` or blank for none.
 * @param optionLabel Returns the text shown for an option.
 */
@Composable
public fun <T> RisoSegmentedControl(
    options: List<T>,
    selected: T,
    onSelectionChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    optionLabel: @Composable (T) -> String,
) {
    val selectedIndex = options.indexOf(selected)
    val labels = options.map { option -> optionLabel(option) }
    LabeledGroup(label = label, enabled = enabled, modifier = modifier) {
        SegmentRow(labels = labels) { index, shape ->
            Segment(
                label = labels[index],
                isSelected = index == selectedIndex,
                enabled = enabled,
                shape = shape,
                onClick = { onSelectionChange(options[index]) },
            )
        }
    }
}

@Composable
private fun SegmentRow(labels: List<String>, segment: @Composable (Int, Shape) -> Unit) {
    val measurer = rememberTextMeasurer(cacheSize = labels.size.coerceAtLeast(minimumValue = 1))
    val arrangement = remember { SegmentArrangement() }
    val shape = RisoTheme.shapes.control
    val spacing = RisoTheme.spacing
    val sizes = SegmentSizes(
        // Keep room for the check and the bold label in every segment.
        chrome = spacing.small * 2 + RisoTheme.layout.checkMarkSize + spacing.extraSmall,
        outline = RisoTheme.borders.standard,
        labelStyle = RisoTheme.typography.label.copy(fontWeight = FontWeight.Bold),
    )
    Layout(
        content = {
            labels.forEachIndexed { index, _ ->
                val isLast = index == labels.lastIndex
                val segmentShape = remember(key1 = shape, key2 = index, key3 = isLast) {
                    SegmentShape(base = shape, isFirst = index == 0, isLast = isLast, arrangement = arrangement)
                }
                segment(index, segmentShape)
            }
        },
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        measurePolicy = remember(key1 = labels, key2 = sizes, key3 = measurer) {
            SegmentMeasurePolicy(labels = labels, sizes = sizes, measurer = measurer, arrangement = arrangement)
        },
    )
}

@Composable
private fun Segment(label: String, isSelected: Boolean, enabled: Boolean, shape: Shape, onClick: () -> Unit) {
    val colors = RisoTheme.colors
    val spacing = RisoTheme.spacing
    val contentColor = if (enabled) colors.content else colors.disabled
    Row(
        modifier = Modifier
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = Role.RadioButton, outline = shape, onClick = onClick)
            .semantics {
                selected = isSelected
                if (!enabled) disabled()
            }
            .background(color = colors.surface, shape = shape)
            .border(
                width = if (isSelected) RisoTheme.borders.strong else RisoTheme.borders.standard,
                color = if (enabled) colors.outline else colors.disabled,
                shape = shape,
            )
            .padding(spacing.small),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelected) {
            RisoGlyph(
                glyph = RisoGlyphKind.Check,
                modifier = Modifier.padding(end = spacing.extraSmall).size(RisoTheme.layout.checkMarkSize),
                color = contentColor,
            )
        }
        Text(
            text = label,
            color = contentColor,
            style = RisoTheme.typography.label,
            fontWeight = if (isSelected) FontWeight.Bold else null,
            textAlign = TextAlign.Center,
        )
    }
}
