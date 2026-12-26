@file:Suppress("OneTopLevelClassOrObjectPerFile", "MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

// Whether the segments are stacked. Only drawing reads it, so writing it while measuring never causes another layout.
internal class SegmentArrangement {
    var isStacked: Boolean by mutableStateOf(false)
}

// A segment's part of the whole control's outline: only the corners at its outer end are rounded.
internal class SegmentShape(
    private val base: CornerBasedShape,
    private val isFirst: Boolean,
    private val isLast: Boolean,
    private val arrangement: SegmentArrangement,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val isStacked = arrangement.isStacked
        val shape = base.copy(
            topStart = if (isFirst) base.topStart else ZeroCornerSize,
            topEnd = if (if (isStacked) isFirst else isLast) base.topEnd else ZeroCornerSize,
            bottomEnd = if (isLast) base.bottomEnd else ZeroCornerSize,
            bottomStart = if (if (isStacked) isLast else isFirst) base.bottomStart else ZeroCornerSize,
        )
        return shape.createOutline(size = size, layoutDirection = layoutDirection, density = density)
    }
}

// The width a segment needs beside its label, the outline neighbors share, and the style of a selected label.
internal data class SegmentSizes(val chrome: Dp, val outline: Dp, val labelStyle: TextStyle)

// Lays segments side by side at equal widths, or stacked at the full width when one of them needs more. Neighbors
// overlap by the outline's width, so they share a single line.
internal class SegmentMeasurePolicy(
    private val labels: List<String>,
    private val sizes: SegmentSizes,
    private val measurer: TextMeasurer,
    private val arrangement: SegmentArrangement,
) : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val shared = sizes.outline.roundToPx()
        val wanted = wantedWidth(measurables)
        val width = constraints.constrainWidth(rowWidth(segment = wanted, shared = shared))
        val isStacked = !fits(segment = wanted, width = width, shared = shared)
        arrangement.isStacked = isStacked
        return if (isStacked) {
            val segments = measurables.map { it.measure(Constraints.fixedWidth(width)) }
            val tops = segments.runningFold(initial = 0) { top, segment -> top + segment.height - shared }
            val height = (segments.sumOf { it.height - shared } + shared).coerceAtLeast(minimumValue = 0)
            layout(width = width, height = constraints.constrainHeight(height)) {
                segments.zip(tops).forEach { (segment, top) -> segment.placeRelative(x = 0, y = top) }
            }
        } else {
            val starts = segmentStarts(width = width, shared = shared)
            val height = constraints.constrainHeight(
                rowHeight(segments = measurables, starts = starts, shared = shared),
            )
            val segments = measurables.zip(starts.segmentWidths(shared)).map { (segment, size) ->
                segment.measure(Constraints.fixed(width = size, height = height))
            }
            layout(width = width, height = height) {
                segments.zip(starts).forEach { (segment, start) -> segment.placeRelative(x = start, y = 0) }
            }
        }
    }

    // Where each segment starts, and where one more would.
    private fun segmentStarts(width: Int, shared: Int): List<Int> =
        (0..labels.size).map { index -> ((width - shared).toLong() * index / labels.size.coerceAtLeast(1)).toInt() }

    private fun List<Int>.segmentWidths(shared: Int): List<Int> = zipWithNext { start, next -> next - start + shared }

    private fun rowHeight(segments: List<IntrinsicMeasurable>, starts: List<Int>, shared: Int): Int {
        val widths = starts.segmentWidths(shared)
        return segments.zip(widths).maxOfOrNull { (segment, size) -> segment.maxIntrinsicHeight(size) } ?: 0
    }

    private fun fits(segment: Int, width: Int, shared: Int): Boolean =
        labels.isEmpty() || (width - shared) / labels.size + shared >= segment

    private fun rowWidth(segment: Int, shared: Int): Int =
        if (labels.isEmpty()) 0 else layoutSize(total = (segment - shared).toLong() * labels.size + shared)

    // The width the widest segment needs to stay on one line, selected or not. A translated label can be wider than
    // the text it came from, so ask the segment too.
    private fun IntrinsicMeasureScope.wantedWidth(segments: List<IntrinsicMeasurable>): Int {
        val selected = labels.maxOfOrNull { label ->
            measurer.measure(text = label, style = sizes.labelStyle).size.width
        }
        val shown = segments.maxOfOrNull { segment -> segment.maxIntrinsicWidth(Constraints.Infinity) }
        return maxOf(a = (selected ?: 0) + sizes.chrome.roundToPx(), b = shown ?: 0)
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        rowWidth(segment = wantedWidth(measurables), shared = sizes.outline.roundToPx())

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val shared = sizes.outline.roundToPx()
        val wanted = wantedWidth(measurables)
        val total = if (width == Constraints.Infinity) rowWidth(segment = wanted, shared = shared) else width
        return if (fits(segment = wanted, width = total, shared = shared)) {
            rowHeight(
                segments = measurables,
                starts = segmentStarts(width = total, shared = shared),
                shared = shared,
            )
        } else {
            (measurables.sumOf { it.maxIntrinsicHeight(total) - shared } + shared).coerceAtLeast(minimumValue = 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        maxIntrinsicHeight(measurables = measurables, width = width)
}
