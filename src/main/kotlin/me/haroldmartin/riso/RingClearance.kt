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
import androidx.compose.ui.geometry.CornerRadius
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
private const val CLAMP_EPSILON = 1e-3f

// The most of a control's smaller dimension that one oversized corner can pad on each side, leaving a quarter of it.
private const val MAX_CORNER_SHARE = 0.375f

// Stands in for an infinite corner, small enough that two of them still add up to a finite size.
private const val MAX_CORNER_PX = Float.MAX_VALUE / 4f

// cos(45 deg) = sqrt(2) / 2, half a unit square's diagonal.
private val HALF_DIAGONAL = sqrt(HALF)

// Pads an outlined control by at least minimumPadding and enough room for its focus ring and corners, clamping fixed
// corner sizes to the control's bounded size during layout so large fixed corners cannot crush compact controls. The
// sides clear the largest corners the constraints allow, because they set the content's width before its height is
// known. The top and bottom clear the corners of the size the control ends up with.
//
// Percentage corners take effect only at a fixed size, unless percentageHeight gives the height a control usually wraps
// to. They then widen the sides by what they need at that height, or at a smaller one the control is held to, when it's
// measured and in its intrinsic sizes alike. They never add to the top and bottom, which would take height from the
// content of a control held to that height.
//
// With contentWidths, the sides of a narrow control give up their clearance, down to minimumPadding, to leave its
// content the widest of them. The ring can then overlap the content's edge. When that doesn't even leave the narrowest,
// the content has to hide a part of itself, so the sides keep their clearance.
@Composable
internal fun Modifier.ringClearancePadding(
    minimumPadding: Dp,
    shape: CornerBasedShape,
    outlineWidth: Dp,
    percentageHeight: Dp? = null,
    contentWidths: ClosedRange<Dp>? = null,
): Modifier = this then RingClearancePaddingElement(
    minimumPadding = minimumPadding,
    shape = shape,
    borders = RisoTheme.borders,
    outlineWidth = outlineWidth,
    percentageHeight = percentageHeight,
    contentWidths = contentWidths,
)

private data class RingClearancePaddingElement(
    val minimumPadding: Dp,
    val shape: CornerBasedShape,
    val borders: RisoBorders,
    val outlineWidth: Dp,
    val percentageHeight: Dp?,
    val contentWidths: ClosedRange<Dp>?,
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
        properties["percentageHeight"] = percentageHeight
        properties["contentWidths"] = contentWidths
    }
}

private class RingClearancePaddingNode(initial: RingClearancePaddingElement) :
    Modifier.Node(),
    LayoutModifierNode {
    var config: RingClearancePaddingElement = initial

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val isFixed = constraints.hasFixedWidth && constraints.hasFixedHeight
        val fixedSize = if (isFixed && config.percentageHeight == null) {
            Size(width = constraints.maxWidth.toFloat(), height = constraints.maxHeight.toFloat())
        } else {
            null
        }

        fun paddingWithin(width: Int, height: Int): Int = paddingPx(
            maxBoundPx = minOf(a = width, b = height).takeIf { bound -> bound != Constraints.Infinity }?.toFloat(),
            fixedSize = fixedSize,
        )

        val tallest = paddingWithin(width = constraints.maxWidth, height = constraints.maxHeight)
        val shortest = minOf(
            a = paddingWithin(width = constraints.maxWidth, height = constraints.minHeight),
            b = tallest,
        )
        val maxBound = minOf(a = constraints.maxWidth, b = constraints.maxHeight)
        val sides = maxOf(a = tallest, b = percentageSidesPx(maxBoundPx = maxBound.toFloat()))
            .leavingContentWidth(maxWidth = constraints.maxWidth, density = this)
        val inner = constraints.offset(horizontal = -bothSides(sides), vertical = -bothSides(tallest))
        val child = measurable.measure(
            inner.copy(
                minHeight = (constraints.minHeight - bothSides(shortest))
                    .coerceIn(minimumValue = 0, maximumValue = inner.maxHeight),
            ),
        )
        val width = constraints.constrainWidth(layoutSize(total = child.width.toLong() + bothSides(sides)))

        fun heightWith(padding: Int): Int =
            constraints.constrainHeight(layoutSize(total = child.height.toLong() + bothSides(padding)))

        val top = shortest.raisedToFit(limit = tallest) { padding ->
            paddingWithin(width = width, height = heightWith(padding))
        }
        return layout(width = width, height = heightWith(top)) {
            child.placeRelative(x = sides, y = top)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicAxis(crossAxis = height, isWidth = true) { childHeight -> measurable.minIntrinsicWidth(childHeight) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        intrinsicAxis(crossAxis = height, isWidth = true) { childHeight -> measurable.maxIntrinsicWidth(childHeight) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicAxis(crossAxis = width, isWidth = false) { childWidth -> measurable.minIntrinsicHeight(childWidth) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        intrinsicAxis(crossAxis = width, isWidth = false) { childWidth -> measurable.maxIntrinsicHeight(childWidth) }

    // A parent can go on to fix the control at the size this reports, or at a larger one, and percentage corners then
    // take effect. So the child is asked for its size beside the most padding the cross axis allows, and the total
    // includes the padding that a control fixed at that total gets.
    private fun IntrinsicMeasureScope.intrinsicAxis(
        crossAxis: Int,
        isWidth: Boolean,
        measureChild: (Int) -> Int,
    ): Int {
        val safeCrossAxis = intrinsicCrossAxis(crossAxis)
        val isCrossAxisBounded = safeCrossAxis != Constraints.Infinity
        val cross = if (isCrossAxisBounded) safeCrossAxis.toFloat() else Float.POSITIVE_INFINITY
        val percentageSides = percentageSidesPx(maxBoundPx = cross)
        val (minimumMain, minimumCross) = if (isWidth) percentageSides to 0 else 0 to percentageSides
        val maxWidth = if (isWidth) Constraints.Infinity else safeCrossAxis

        fun paddingAt(main: Float): Int {
            val size = if (isWidth) Size(width = main, height = cross) else Size(width = cross, height = main)
            return paddingPx(
                maxBoundPx = size.minDimension,
                fixedSize = size.takeIf { config.percentageHeight == null },
            )
        }

        val largest = if (isCrossAxisBounded) paddingAt(main = Float.POSITIVE_INFINITY) else Constraints.Infinity
        val childCrossAxis = if (isCrossAxisBounded) {
            val crossPadding = maxOf(a = largest, b = minimumCross)
                .leavingContentWidth(maxWidth = maxWidth, density = this)
            (safeCrossAxis - bothSides(crossPadding)).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val childSize = measureChild(childCrossAxis)
        val isUnbounded = childSize == Constraints.Infinity
        val padding = if (isUnbounded) {
            0
        } else {
            minOf(a = paddingAt(main = 0f), b = largest).raisedToFit(limit = largest) { padding ->
                paddingAt(main = childSize.toFloat() + bothSides(padding))
            }
        }
        return intrinsicSize(
            total = childSize.toLong() + bothSides(maxOf(a = padding, b = minimumMain)),
            otherAxis = crossAxis,
            isUnbounded = isUnbounded,
        )
    }

    // Padding makes the control larger, and a larger control can have larger corners that need more padding. Raises the
    // padding until it's enough for the size it results in. This ends because each extra pixel of padding on both sides
    // calls for less than one more: a bounded clearance grows by at most 2 * MAX_CORNER_SHARE.
    private tailrec fun Int.raisedToFit(limit: Int, needed: (Int) -> Int): Int {
        val next = minOf(a = needed(this), b = limit)
        return if (next <= this) this else next.raisedToFit(limit = limit, needed = needed)
    }

    private fun bothSides(padding: Int): Int =
        (padding.toLong() * 2L).coerceAtMost(maximumValue = Int.MAX_VALUE.toLong()).toInt()

    private fun Int.leavingContentWidth(maxWidth: Int, density: Density): Int {
        val widths = config.contentWidths ?: return this
        val (narrowest, widest) = with(density) { widths.start.roundToPx() to widths.endInclusive.roundToPx() }
        val minPad = with(density) { config.minimumPadding.nonNegativeFinite().roundToPx() }
        val isTooNarrow = maxWidth - bothSides(minPad) < narrowest
        return if (isTooNarrow) this else minOf(a = this, b = maxOf(a = (maxWidth - widest) / 2, b = minPad))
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

    private fun Density.percentageSidesPx(maxBoundPx: Float): Int = config.percentageHeight?.let { height ->
        val bound = minOf(a = maxBoundPx, b = height.nonNegativeFinite().toPx())
        paddingPx(maxBoundPx = bound, fixedSize = Size(width = bound, height = bound))
    } ?: 0
}

// The padding that keeps the corners of rectangular content clear of the ring inside an outlined shape. Rounded and cut
// shapes shrink concentrically; unrecognized CornerBasedShape subclasses keep the conservative diagonal bound.
// Percentage corners resolve against fixedSize when known, and to zero otherwise. Corners shrink to fit maxBoundPx the
// way Compose shrinks them. A lone corner can stay larger than half the bound, and clearing one that large evenly on
// all sides can leave too little content, so it pads at most MAX_CORNER_SHARE and the ring can overlap that corner.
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
    val finiteBound = maxBoundPx?.takeIf { value -> value != Float.POSITIVE_INFINITY }
    val bound = when {
        finiteBound == null -> null
        finiteBound > 0f -> finiteBound
        else -> 0f
    }
    val shapeSize = fixedSize ?: Size.Zero
    val isBounded = bound != null

    fun resolve(corner: CornerSize): Float =
        corner.resolvedPx(shapeSize = shapeSize, density = density, isBounded = isBounded)

    val corner = maxOf(
        a = largerCornerPx(first = resolve(shape.topStart), second = resolve(shape.bottomStart), limit = bound),
        b = largerCornerPx(first = resolve(shape.topEnd), second = resolve(shape.bottomEnd), limit = bound),
    )
    val depth = (outlineRingInset(outlineWidth) + ringDepth()).toPx()
    val halo = haloWidth().toPx()

    fun clearanceOf(corner: Float): Float = when (shape) {
        is RoundedCornerShape, is AbsoluteRoundedCornerShape -> corner - (corner - depth) * HALF_DIAGONAL
        is CutCornerShape, is AbsoluteCutCornerShape -> corner * HALF + depth * HALF_DIAGONAL
        else -> corner * HALF + depth + halo * (HALF * HALF_DIAGONAL - HALF)
    }

    val cornerClearance = if (bound == null || corner <= bound * HALF) {
        clearanceOf(corner)
    } else {
        clearanceOf(corner).coerceAtMost(
            maximumValue = maxOf(a = clearanceOf(bound * HALF), b = bound * MAX_CORNER_SHARE),
        )
    }
    ceil(maxOf(a = depth, b = cornerClearance)).toInt().coerceAtLeast(minimumValue = 0)
}

internal fun Dp.nonNegativeFinite(): Dp = if (isSpecified && value.isFinite()) {
    coerceAtLeast(minimumValue = 0.dp)
} else {
    0.dp
}

// Returns a Path to expand concentrically when stroked shrinking cannot preserve concentric bands: Outline.Generic
// always uses path ops, and an Outline.Rounded whose shrunk corner radii would exceed the shrunk box (such as a lone
// full-height rounded corner) avoids Skia's RoundRect radius clamping by using the same path ops.
internal fun Outline.concentricRingPath(whiteOffset: Float): Path? = when (this) {
    is Outline.Generic -> {
        path
    }

    is Outline.Rounded -> {
        val shrunk = roundRect.shrink(whiteOffset)
        val maxHorizontal = maxOf(
            a = shrunk.topLeftCornerRadius.x + shrunk.topRightCornerRadius.x,
            b = shrunk.bottomLeftCornerRadius.x + shrunk.bottomRightCornerRadius.x,
        )
        val maxVertical = maxOf(
            a = shrunk.topLeftCornerRadius.y + shrunk.bottomLeftCornerRadius.y,
            b = shrunk.topRightCornerRadius.y + shrunk.bottomRightCornerRadius.y,
        )
        val isClamped = maxHorizontal > shrunk.width + CLAMP_EPSILON || maxVertical > shrunk.height + CLAMP_EPSILON
        if (shrunk.width > 0f && shrunk.height > 0f && isClamped) {
            Path().apply { addRoundRect(roundRect) }
        } else {
            null
        }
    }

    is Outline.Rectangle -> {
        null
    }
}

internal fun FocusRingSpec.buildStrokedBand(full: Outline, shape: Shape, offset: Float, width: Float): StrokedBand? {
    val stroke = Stroke(width = width)
    return when (full) {
        is Outline.Rectangle -> full.rect.deflate(offset)
            .takeIf { shrunk -> shrunk.width > 0f && shrunk.height > 0f }
            ?.let { shrunk -> StrokedBand(outline = Outline.Rectangle(shrunk), offset = 0f, stroke = stroke) }

        is Outline.Rounded -> full.roundRect.shrink(offset)
            .takeIf { shrunk -> shrunk.width > 0f && shrunk.height > 0f }
            ?.let { shrunk -> StrokedBand(outline = Outline.Rounded(shrunk), offset = 0f, stroke = stroke) }

        is Outline.Generic -> Size(width = size.width - offset * TWO, height = size.height - offset * TWO)
            .takeIf { bandSize -> bandSize.minDimension > 0f }
            ?.let { bandSize ->
                StrokedBand(
                    outline = shape.createOutline(
                        size = bandSize,
                        layoutDirection = layoutDirection,
                        density = density,
                    ),
                    offset = offset,
                    stroke = stroke,
                )
            }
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

internal fun RoundRect.shrink(by: Float): RoundRect {
    fun radius(value: Float): Float = if (value.isFinite()) (value - by).coerceAtLeast(0f) else 0f

    return RoundRect(
        left = left + by,
        top = top + by,
        right = right - by,
        bottom = bottom - by,
        topLeftCornerRadius = CornerRadius(x = radius(topLeftCornerRadius.x), y = radius(topLeftCornerRadius.y)),
        topRightCornerRadius = CornerRadius(x = radius(topRightCornerRadius.x), y = radius(topRightCornerRadius.y)),
        bottomRightCornerRadius = CornerRadius(
            x = radius(bottomRightCornerRadius.x),
            y = radius(bottomRightCornerRadius.y),
        ),
        bottomLeftCornerRadius = CornerRadius(
            x = radius(bottomLeftCornerRadius.x),
            y = radius(bottomLeftCornerRadius.y),
        ),
    )
}

// The larger of the two corners on the start or the end side. Compose scales both down together, and only when they add
// up to more than the control's smaller dimension.
private fun largerCornerPx(first: Float, second: Float, limit: Float?): Float {
    val larger = maxOf(a = first, b = second)
    val total = first + second
    val safeLimit = limit?.coerceAtLeast(minimumValue = 0f)
    return if (safeLimit == null || total <= safeLimit) larger else safeLimit * (larger / total)
}

private fun CornerSize.resolvedPx(shapeSize: Size, density: Density, isBounded: Boolean): Float {
    val value = toPx(shapeSize = shapeSize, density = density)
    return when {
        value.isNaN() || value <= 0f -> 0f
        value.isFinite() || isBounded -> value.coerceAtMost(maximumValue = MAX_CORNER_PX)
        else -> 0f
    }
}
