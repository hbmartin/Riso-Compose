@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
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
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.offset
import kotlin.math.ceil
import kotlin.math.sqrt
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath

private const val HALF = 0.5f
private const val TWO = 2f
private const val MITER_LIMIT = 4f

// cos(45 deg) = sqrt(2) / 2, half a unit square's diagonal.
private val HALF_DIAGONAL = sqrt(HALF)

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
    var config: RingClearancePaddingElement = initial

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
        val child = measurable.measure(constraints.offset(horizontal = -totalPad, vertical = -totalPad))
        val width = constraints.constrainWidth(layoutSize(total = child.width.toLong() + totalPad))
        val height = constraints.constrainHeight(layoutSize(total = child.height.toLong() + totalPad))
        return layout(width = width, height = height) {
            child.placeRelative(x = pad, y = pad)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicAxis(crossAxis = height) { childHeight -> measurable.minIntrinsicWidth(childHeight) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicAxis(crossAxis = height) { childHeight -> measurable.maxIntrinsicWidth(childHeight) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicAxis(crossAxis = width) { childWidth -> measurable.minIntrinsicHeight(childWidth) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicAxis(crossAxis = width) { childWidth -> measurable.maxIntrinsicHeight(childWidth) }

    private fun IntrinsicMeasureScope.intrinsicAxis(crossAxis: Int, measureChild: (Int) -> Int): Int {
        val safeCrossAxis = intrinsicCrossAxis(crossAxis)
        val totalPad = intrinsicTotalPad(safeCrossAxis)
        val childCrossAxis = if (safeCrossAxis == Constraints.Infinity) {
            Constraints.Infinity
        } else {
            (safeCrossAxis - totalPad).coerceAtLeast(minimumValue = 0)
        }
        val childSize = measureChild(childCrossAxis)
        return intrinsicSize(
            total = childSize.toLong() + totalPad,
            otherAxis = crossAxis,
            isUnbounded = childSize == Constraints.Infinity,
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
// shapes shrink concentrically; unrecognized CornerBasedShape subclasses keep the conservative diagonal bound.
// Percentage corners resolve against fixedSize when known, and to zero otherwise.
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

internal fun CacheDrawScope.buildStrokedBand(full: Outline, shape: Shape, offset: Float, width: Float): StrokedBand? {
    val bandSize = Size(width = size.width - offset * TWO, height = size.height - offset * TWO)
    if (bandSize.minDimension <= 0f) return null
    val stroke = Stroke(width = width)
    return when (full) {
        is Outline.Rectangle -> StrokedBand(
            outline = Outline.Rectangle(Rect(offset = Offset(x = offset, y = offset), size = bandSize)),
            offset = 0f,
            stroke = stroke,
        )

        is Outline.Rounded -> full.roundRect.shrink(offset)
            .takeIf { shrunk -> shrunk.width > 0f && shrunk.height > 0f }
            ?.let { shrunk -> StrokedBand(outline = Outline.Rounded(shrunk), offset = 0f, stroke = stroke) }

        is Outline.Generic -> StrokedBand(
            outline = shape.createOutline(size = bandSize, layoutDirection = layoutDirection, density = this),
            offset = offset,
            stroke = stroke,
        )
    }
}

// Builds concentric inner bands for any Outline.Generic shape via Skia stroke expansion and boolean ops. The white
// band tucks halfway under the opaque black band so anti-aliased diagonals never bleed the surface through the seam.
internal fun buildGenericRingBands(full: Path, inset: Float, ring: Float, halo: Float): CachedFocusRing.Filled? {
    val blackRaw = full.toMiterStrokePath(width = (inset + ring) * TWO)
    val whiteRaw = full.toMiterStrokePath(width = (inset + ring + halo) * TWO)
    val whiteInnerMask = full.toMiterStrokePath(width = (inset + ring * HALF) * TWO)
    val blackInside = Path()
    val whiteInside = Path()
    val whiteBand = Path()
    val isBuilt = blackInside.op(path1 = full, path2 = blackRaw, operation = PathOperation.Intersect) &&
        whiteInside.op(path1 = full, path2 = whiteRaw, operation = PathOperation.Intersect) &&
        whiteBand.op(path1 = whiteInside, path2 = whiteInnerMask, operation = PathOperation.Difference)
    if (!isBuilt) return null
    val blackBand = if (inset > 0f) {
        val insetMask = full.toMiterStrokePath(width = inset * TWO)
        Path().takeIf { result ->
            result.op(path1 = blackInside, path2 = insetMask, operation = PathOperation.Difference)
        }
    } else {
        blackInside
    }
    return blackBand?.let { band -> CachedFocusRing.Filled(whiteBand = whiteBand, blackBand = band) }
}

private fun Path.toMiterStrokePath(width: Float): Path {
    val paint = AndroidPaint().apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = width
        strokeJoin = AndroidPaint.Join.MITER
        strokeMiter = MITER_LIMIT
    }
    val destination = AndroidPath()
    paint.getFillPath(asAndroidPath(), destination)
    return destination.asComposePath().apply { fillType = PathFillType.NonZero }
}

internal fun RoundRect.shrink(by: Float): RoundRect = RoundRect(
    left = left + by,
    top = top + by,
    right = right - by,
    bottom = bottom - by,
    topLeftCornerRadius = CornerRadius(
        x = (topLeftCornerRadius.x - by).coerceAtLeast(0f),
        y = (topLeftCornerRadius.y - by).coerceAtLeast(0f),
    ),
    topRightCornerRadius = CornerRadius(
        x = (topRightCornerRadius.x - by).coerceAtLeast(0f),
        y = (topRightCornerRadius.y - by).coerceAtLeast(0f),
    ),
    bottomRightCornerRadius = CornerRadius(
        x = (bottomRightCornerRadius.x - by).coerceAtLeast(0f),
        y = (bottomRightCornerRadius.y - by).coerceAtLeast(0f),
    ),
    bottomLeftCornerRadius = CornerRadius(
        x = (bottomLeftCornerRadius.x - by).coerceAtLeast(0f),
        y = (bottomLeftCornerRadius.y - by).coerceAtLeast(0f),
    ),
)

private fun CornerSize.resolvedPx(shapeSize: Size, density: Density, maxBoundPx: Float?): Float {
    val value = toPx(shapeSize = shapeSize, density = density)
    return when {
        value.isNaN() || value <= 0f -> 0f
        maxBoundPx != null -> minOf(a = value, b = (maxBoundPx * HALF).coerceAtLeast(minimumValue = 0f))
        value.isFinite() -> value
        else -> 0f
    }
}
