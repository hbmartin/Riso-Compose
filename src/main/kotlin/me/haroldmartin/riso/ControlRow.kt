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
        ControlRowMeasurePolicy(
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

// A parent sizing the row by its intrinsics gets the split measuring uses: the mark at its natural width, the
// preferred gap, and the rest of the width for the content. The default intrinsics would report the mark as wide
// as the whole query and so ask the content for its height at no width at all.
private class ControlRowMeasurePolicy(
    private val isMarkAtEnd: Boolean,
    private val spacing: Dp,
    private val depth: Dp,
    private val tightHeight: Dp,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (mark, content) = slots(measurables)
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val markPlaceable = mark.measure(loose)
        val preferred = preferredGap()
        val isTight = constraints.hasBoundedHeight && constraints.maxHeight < tightHeight.roundToPx()
        val insets = if (isTight) depth.roundToPx() * 2 else 0
        val minimum = (preferred - insets).coerceAtLeast(minimumValue = 0)
        val contentMaxWidth = contentWidth(
            available = constraints.maxWidth,
            markWidth = markPlaceable.width,
            gap = minimum,
        )
        val contentPlaceable = content.measure(loose.copy(maxWidth = contentMaxWidth))
        val width = constraints.constrainWidth(
            layoutSize(total = markPlaceable.width.toLong() + preferred + contentPlaceable.width),
        )
        val height = constraints.constrainHeight(maxOf(a = markPlaceable.height, b = contentPlaceable.height))
        return layout(width = width, height = height) {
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

    // Width intrinsic queries keep the preferred gap to match measure's preferred width and keep labels aligned.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        return totalWidth(
            markWidth = mark.minIntrinsicWidth(height),
            gap = preferredGap(),
            contentWidth = content.minIntrinsicWidth(height),
            height = height,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        return totalWidth(
            markWidth = mark.maxIntrinsicWidth(height),
            gap = preferredGap(),
            contentWidth = content.maxIntrinsicWidth(height),
            height = height,
        )
    }

    // Height intrinsic queries carry no height bound, so the row isn't tight and keeps the preferred gap.
    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        val markWidth = mark.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = width)
        val contentWidth = contentWidth(available = width, markWidth = markWidth, gap = preferredGap())
        return intrinsicSize(
            total = maxOf(a = mark.minIntrinsicHeight(markWidth), b = content.minIntrinsicHeight(contentWidth))
                .toLong(),
            otherAxis = width,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int {
        val (mark, content) = slots(measurables)
        val markWidth = mark.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(maximumValue = width)
        val contentWidth = contentWidth(available = width, markWidth = markWidth, gap = preferredGap())
        return intrinsicSize(
            total = maxOf(a = mark.maxIntrinsicHeight(markWidth), b = content.maxIntrinsicHeight(contentWidth))
                .toLong(),
            otherAxis = width,
        )
    }

    private fun Density.preferredGap(): Int = spacing.roundToPx().coerceAtLeast(minimumValue = 0)
}

private fun <T> slots(measurables: List<List<T>>): Pair<T, T> {
    val (markNodes, contentNodes) = measurables
    return checkNotNull(markNodes.singleOrNull()) to checkNotNull(contentNodes.singleOrNull())
}

// An unbounded width stays unbounded, so the content keeps its natural width.
private fun contentWidth(available: Int, markWidth: Int, gap: Int): Int = if (available == Constraints.Infinity) {
    available
} else {
    (available - markWidth - gap).coerceAtLeast(minimumValue = 0)
}

private fun totalWidth(markWidth: Int, gap: Int, contentWidth: Int, height: Int): Int =
    intrinsicSize(total = markWidth.toLong() + gap + contentWidth, otherAxis = height)
