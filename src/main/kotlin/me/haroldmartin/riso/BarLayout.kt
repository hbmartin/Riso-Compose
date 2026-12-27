@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

// A bar with a mark or control at the start, text, and actions at the end. The actions move below the text when they
// would leave it less than half the bar and less than it needs. The text is Riso's own, so its intrinsics can be asked
// for; the actions are the caller's and are only measured.
@Composable
internal fun BarLayout(
    start: @Composable () -> Unit,
    text: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = RisoTheme.spacing.small
    Layout(
        contents = listOf(
            start,
            text,
            {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(space = gap, alignment = Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    content = { actions() },
                )
            },
        ),
        modifier = modifier,
        measurePolicy = remember(gap) { BarMeasurePolicy(gap) },
    )
}

private class BarMeasurePolicy(private val gap: Dp) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (startNodes, textNodes, actionNodes) = measurables
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = startNodes.singleOrNull()?.measure(loose)
        val actions = checkNotNull(actionNodes.singleOrNull()).measure(loose)
        val textNode = checkNotNull(textNodes.singleOrNull())
        val space = split(
            total = constraints.maxWidth,
            start = start?.width ?: 0,
            actions = actions.width,
            text = textNode,
        )
        val gapPx = gap.roundToPx()
        // Actions on a line of their own keep their height, and the text gets the rest.
        val textHeight = if (space.isWrapped && constraints.hasBoundedHeight) {
            (constraints.maxHeight.toLong() - gapPx - actions.height)
                .coerceIn(minimumValue = 0L, maximumValue = constraints.maxHeight.toLong())
                .toInt()
        } else {
            constraints.maxHeight
        }
        val text = textNode.measure(loose.copy(maxWidth = space.textWidth, maxHeight = textHeight))
        val textEnd = maxOf(a = start?.width ?: 0, b = space.textStart + text.width)
        val natural = when {
            space.isWrapped -> maxOf(a = textEnd, b = actions.width)
            actions.width > 0 -> layoutSize(total = endAfter(end = textEnd.toLong(), gap = gapPx, size = actions.width))
            else -> textEnd
        }
        val width = constraints.constrainWidth(natural)
        val line = maxOf(
            a = start?.height ?: 0,
            b = text.height,
            c = if (space.isWrapped) 0 else actions.height,
        )
        // Drop or shrink the gap before letting wrapped actions run out of a bar with a fixed height.
        val actionsGap = wrappedGap(
            isWrapped = space.isWrapped,
            line = line,
            actionsHeight = actions.height,
            constraints = constraints,
            gapPx = gapPx,
        )
        val height = constraints.constrainHeight(
            if (space.isWrapped) maxOf(a = line, b = line + actionsGap + actions.height) else line,
        )
        return layout(width = width, height = height) {
            start?.placeRelative(x = 0, y = Alignment.CenterVertically.align(size = start.height, space = line))
            text.placeRelative(
                x = space.textStart,
                y = Alignment.CenterVertically.align(size = text.height, space = line),
            )
            actions.placeRelative(
                x = width - actions.width,
                y = if (space.isWrapped) {
                    line + actionsGap
                } else {
                    Alignment.CenterVertically.align(size = actions.height, space = line)
                },
            )
        }
    }

    private fun wrappedGap(
        isWrapped: Boolean,
        line: Int,
        actionsHeight: Int,
        constraints: Constraints,
        gapPx: Int,
    ): Int {
        if (!isWrapped || line == 0) return 0
        val room = constraints.maxHeight - line - actionsHeight
        // Negative spacing has to pass through, so no coerceIn: it throws when the maximum is below the minimum.
        val fitting = if (constraints.hasBoundedHeight) {
            minOf(a = room.coerceAtLeast(minimumValue = 0), b = gapPx)
        } else {
            gapPx
        }
        return fitting.coerceAtLeast(minimumValue = -line)
    }

    // Where a part ends that comes after one ending at [end]. A negative gap overlaps the two, but moves neither out of
    // the bar when it's larger than one of them.
    private fun endAfter(end: Long, gap: Int, size: Int): Long =
        maxOf(a = end, b = (end + gap).coerceAtLeast(minimumValue = 0L) + size)

    private data class Space(val textStart: Int, val textWidth: Int, val isWrapped: Boolean)

    private fun IntrinsicMeasureScope.split(total: Int, start: Int, actions: Int, text: IntrinsicMeasurable): Space {
        val gapPx = gap.roundToPx()
        val textStart = if (start > 0) (start + gapPx).coerceAtLeast(minimumValue = 0) else 0
        if (total == Constraints.Infinity) return Space(textStart = textStart, textWidth = total, isWrapped = false)
        val full = (total - textStart).coerceAtLeast(minimumValue = 0)
        val beside = if (actions > 0) {
            (full.toLong() - actions - gapPx).coerceIn(minimumValue = 0L, maximumValue = full.toLong()).toInt()
        } else {
            full
        }
        val wanted = maxOf(
            a = text.minIntrinsicWidth(Constraints.Infinity),
            b = minOf(a = text.maxIntrinsicWidth(Constraints.Infinity), b = total / 2),
        )
        val isWrapped = actions > 0 && beside < wanted
        return Space(textStart = textStart, textWidth = if (isWrapped) full else beside, isWrapped = isWrapped)
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = heightAt(measurables = measurables, width = width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = heightAt(measurables = measurables, width = width)

    private fun IntrinsicMeasureScope.heightAt(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int {
        val safeWidth = intrinsicCrossAxis(width)
        val (start, text, actions) = measurables.map { it.singleOrNull() }
        val startWidth = start.widthWithin(safeWidth)
        val actionsWidth = actions.widthWithin(safeWidth)
        val space = split(total = safeWidth, start = startWidth, actions = actionsWidth, text = checkNotNull(text))
        val actionsHeight = actions?.maxIntrinsicHeight(actionsWidth) ?: 0
        val line = maxOf(a = start?.maxIntrinsicHeight(startWidth) ?: 0, b = text.maxIntrinsicHeight(space.textWidth))
        val wrappedHeight = if (line == 0) {
            actionsHeight.toLong()
        } else {
            endAfter(end = line.toLong(), gap = gap.roundToPx(), size = actionsHeight)
        }
        return if (space.isWrapped) layoutSize(total = wrappedHeight) else maxOf(a = line, b = actionsHeight)
    }

    private fun IntrinsicMeasurable?.widthWithin(width: Int): Int =
        if (this == null) 0 else maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(width)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val natural = measurables.map { nodes -> nodes.singleOrNull().widthWithin(Constraints.Infinity) }
        val gapPx = gap.roundToPx()
        val width = natural.filter { it > 0 }.fold(initial = 0L) { end, size ->
            if (end == 0L) size.toLong() else endAfter(end = end, gap = gapPx, size = size)
        }
        return layoutSize(total = width)
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (start, text, actions) = measurables.map { it.singleOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0 }
        val firstLine = if (start > 0) {
            endAfter(end = start.toLong(), gap = gap.roundToPx(), size = text)
        } else {
            text.toLong()
        }
        return layoutSize(total = maxOf(a = firstLine, b = actions.toLong()))
    }
}
