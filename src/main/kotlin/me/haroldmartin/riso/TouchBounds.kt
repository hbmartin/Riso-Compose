package me.haroldmartin.riso

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.abs

// Edges are mapped through each layout around them, so the same edge can differ by a rounding error.
private const val EDGE_TOLERANCE = 0.5f

// Compose expands touch targets up to minimumTouchTargetSize based on unclipped size, so a short scrollable can receive
// drags that started slightly outside its layout bounds. Where something around it cuts it off, that can only happen if
// what cuts it off is short too, and so has an expanded touch target of its own.
internal fun LayoutCoordinates.touchBoundsOf(child: LayoutCoordinates, minTouchTarget: Size): Rect {
    val visible = localBoundingBoxOf(child)
    if (visible.isEmpty || !minTouchTarget.isSpecified) return visible
    val own = localBoundingBoxOf(child, clipBounds = false)
    val boxes = generateSequence(child) { it.parentCoordinates }
        .takeWhile { it !== this }
        .map { localBoundingBoxOf(it, clipBounds = false) }
        .toList()
    val x = (visible.left..visible.right).expand(
        own = own.left..own.right,
        boxes = boxes.map { it.left..it.right },
        target = minTouchTarget.width,
    )
    val y = (visible.top..visible.bottom).expand(
        own = own.top..own.bottom,
        boxes = boxes.map { it.top..it.bottom },
        target = minTouchTarget.height,
    )
    return Rect(left = x.start, top = y.start, right = x.endInclusive, bottom = y.endInclusive)
}

// Expands the visible part of a scrollable along one axis. The boxes are its own and those around it. Nothing tells
// which of them clip, so any that ends at the same edge may be what cuts the scrollable off there.
private fun ClosedFloatingPointRange<Float>.expand(
    own: ClosedFloatingPointRange<Float>,
    boxes: List<ClosedFloatingPointRange<Float>>,
    target: Float,
): ClosedFloatingPointRange<Float> {
    val atStart = boxes.filter { abs(it.start - start) < EDGE_TOLERANCE }
    val atEnd = boxes.filter { abs(it.endInclusive - endInclusive) < EDGE_TOLERANCE }
    val startPadding = atStart.maxOfOrNull { it.padding(target) } ?: 0f
    val endPadding = atEnd.maxOfOrNull { it.padding(target) } ?: 0f
    val ownPadding = own.padding(target)
    val expandedStart = (start - startPadding).coerceAtLeast(own.start - ownPadding)
    val expandedEnd = (endInclusive + endPadding).coerceAtMost(own.endInclusive + ownPadding)
    return expandedStart..expandedEnd
}

private fun ClosedFloatingPointRange<Float>.padding(target: Float): Float =
    ((target - (endInclusive - start)) / 2f).coerceAtLeast(0f)
