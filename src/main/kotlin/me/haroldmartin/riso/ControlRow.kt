package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

// The mark is decorative. The row owns focus, the click and the merged description of its state.
@Composable
@Suppress("LongParameterList")
internal fun ControlRow(
    role: Role,
    onClick: () -> Unit,
    state: SemanticsPropertyReceiver.() -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    verticalPadding: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = role, onClick = onClick)
            .semantics(mergeDescendants = true) {
                state()
                if (!enabled) disabled()
            }
            .ringSpace(horizontalSpace = HorizontalRingSpace.Reserved, verticalPadding = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Row(
            modifier = Modifier.markSpacing(),
            horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

// With a height limit, the label may have no room for another line. Let the mark gap shrink
// by up to the width of the ring insets. Keep the preferred gap when the label can grow freely.
@Composable
private fun Modifier.markSpacing(): Modifier {
    val spacing = RisoTheme.spacing.small
    val depth = RisoTheme.borders.ringDepth()
    return layout { measurable, constraints ->
        val preferred = spacing.roundToPx()
        val insets = if (constraints.hasBoundedHeight) depth.roundToPx() * 2 else 0
        val minimum = (preferred - insets).coerceAtLeast(minimumValue = 0)
        val label = measurable.measure(constraints.offset(horizontal = -minimum))
        val width = constraints.constrainWidth(label.width + preferred)
        layout(width = width, height = label.height) {
            label.placeRelative(x = width - label.width, y = 0)
        }
    }
}
