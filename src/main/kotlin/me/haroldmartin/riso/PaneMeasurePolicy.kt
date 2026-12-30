package me.haroldmartin.riso

import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.isFinite
import kotlin.math.ceil
import kotlin.math.roundToInt

// The least length two panes can share so that each still gets the length it asks for.
private fun sharedLength(primary: Int, secondary: Int, gap: Int, primaryFraction: Float): Long {
    val forPrimary = ceil(primary / primaryFraction.toDouble())
    val forSecondary = ceil(secondary / (1.0 - primaryFraction))
    val content = minOf(a = maxOf(a = forPrimary, b = forSecondary), b = Constraints.Infinity.toDouble()).toLong()
    return content + gap
}

// A pane is exactly as wide as its share of a width that has a limit. Only panes that share the area are exactly as
// tall as their share too: a single pane is as tall as its content.
private fun paneConstraints(width: Int, height: Int, isHeightExact: Boolean = false): Constraints = Constraints(
    minWidth = if (width == Constraints.Infinity) 0 else width,
    maxWidth = width,
    minHeight = if (isHeightExact) height else 0,
    maxHeight = height,
)

// The size of the panes together, gap included.
private fun blockSize(panes: List<Placeable>, gap: Int, isStacked: Boolean): IntSize {
    val gaps = (panes.size - 1) * gap
    return if (isStacked) {
        IntSize(width = panes.maxOf { it.width }, height = panes.sumOf { it.height } + gaps)
    } else {
        IntSize(width = panes.sumOf { it.width } + gaps, height = panes.maxOf { it.height })
    }
}

/**
 * Sizes and places the panes of [PaneLayout]: the primary pane first, then the secondary pane when both show.
 *
 * The layout fills the area it's given. The panes are at most [maxWidth] wide together and are centered in the
 * layout. Panes side by side share that width and are as tall as the layout. Stacked panes share the layout's height
 * and are each as wide as a single pane. A single pane is only as tall as its content, at the top. A length without a
 * limit can't be shared, so each pane then takes the length it asks for.
 */
internal class PaneMeasurePolicy(
    private val arrangement: PaneArrangement,
    private val primaryFraction: Float,
    private val gap: Dp,
    private val maxWidth: Dp,
) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val primary = measurables.firstOrNull()
            ?: return layout(width = constraints.minWidth, height = constraints.minHeight) {}
        val secondary = measurables.getOrNull(index = 1)
        val contentWidth = minOf(a = constraints.maxWidth, b = widthCap())
        val gapPx = gap.roundToPx().coerceAtLeast(minimumValue = 0)
        val isHeightBounded = constraints.hasBoundedHeight
        val panes = when {
            secondary == null || arrangement == PaneArrangement.Single -> {
                listOf(primary.measure(paneConstraints(width = contentWidth, height = constraints.maxHeight)))
            }

            arrangement == PaneArrangement.SideBySide -> {
                val widths = share(total = contentWidth, gap = gapPx)
                val height = constraints.maxHeight
                listOf(
                    primary.measure(paneConstraints(width = widths.primary, height = height, isHeightBounded)),
                    secondary.measure(paneConstraints(width = widths.secondary, height = height, isHeightBounded)),
                )
            }

            else -> {
                val heights = share(total = constraints.maxHeight, gap = gapPx)
                listOf(
                    primary.measure(paneConstraints(width = contentWidth, height = heights.primary, isHeightBounded)),
                    secondary.measure(
                        paneConstraints(width = contentWidth, height = heights.secondary, isHeightBounded),
                    ),
                )
            }
        }
        return place(panes = panes, gap = gapPx, constraints = constraints)
    }

    private fun IntrinsicMeasureScope.widthCap(): Int =
        if (maxWidth.isFinite) maxWidth.roundToPx().coerceAtLeast(minimumValue = 0) else Constraints.Infinity

    // The secondary pane's share is rounded and the primary pane gets the rest. Equal shares of an odd length then come
    // out as they do for two equal weights in a row: the first one is the shorter. A length without a limit isn't
    // shared: each pane may take all of it.
    private fun share(total: Int, gap: Int): Split {
        if (total == Constraints.Infinity) return Split(primary = total, secondary = total)
        val shared = (total - gap).coerceAtLeast(minimumValue = 0)
        val secondary = (shared * (1f - primaryFraction)).roundToInt().coerceIn(minimumValue = 0, maximumValue = shared)
        return Split(primary = shared - secondary, secondary = secondary)
    }

    private fun MeasureScope.place(panes: List<Placeable>, gap: Int, constraints: Constraints): MeasureResult {
        val isStacked = arrangement == PaneArrangement.Stacked
        val block = blockSize(panes = panes, gap = gap, isStacked = isStacked)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.constrainWidth(block.width)
        val height = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            constraints.constrainHeight(block.height)
        }
        // Half a pixel goes to the left in both layout directions, as it does in a centered row.
        val left = ((width - block.width) / 2f).roundToInt()
        val start = if (layoutDirection == LayoutDirection.Ltr) left else width - block.width - left
        return layout(width = width, height = height) {
            panes.forEachIndexed { index, pane ->
                // The panes before this one, with the gap after each.
                val before = panes.take(index).sumOf { (if (isStacked) it.height else it.width) + gap }
                if (isStacked) {
                    pane.placeRelative(x = start + (block.width - pane.width) / 2, y = before)
                } else {
                    pane.placeRelative(x = start + before, y = 0)
                }
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        intrinsicWidth(panes = measurables, height = height) { minIntrinsicWidth(it) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        intrinsicWidth(panes = measurables, height = height) { maxIntrinsicWidth(it) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        intrinsicHeight(panes = measurables, width = width) { minIntrinsicHeight(it) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        intrinsicHeight(panes = measurables, width = width) { maxIntrinsicHeight(it) }

    private fun IntrinsicMeasureScope.intrinsicWidth(
        panes: List<IntrinsicMeasurable>,
        height: Int,
        widthOf: IntrinsicMeasurable.(Int) -> Int,
    ): Int {
        val primary = panes.firstOrNull() ?: return 0
        val secondary = panes.getOrNull(index = 1)
        val gapPx = gap.roundToPx().coerceAtLeast(minimumValue = 0)
        val total = when {
            secondary == null || arrangement == PaneArrangement.Single -> {
                primary.widthOf(intrinsicCrossAxis(height)).toLong()
            }

            arrangement == PaneArrangement.SideBySide -> {
                sharedLength(
                    primary = primary.widthOf(intrinsicCrossAxis(height)),
                    secondary = secondary.widthOf(intrinsicCrossAxis(height)),
                    gap = gapPx,
                    primaryFraction = primaryFraction,
                )
            }

            else -> {
                val heights = share(total = height, gap = gapPx)
                maxOf(
                    a = primary.widthOf(intrinsicCrossAxis(heights.primary)),
                    b = secondary.widthOf(intrinsicCrossAxis(heights.secondary)),
                ).toLong()
            }
        }
        return intrinsicSize(total = minOf(a = total, b = widthCap().toLong()), otherAxis = height)
    }

    private fun IntrinsicMeasureScope.intrinsicHeight(
        panes: List<IntrinsicMeasurable>,
        width: Int,
        heightOf: IntrinsicMeasurable.(Int) -> Int,
    ): Int {
        val primary = panes.firstOrNull() ?: return 0
        val secondary = panes.getOrNull(index = 1)
        val contentWidth = minOf(a = width, b = widthCap())
        val gapPx = gap.roundToPx().coerceAtLeast(minimumValue = 0)
        val total = when {
            secondary == null || arrangement == PaneArrangement.Single -> {
                primary.heightOf(intrinsicCrossAxis(contentWidth)).toLong()
            }

            arrangement == PaneArrangement.SideBySide -> {
                val widths = share(total = contentWidth, gap = gapPx)
                maxOf(
                    a = primary.heightOf(intrinsicCrossAxis(widths.primary)),
                    b = secondary.heightOf(intrinsicCrossAxis(widths.secondary)),
                ).toLong()
            }

            else -> {
                sharedLength(
                    primary = primary.heightOf(intrinsicCrossAxis(contentWidth)),
                    secondary = secondary.heightOf(intrinsicCrossAxis(contentWidth)),
                    gap = gapPx,
                    primaryFraction = primaryFraction,
                )
            }
        }
        return intrinsicSize(total = total, otherAxis = width)
    }

    // The lengths two panes get of one they share, with the gap between them taken off first.
    private data class Split(val primary: Int, val secondary: Int)
}
