@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.ceil
import kotlin.math.sqrt

private const val HALF = 0.5f
private const val TWO = 2f
private const val MINIMUM_POLYGON_VERTICES = 3

// cos(45 deg) = sqrt(2) / 2, half a unit square's diagonal.
private val HALF_DIAGONAL = sqrt(HALF)
private val SQRT_TWO = sqrt(TWO)

// Pads an outlined control by at least minimumPadding and enough room for its focus ring and corners, clamping fixed
// corner sizes to the control's bounded size during layout so large fixed corners cannot crush compact controls.
@Composable
internal fun Modifier.ringClearancePadding(minimumPadding: Dp, shape: CornerBasedShape, outlineWidth: Dp): Modifier =
    this then RingClearancePaddingElement(
        minimumPadding = minimumPadding,
        shape = shape,
        borders = RisoTheme.borders,
        outlineWidth = outlineWidth,
    )

private data class RingClearancePaddingElement(
    val minimumPadding: Dp,
    val shape: CornerBasedShape,
    val borders: RisoBorders,
    val outlineWidth: Dp,
) : ModifierNodeElement<RingClearancePaddingNode>() {
    override fun create(): RingClearancePaddingNode = RingClearancePaddingNode(this)

    override fun update(node: RingClearancePaddingNode) {
        node.config = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "ringClearancePadding"
        properties["minimumPadding"] = minimumPadding
        properties["shape"] = shape
        properties["borders"] = borders
        properties["outlineWidth"] = outlineWidth
    }
}

private class RingClearancePaddingNode(initial: RingClearancePaddingElement) :
    Modifier.Node(),
    LayoutModifierNode {
    // Measurement reads this as state, so theme or border changes re-measure the control.
    var config by mutableStateOf(initial)

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val maxBound = minOf(a = constraints.maxWidth, b = constraints.maxHeight)
            .takeIf { bound -> bound != Constraints.Infinity }
            ?.toFloat()
        val fixedSize = if (constraints.hasFixedWidth && constraints.hasFixedHeight) {
            Size(width = constraints.maxWidth.toFloat(), height = constraints.maxHeight.toFloat())
        } else {
            null
        }
        val pad = paddingPx(maxBoundPx = maxBound, fixedSize = fixedSize)
        val totalPad = (pad.toLong() * 2L).coerceAtMost(maximumValue = Int.MAX_VALUE.toLong()).toInt()
        val child = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth - totalPad).coerceAtLeast(minimumValue = 0),
                maxWidth = if (constraints.hasBoundedWidth) {
                    (constraints.maxWidth - totalPad).coerceAtLeast(minimumValue = 0)
                } else {
                    Constraints.Infinity
                },
                minHeight = (constraints.minHeight - totalPad).coerceAtLeast(minimumValue = 0),
                maxHeight = if (constraints.hasBoundedHeight) {
                    (constraints.maxHeight - totalPad).coerceAtLeast(minimumValue = 0)
                } else {
                    Constraints.Infinity
                },
            ),
        )
        val width = constraints.constrainWidth(layoutSize(total = child.width.toLong() + totalPad))
        val height = constraints.constrainHeight(layoutSize(total = child.height.toLong() + totalPad))
        return layout(width = width, height = height) {
            child.placeRelative(x = pad, y = pad)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicWidth(height = height) { childHeight -> measurable.minIntrinsicWidth(childHeight) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicWidth(height = height) { childHeight -> measurable.maxIntrinsicWidth(childHeight) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicHeight(width = width) { childWidth -> measurable.minIntrinsicHeight(childWidth) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicHeight(width = width) { childWidth -> measurable.maxIntrinsicHeight(childWidth) }

    private fun IntrinsicMeasureScope.intrinsicWidth(height: Int, measureChild: (Int) -> Int): Int {
        val safeHeight = intrinsicCrossAxis(height)
        val totalPad = intrinsicTotalPad(safeHeight)
        val childHeight = if (safeHeight == Constraints.Infinity) {
            Constraints.Infinity
        } else {
            (safeHeight - totalPad).coerceAtLeast(minimumValue = 0)
        }
        val childWidth = measureChild(childHeight)
        return intrinsicSize(
            total = childWidth.toLong() + totalPad,
            otherAxis = height,
            isUnbounded = childWidth == Constraints.Infinity,
        )
    }

    private fun IntrinsicMeasureScope.intrinsicHeight(width: Int, measureChild: (Int) -> Int): Int {
        val safeWidth = intrinsicCrossAxis(width)
        val totalPad = intrinsicTotalPad(safeWidth)
        val childWidth = if (safeWidth == Constraints.Infinity) {
            Constraints.Infinity
        } else {
            (safeWidth - totalPad).coerceAtLeast(minimumValue = 0)
        }
        val childHeight = measureChild(childWidth)
        return intrinsicSize(
            total = childHeight.toLong() + totalPad,
            otherAxis = width,
            isUnbounded = childHeight == Constraints.Infinity,
        )
    }

    private fun Density.intrinsicTotalPad(crossAxis: Int): Int {
        val maxBound = crossAxis.takeIf { bound -> bound != Constraints.Infinity }?.toFloat()
        val pad = paddingPx(maxBoundPx = maxBound, fixedSize = null)
        return (pad.toLong() * 2L).coerceAtMost(maximumValue = Int.MAX_VALUE.toLong()).toInt()
    }

    private fun Density.paddingPx(maxBoundPx: Float?, fixedSize: Size?): Int {
        val minPad = config.minimumPadding.nonNegativeFinite().roundToPx()
        val clearance = config.borders.ringClearancePx(
            shape = config.shape,
            outlineWidth = config.outlineWidth,
            density = this,
            maxBoundPx = maxBoundPx,
            fixedSize = fixedSize,
        )
        return maxOf(a = minPad, b = clearance)
    }
}

// The padding that keeps the corners of rectangular content clear of the ring inside an outlined shape. Rounded and cut
// shapes shrink concentrically in drawBand; unrecognized CornerBasedShape subclasses fall back to the non-concentric
// diagonal bound. Percentage corners resolve against fixedSize when known, and to zero otherwise.
internal fun RisoBorders.ringClearance(
    shape: CornerBasedShape,
    outlineWidth: Dp,
    density: Density,
    maxBoundPx: Float? = null,
    fixedSize: Size? = null,
): Dp = with(density) {
    ringClearancePx(
        shape = shape,
        outlineWidth = outlineWidth,
        density = density,
        maxBoundPx = maxBoundPx,
        fixedSize = fixedSize,
    ).toDp()
}

internal fun RisoBorders.ringClearancePx(
    shape: CornerBasedShape,
    outlineWidth: Dp,
    density: Density,
    maxBoundPx: Float? = null,
    fixedSize: Size? = null,
): Int = with(density) {
    val shapeSize = fixedSize ?: Size.Zero
    val corner = maxOf(
        a = maxOf(
            a = shape.topStart.resolvedPx(shapeSize = shapeSize, density = density, maxBoundPx = maxBoundPx),
            b = shape.topEnd.resolvedPx(shapeSize = shapeSize, density = density, maxBoundPx = maxBoundPx),
        ),
        b = maxOf(
            a = shape.bottomEnd.resolvedPx(shapeSize = shapeSize, density = density, maxBoundPx = maxBoundPx),
            b = shape.bottomStart.resolvedPx(shapeSize = shapeSize, density = density, maxBoundPx = maxBoundPx),
        ),
    )
    val depth = (outlineRingInset(outlineWidth) + ringDepth()).toPx()
    val halo = haloWidth().toPx()
    val cornerClearance = when (shape) {
        is RoundedCornerShape, is AbsoluteRoundedCornerShape -> corner - (corner - depth) * HALF_DIAGONAL
        is CutCornerShape, is AbsoluteCutCornerShape -> corner * HALF + depth * HALF_DIAGONAL
        else -> corner * HALF + depth + halo * (HALF * HALF_DIAGONAL - HALF)
    }
    ceil(maxOf(a = depth, b = cornerClearance)).toInt().coerceAtLeast(minimumValue = 0)
}

internal fun Dp.nonNegativeFinite(): Dp = if (isSpecified && value.isFinite()) {
    coerceAtLeast(minimumValue = 0.dp)
} else {
    0.dp
}

// Strokes a CutCornerShape or AbsoluteCutCornerShape concentrically inset by offset so the black and white bands meet
// flush along every cut diagonal without gaps or clamping inversions.
internal fun DrawScope.drawCutBand(shape: CornerBasedShape, color: Color, offset: Float, stroke: Stroke) {
    val vertices = concentricCutPolygon(
        shape = shape,
        size = size,
        offset = offset,
        layoutDirection = layoutDirection,
        density = this,
    )
    val start = vertices.firstOrNull()
    if (start == null || vertices.size < MINIMUM_POLYGON_VERTICES) return
    val path = Path().apply {
        moveTo(x = start.x, y = start.y)
        vertices.drop(1).forEach { vertex -> lineTo(x = vertex.x, y = vertex.y) }
        close()
    }
    drawPath(path = path, color = color, style = stroke)
}

private data class HalfPlane(val nx: Float, val ny: Float, val corner: Float, val origin: Float)

// Intersects the inset rectangle [offset, width - offset] x [offset, height - offset] with each active 45-degree
// corner half-plane shifted perpendicularly inward by offset. Matches Compose's clamping before RTL mirroring.
internal fun concentricCutPolygon(
    shape: CornerBasedShape,
    size: Size,
    offset: Float,
    layoutDirection: LayoutDirection,
    density: Density,
): List<Offset> {
    val isBoxDrawable = offset.isFinite() && size.width > offset * TWO && size.height > offset * TWO
    if (!isBoxDrawable) return emptyList()
    val diagonalInset = offset * SQRT_TWO
    val base = listOf(
        Offset(x = offset, y = offset),
        Offset(x = size.width - offset, y = offset),
        Offset(x = size.width - offset, y = size.height - offset),
        Offset(x = offset, y = size.height - offset),
    )
    val clips = cutHalfPlanes(shape = shape, size = size, layoutDirection = layoutDirection, density = density)
    val polygon = clips.fold(initial = base) { current, clip ->
        if (clip.corner > 0f) {
            clipHalfPlane(
                polygon = current,
                nx = clip.nx,
                ny = clip.ny,
                threshold = clip.corner + clip.origin + diagonalInset,
            )
        } else {
            current
        }
    }
    return if (polygon.size >= MINIMUM_POLYGON_VERTICES) polygon else emptyList()
}

private fun cutHalfPlanes(
    shape: CornerBasedShape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): List<HalfPlane> {
    val minDimension = size.minDimension
    val rawTopStart = shape.topStart.resolvedPx(shapeSize = size, density = density, maxBoundPx = null)
    val rawTopEnd = shape.topEnd.resolvedPx(shapeSize = size, density = density, maxBoundPx = null)
    val rawBottomEnd = shape.bottomEnd.resolvedPx(shapeSize = size, density = density, maxBoundPx = null)
    val rawBottomStart = shape.bottomStart.resolvedPx(shapeSize = size, density = density, maxBoundPx = null)
    val startScale = scalePair(first = rawTopStart, second = rawBottomStart, limit = minDimension)
    val endScale = scalePair(first = rawTopEnd, second = rawBottomEnd, limit = minDimension)
    val topStart = rawTopStart * startScale
    val bottomStart = rawBottomStart * startScale
    val topEnd = rawTopEnd * endScale
    val bottomEnd = rawBottomEnd * endScale
    val isFlipped = shape is CutCornerShape && layoutDirection == LayoutDirection.Rtl
    return listOf(
        HalfPlane(nx = 1f, ny = 1f, corner = if (isFlipped) topEnd else topStart, origin = 0f),
        HalfPlane(nx = -1f, ny = 1f, corner = if (isFlipped) topStart else topEnd, origin = -size.width),
        HalfPlane(
            nx = -1f,
            ny = -1f,
            corner = if (isFlipped) bottomStart else bottomEnd,
            origin = -size.width - size.height,
        ),
        HalfPlane(nx = 1f, ny = -1f, corner = if (isFlipped) bottomEnd else bottomStart, origin = -size.height),
    )
}

private fun scalePair(first: Float, second: Float, limit: Float): Float =
    if (first + second > limit) limit / (first + second) else 1f

private fun clipHalfPlane(polygon: List<Offset>, nx: Float, ny: Float, threshold: Float): List<Offset> {
    val size = polygon.size
    if (size == 0) return polygon
    val raw = polygon.indices.flatMap { index ->
        val previous = polygon[(index + size - 1) % size]
        val current = polygon[index]
        val previousDistance = nx * previous.x + ny * previous.y - threshold
        val currentDistance = nx * current.x + ny * current.y - threshold
        val isPreviousInside = previousDistance >= 0f
        val isCurrentInside = currentDistance >= 0f
        val intersection = if (isPreviousInside != isCurrentInside) {
            val fraction = previousDistance / (previousDistance - currentDistance)
            Offset(
                x = previous.x + fraction * (current.x - previous.x),
                y = previous.y + fraction * (current.y - previous.y),
            )
        } else {
            null
        }
        listOfNotNull(intersection, current.takeIf { isCurrentInside })
    }
    val deduplicated = raw.filterIndexed { index, point -> index == 0 || point != raw[index - 1] }
    return if (deduplicated.size > 1 && deduplicated.firstOrNull() == deduplicated.lastOrNull()) {
        deduplicated.dropLast(1)
    } else {
        deduplicated
    }
}

private fun CornerSize.resolvedPx(shapeSize: Size, density: Density, maxBoundPx: Float?): Float {
    val value = toPx(shapeSize = shapeSize, density = density)
    return when {
        value.isNaN() || value <= 0f -> 0f
        maxBoundPx != null -> minOf(a = value, b = (maxBoundPx * HALF).coerceAtLeast(minimumValue = 0f))
        value.isFinite() -> value
        else -> 0f
    }
}
