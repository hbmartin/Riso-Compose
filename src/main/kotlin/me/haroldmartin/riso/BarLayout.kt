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
            (constraints.maxHeight - gapPx - actions.height).coerceAtLeast(minimumValue = 0)
        } else {
            constraints.maxHeight
        }
        val text = textNode.measure(loose.copy(maxWidth = space.textWidth, maxHeight = textHeight))
        val natural = if (space.isWrapped) {
            maxOf(a = space.textStart + text.width, b = actions.width)
        } else {
            space.textStart + text.width + if (actions.width > 0) actions.width + gapPx else 0
        }
        val width = constraints.constrainWidth(natural)
        val line = maxOf(
            a = start?.height ?: 0,
            b = text.height,
            c = if (space.isWrapped) 0 else actions.height,
        )
        // Drop or shrink the gap before letting wrapped actions run out of a bar with a fixed height.
        val actionsGap = wrappedGap(
            line = line,
            actionsHeight = actions.height,
            constraints = constraints,
            gapPx = gapPx,
        )
        val height = constraints.constrainHeight(if (space.isWrapped) line + actionsGap + actions.height else line)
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

    private fun wrappedGap(line: Int, actionsHeight: Int, constraints: Constraints, gapPx: Int): Int {
        val room = constraints.maxHeight - line - actionsHeight
        // Negative spacing has to pass through, so no coerceIn: it throws when the maximum is below the minimum.
        return when {
            line == 0 -> 0
            constraints.hasBoundedHeight -> minOf(a = room.coerceAtLeast(minimumValue = 0), b = gapPx)
            else -> gapPx
        }
    }

    private data class Space(val textStart: Int, val textWidth: Int, val isWrapped: Boolean)

    private fun IntrinsicMeasureScope.split(total: Int, start: Int, actions: Int, text: IntrinsicMeasurable): Space {
        val gapPx = gap.roundToPx()
        val textStart = if (start > 0) start + gapPx else 0
        if (total == Constraints.Infinity) return Space(textStart = textStart, textWidth = total, isWrapped = false)
        val full = (total - textStart).coerceAtLeast(minimumValue = 0)
        val beside = if (actions > 0) (full - actions - gapPx).coerceAtLeast(minimumValue = 0) else full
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
        return if (space.isWrapped) line + gap.roundToPx() + actionsHeight else maxOf(a = line, b = actionsHeight)
    }

    private fun IntrinsicMeasurable?.widthWithin(width: Int): Int =
        if (this == null) 0 else maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(width)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val natural = measurables.map { nodes -> nodes.singleOrNull().widthWithin(Constraints.Infinity) }
        val widths = natural.filter { it > 0 }
        return layoutSize(total = widths.sumOf { it.toLong() } + gap.roundToPx() * (widths.size - 1).coerceAtLeast(0))
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val (start, text, actions) = measurables.map { it.singleOrNull()?.minIntrinsicWidth(Constraints.Infinity) ?: 0 }
        return maxOf(a = if (start > 0) start + gap.roundToPx() + text else text, b = actions)
    }
}
