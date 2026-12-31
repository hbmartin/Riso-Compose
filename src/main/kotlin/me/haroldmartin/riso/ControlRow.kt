package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

// The mark is decorative. The row owns focus, the click and the merged description of its state. Measuring
// the mark first keeps filling or wrapping content from squeezing out an end mark, while still letting
// content keep its natural width in an unbounded-width parent. Both slots stay in fixed composition order,
// so toggling markPosition preserves remembered state. The row keeps rowEdgePadding() between the ring and what
// stands at each of its ends, so what is first in a row starts where a RisoListItem's title does. A row capped
// below the touch target plus the ring can't grow to wrap its content, so there the content may take that padding
// and up to both ring depths of the gap between the mark and itself; everywhere else rows keep both, so
// start-marked labels line up.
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
    val edgePadding = rowEdgePadding()
    val tightHeight = controlRowTightHeight()
    val measurePolicy = remember(isMarkAtEnd, spacing, depth, edgePadding, tightHeight) {
        ControlRowMeasurePolicy(
            isMarkAtEnd = isMarkAtEnd,
            spacing = spacing,
            depth = depth,
            edgePadding = edgePadding,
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

// How far from its edge a full-width row's content starts: RisoSpacing.small, or further in when the borders are
// thick. That clears the outline a selected RisoListItem draws on its edge and the ring that goes inside that
// outline. Every row keeps it, selected or not and outlined or not, so selecting moves nothing and what comes first
// in each row starts where it does in the others.
internal fun RisoBorders.rowInset(spacing: RisoSpacing): Dp =
    max(a = spacing.small.nonNegativeFinite(), b = outlineRingInset(outlineWidth = strong) + ringDepth())

// What a full-width row keeps between the room for its focus ring and its content, at each side that lies on its
// edge, so the content starts rowInset() from that edge.
@Composable
@ReadOnlyComposable
internal fun rowEdgePadding(): Dp {
    val borders = RisoTheme.borders
    return borders.rowInset(spacing = RisoTheme.spacing) - borders.ringDepth()
}

// Below this height a row can't grow to wrap its content, so its content may borrow padding and gap.
@Composable
@ReadOnlyComposable
internal fun controlRowTightHeight(): Dp = RisoTheme.layout.minimumTouchTarget + RisoTheme.borders.ringDepth() * 2

// The extra width a tight ControlRow offers its content beyond the normal gap and end padding.
internal fun Density.controlRowTightSlack(spacing: Dp, depth: Dp, edgePadding: Dp): Int {
    val preferred = spacing.roundToPx().coerceAtLeast(minimumValue = 0)
    val edges = edgePadding.roundToPx().coerceAtLeast(minimumValue = 0) * 2
    val tightKept = (preferred - depth.roundToPx() * 2).coerceAtLeast(minimumValue = 0)
    return preferred + edges - tightKept
}

// A parent sizing the row by its intrinsics gets the split measuring uses: the mark at its natural width, the
// preferred gap, the padding at both ends, and the rest of the width for the content. The default intrinsics would
// report the mark as wide as the whole query and so ask the content for its height at no width at all.
private class ControlRowMeasurePolicy(
    private val isMarkAtEnd: Boolean,
    private val spacing: Dp,
    private val depth: Dp,
    private val edgePadding: Dp,
    private val tightHeight: Dp,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (mark, content) = slots(measurables)
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val markPlaceable = mark.measure(loose)
        val preferred = preferredGap()
        val edges = edges()
        val isTight = constraints.hasBoundedHeight && constraints.maxHeight < tightHeight.roundToPx()
        val kept = if (isTight) {
            (preferred - depth.roundToPx() * 2).coerceAtLeast(minimumValue = 0)
        } else {
            preferred + edges
        }
        val contentMaxWidth = contentWidth(
            available = constraints.maxWidth,
            markWidth = markPlaceable.width,
            gap = kept,
        )
        val contentPlaceable = content.measure(loose.copy(maxWidth = contentMaxWidth))
        val width = constraints.constrainWidth(
            layoutSize(total = markPlaceable.width.toLong() + preferred + edges + contentPlaceable.width),
        )
        val height = constraints.constrainHeight(maxOf(a = markPlaceable.height, b = contentPlaceable.height))
        // What a tight row's content leaves goes to the gap first, and then to both ends alike.
        val spare = (width - markPlaceable.width - contentPlaceable.width).coerceAtLeast(minimumValue = 0)
        val gap = spare.coerceAtMost(maximumValue = preferred)
        val edge = ((spare - gap) / 2).coerceAtMost(maximumValue = edges / 2)
        return layout(width = width, height = height) {
            val markY = Alignment.CenterVertically.align(size = markPlaceable.height, space = height)
            val contentY = Alignment.CenterVertically.align(size = contentPlaceable.height, space = height)
            if (isMarkAtEnd) {
                contentPlaceable.placeRelative(x = edge, y = contentY)
                markPlaceable.placeRelative(x = width - markPlaceable.width - edge, y = markY)
            } else {
                markPlaceable.placeRelative(x = edge, y = markY)
                contentPlaceable.placeRelative(x = edge + markPlaceable.width + gap, y = contentY)
            }
        }
    }

    // Width intrinsic queries keep the preferred gap and the padding at both ends, to match measure's preferred
    // width and keep labels aligned.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        val safeHeight = intrinsicCrossAxis(height)
        return totalWidth(
            markWidth = mark.minIntrinsicWidth(safeHeight),
            gap = preferredGap() + edges(),
            contentWidth = content.minIntrinsicWidth(safeHeight),
            height = height,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        val safeHeight = intrinsicCrossAxis(height)
        return totalWidth(
            markWidth = mark.maxIntrinsicWidth(safeHeight),
            gap = preferredGap() + edges(),
            contentWidth = content.maxIntrinsicWidth(safeHeight),
            height = height,
        )
    }

    // Height intrinsic queries carry no height bound, so the row isn't tight and keeps the gap and the padding.
    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        val safeWidth = intrinsicCrossAxis(width)
        val markWidth = mark.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = safeWidth)
        val contentWidth = contentWidth(available = safeWidth, markWidth = markWidth, gap = preferredGap() + edges())
        return totalHeight(
            markHeight = mark.minIntrinsicHeight(markWidth),
            contentHeight = content.minIntrinsicHeight(contentWidth),
            width = width,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        val safeWidth = intrinsicCrossAxis(width)
        val markWidth = mark.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = safeWidth)
        val contentWidth = contentWidth(available = safeWidth, markWidth = markWidth, gap = preferredGap() + edges())
        return totalHeight(
            markHeight = mark.maxIntrinsicHeight(markWidth),
            contentHeight = content.maxIntrinsicHeight(contentWidth),
            width = width,
        )
    }

    private fun Density.preferredGap(): Int = spacing.roundToPx().coerceAtLeast(minimumValue = 0)

    // The padding at both ends together.
    private fun Density.edges(): Int = edgePadding.roundToPx().coerceAtLeast(minimumValue = 0) * 2
}

private fun <T> slots(measurables: List<List<T>>): Pair<T, T> {
    val (markNodes, contentNodes) = twoSlots(measurables)
    return checkNotNull(markNodes.singleOrNull()) to checkNotNull(contentNodes.singleOrNull())
}

// An unbounded width stays unbounded, so the content keeps its natural width.
private fun contentWidth(available: Int, markWidth: Int, gap: Int): Int = if (available == Constraints.Infinity) {
    available
} else {
    (available - markWidth - gap).coerceAtLeast(minimumValue = 0)
}

// ControlRow always sits directly inside RingSpaceNode, so propagating Constraints.Infinity lets RingSpaceNode apply
// UNBOUNDED_INTRINSIC_SIZE once without adding ring insets or vertical padding onto the sentinel.
private fun totalWidth(markWidth: Int, gap: Int, contentWidth: Int, height: Int): Int =
    if (maxOf(a = markWidth, b = contentWidth) == Constraints.Infinity) {
        Constraints.Infinity
    } else {
        intrinsicSize(total = markWidth.toLong() + gap + contentWidth, otherAxis = height, isUnbounded = false)
    }

private fun totalHeight(markHeight: Int, contentHeight: Int, width: Int): Int {
    val height = maxOf(a = markHeight, b = contentHeight)
    return if (height == Constraints.Infinity) {
        Constraints.Infinity
    } else {
        intrinsicSize(total = height.toLong(), otherAxis = width, isUnbounded = false)
    }
}
