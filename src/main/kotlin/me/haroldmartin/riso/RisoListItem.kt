package me.haroldmartin.riso

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

/**
 * A full-width row for an item in a list: a title with optional supporting text, between an optional leading and
 * trailing control. Each of the three is its own touch and focus target, so one row can hold a checkbox that finishes
 * a task, a body that opens it and a button that deletes it. The body is announced as one element.
 *
 * To make the whole row one target instead, use [RisoCheckboxRow], [RisoRadioRow], [RisoSwitchRow] or [RisoActionRow].
 *
 * A [selected] item is the one the rest of the screen is about, such as the note a second pane shows. It has a strong
 * outline along the row's edge and its title in bold. Every item keeps its title [RisoSpacing.small] from an edge of
 * the row with no control at it, which is clear of that outline, so selecting an item moves nothing, as long as its
 * title still fits in bold: keep the titles of such a list to one line.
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
    val hasLeading = leading != null
    val hasTrailing = trailing != null
    val ring = selectedRing(isSelected = selected, hasLeading = hasLeading, hasTrailing = hasTrailing)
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
                .bodyClick(enabled = enabled, selectedRing = ring, onClickLabel = onClickLabel, onClick = onClick)
                .bodySpace(hasLeading = hasLeading, hasTrailing = hasTrailing),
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

// Drawn over the row's edge, where the body keeps room for it, so it takes none of its own.
@Composable
@ReadOnlyComposable
private fun Modifier.selectedOutline(isSelected: Boolean): Modifier = if (isSelected) {
    border(width = RisoTheme.borders.strong, color = RisoTheme.colors.outline, shape = RisoTheme.shapes.control)
} else {
    this
}

// A body that isn't clickable keeps the same space, so titles line up. At a side without a control the body lies on
// the row's edge, and keeps what every full-width row keeps there. Vertical padding clears the strong outline's ring
// inset too, so tall selected items stay clear of the ring under thick borders.
@Composable
private fun Modifier.bodySpace(hasLeading: Boolean, hasTrailing: Boolean): Modifier {
    val borders = RisoTheme.borders
    val edgePadding = rowEdgePadding()
    val verticalPadding = max(
        a = RisoTheme.spacing.extraSmall.nonNegativeFinite(),
        b = borders.outlineRingInset(outlineWidth = borders.strong),
    )
    return ringSpace(horizontalSpace = HorizontalRingSpace.Reserved, verticalPadding = verticalPadding)
        .padding(start = if (hasLeading) 0.dp else edgePadding, end = if (hasTrailing) 0.dp else edgePadding)
}

// The shape the ring of a selected row is inset from, or null for a row that isn't selected. That ring would lie on
// the row's outline and not show, so it goes inside the outline wherever the body lies on the row's edge: above,
// below, and at a side without a control. At a side with one, the body's edge is inside the row, and the ring stays
// on it.
@Composable
@ReadOnlyComposable
private fun selectedRing(isSelected: Boolean, hasLeading: Boolean, hasTrailing: Boolean): Shape? {
    val borders = RisoTheme.borders
    val inset = borders.outlineRingInset(borders.strong)
    return if (isSelected) {
        SidewaysOutline(
            startOverhang = if (hasLeading) inset else 0.dp,
            endOverhang = if (hasTrailing) inset else 0.dp,
        )
    } else {
        null
    }
}

@Composable
private fun Modifier.bodyClick(
    enabled: Boolean,
    selectedRing: Shape?,
    onClickLabel: String?,
    onClick: (() -> Unit)?,
): Modifier {
    val target = if (onClick == null) {
        semantics(mergeDescendants = true) {}
    } else {
        risoClickable(
            enabled = enabled,
            role = Role.Button,
            onClickLabel = onClickLabel,
            outline = selectedRing,
            onClick = onClick,
        )
    }
    return if (selectedRing != null) target.semantics { selected = true } else target
}

// A rectangle wider than the control by the ring's inset at a side where the ring belongs on the control's own edge.
// The ring is inset from the rectangle on all four sides, which puts it back on that edge there.
private data class SidewaysOutline(val startOverhang: Dp, val endOverhang: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val start = with(density) { startOverhang.toPx() }
        val end = with(density) { endOverhang.toPx() }
        val isLeftToRight = layoutDirection == LayoutDirection.Ltr
        return Outline.Rectangle(
            Rect(
                left = if (isLeftToRight) -start else -end,
                top = 0f,
                right = size.width + if (isLeftToRight) end else start,
                bottom = size.height,
            ),
        )
    }
}
