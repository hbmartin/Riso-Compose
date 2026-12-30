package me.haroldmartin.riso

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * A full-width row for an item in a list: a title with optional supporting text, between an optional leading and
 * trailing control. Each of the three is its own touch and focus target, so one row can hold a checkbox that finishes
 * a task, a body that opens it and a button that deletes it. The body is announced as one element.
 *
 * To make the whole row one target instead, use [RisoCheckboxRow], [RisoRadioRow], [RisoSwitchRow] or [RisoActionRow].
 *
 * A [selected] item is the one the rest of the screen is about, such as the note a second pane shows. It has a strong
 * outline along the row's edge and its title in bold. The outline takes no room of its own, so selecting an item moves
 * nothing, as long as its title still fits in bold: keep the titles of such a list to one line.
 *
 * ```
 * RisoListItem(
 *     title = { Text(task.title) },
 *     onClick = { onOpen(task) },
 *     onClickLabel = "Edit",
 *     supporting = { Text(task.dueDate) },
 *     leading = { RisoCheckbox(checked = task.isDone, onCheckedChange = { onDone(task, it) }) },
 * )
 * ```
 *
 * @param title The item's main text, in [RisoTypography.body].
 * @param modifier The modifier applied to the row.
 * @param onClick Called when the title or the supporting text is clicked, or `null` when they aren't clickable.
 * @param onClickLabel What a click does, such as "Edit", for accessibility services.
 * @param enabled Whether the title and the supporting text can be clicked. The controls have their own settings.
 * @param selected Whether this is the item the rest of the screen shows. Accessibility services hear it as selected.
 * @param supporting Optional secondary text below the title, in [RisoTypography.supporting].
 * @param leading Optional control or mark before the title, such as a [RisoCheckbox]. Describe a checkbox with a
 * `contentDescription`, since it's announced apart from the title.
 * @param trailing Optional control or mark after the title, such as a [RisoIconButton].
 */
@Composable
@Suppress("LongParameterList")
public fun RisoListItem(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val contentColor = if (enabled) LocalContentColor.current else RisoTheme.colors.disabled
    val titleStyle = RisoTheme.typography.body.let { if (selected) it.copy(fontWeight = FontWeight.Bold) else it }
    Row(
        modifier = modifier.fillMaxWidth().selectedOutline(isSelected = selected),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier
                .weight(1f)
                .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
                .bodyClick(enabled = enabled, isSelected = selected, onClickLabel = onClickLabel, onClick = onClick)
                // A body that isn't clickable keeps the same space, so titles line up.
                .ringSpace(
                    horizontalSpace = HorizontalRingSpace.Reserved,
                    verticalPadding = RisoTheme.spacing.extraSmall,
                ),
            verticalArrangement = Arrangement.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                ProvideTextStyle(value = titleStyle, content = title)
                if (supporting != null) {
                    ProvideTextStyle(value = RisoTheme.typography.supporting, content = supporting)
                }
            }
        }
        trailing?.invoke()
    }
}

// Drawn over the row's edge, where the body keeps room for its focus ring, so it takes none of its own.
@Composable
@ReadOnlyComposable
private fun Modifier.selectedOutline(isSelected: Boolean): Modifier = if (isSelected) {
    border(width = RisoTheme.borders.strong, color = RisoTheme.colors.outline, shape = RisoTheme.shapes.control)
} else {
    this
}

@Composable
private fun Modifier.bodyClick(
    enabled: Boolean,
    isSelected: Boolean,
    onClickLabel: String?,
    onClick: (() -> Unit)?,
): Modifier {
    val borders = RisoTheme.borders
    val target = if (onClick == null) {
        semantics(mergeDescendants = true) {}
    } else {
        risoClickable(
            enabled = enabled,
            role = Role.Button,
            onClickLabel = onClickLabel,
            // The ring of a selected row would lie on the row's outline and not show. It moves inside the outline
            // above and below, where the body has the room, and stays on the body's edge at the sides.
            outline = if (isSelected) SidewaysOutline(overhang = borders.outlineRingInset(borders.strong)) else null,
            onClick = onClick,
        )
    }
    return if (isSelected) target.semantics { selected = true } else target
}

// A rectangle wider than the control by the ring's inset on each side. The ring is inset from it on all four sides,
// which puts it back on the control's own edge at the sides.
private data class SidewaysOutline(val overhang: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val reach = with(density) { overhang.toPx() }
        return Outline.Rectangle(Rect(left = -reach, top = 0f, right = size.width + reach, bottom = size.height))
    }
}
