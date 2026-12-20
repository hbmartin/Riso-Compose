package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp

// The mark is decorative. The row owns focus, the click and the merged description of its state. Measuring
// the mark first keeps filling or wrapping content from squeezing out an end mark, while still letting
// content keep its natural width in an unbounded-width parent. Both slots stay in fixed composition order,
// so toggling markPosition preserves remembered state. A row capped below the touch target plus the ring
// may shrink the gap between the mark and content by up to both ring depths; everywhere else rows keep
// the preferred gap so start-marked labels line up.
@Composable
@Suppress("LongParameterList")
internal fun ControlRow(
    role: Role,
    onClick: () -> Unit,
    state: SemanticsPropertyReceiver.() -> Unit,
    mark: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    markPosition: RisoMarkPosition = RisoMarkPosition.Start,
    verticalPadding: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val contentColor = if (enabled) LocalContentColor.current else RisoTheme.colors.disabled
    val isMarkAtEnd = markPosition == RisoMarkPosition.End
    val spacing = RisoTheme.spacing.small
    val depth = RisoTheme.borders.ringDepth()
    val tightHeight = RisoTheme.layout.minimumTouchTarget + depth * 2
    val measurePolicy = remember(isMarkAtEnd, spacing, depth, tightHeight) {
        controlRowMeasurePolicy(
            isMarkAtEnd = isMarkAtEnd,
            spacing = spacing,
            depth = depth,
            tightHeight = tightHeight,
        )
    }
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Layout(
            contents = listOf(
                mark,
                {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                },
            ),
            modifier = modifier
                .fillMaxWidth()
                .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
                .risoClickable(enabled = enabled, role = role, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    state()
                    if (!enabled) disabled()
                }
                .ringSpace(horizontalSpace = HorizontalRingSpace.Reserved, verticalPadding = verticalPadding),
            measurePolicy = measurePolicy,
        )
    }
}

private fun controlRowMeasurePolicy(
    isMarkAtEnd: Boolean,
    spacing: Dp,
    depth: Dp,
    tightHeight: Dp,
): MultiContentMeasurePolicy = MultiContentMeasurePolicy { (markNodes, contentNodes), constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val markPlaceable = checkNotNull(markNodes.singleOrNull()).measure(loose)
    val preferred = spacing.roundToPx().coerceAtLeast(minimumValue = 0)
    val isTight = constraints.hasBoundedHeight && constraints.maxHeight < tightHeight.roundToPx()
    val insets = if (isTight) depth.roundToPx() * 2 else 0
    val minimum = (preferred - insets).coerceAtLeast(minimumValue = 0)
    val contentMaxWidth = if (constraints.hasBoundedWidth) {
        (constraints.maxWidth - markPlaceable.width - minimum).coerceAtLeast(minimumValue = 0)
    } else {
        Constraints.Infinity
    }
    val contentPlaceable = checkNotNull(contentNodes.singleOrNull())
        .measure(loose.copy(maxWidth = contentMaxWidth))
    val width = constraints.constrainWidth(markPlaceable.width + preferred + contentPlaceable.width)
    val height = constraints.constrainHeight(maxOf(a = markPlaceable.height, b = contentPlaceable.height))
    layout(width = width, height = height) {
        val markY = Alignment.CenterVertically.align(size = markPlaceable.height, space = height)
        val contentY = Alignment.CenterVertically.align(size = contentPlaceable.height, space = height)
        if (isMarkAtEnd) {
            contentPlaceable.placeRelative(x = 0, y = contentY)
            markPlaceable.placeRelative(x = width - markPlaceable.width, y = markY)
        } else {
            val gap = (width - markPlaceable.width - contentPlaceable.width).coerceIn(
                minimumValue = 0,
                maximumValue = preferred,
            )
            markPlaceable.placeRelative(x = 0, y = markY)
            contentPlaceable.placeRelative(x = markPlaceable.width + gap, y = contentY)
        }
    }
}
