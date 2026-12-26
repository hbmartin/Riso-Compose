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
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.offset
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

private const val HALF = 0.5f
private const val TWO = 2f
private const val TWO_LINES = 2

// The most of a control's smaller dimension that one oversized corner can pad on each side, leaving a quarter of it.
private const val MAX_CORNER_SHARE = 0.375f

// Stands in for an infinite corner, small enough that two of them still add up to a finite size.
private const val MAX_CORNER_PX = Float.MAX_VALUE / 4f

// cos(45 deg) = sqrt(2) / 2, half a unit square's diagonal, and sqrt(2) = 1 / cos(45 deg).
private val HALF_DIAGONAL = sqrt(HALF)
private val SQRT_TWO = sqrt(TWO)

// A circular glyph of diameter d clears a 45-degree cut like a rectangle of height d * (sqrt(2) - 1).
private val CIRCULAR_GLYPH_HEIGHT_FACTOR = SQRT_TWO - 1f

// The least height a control takes, the heights of one line of text and of two, what each further line adds to them,
// and the fixed slot width of an optional circular glyph (which stays glyphDiameter wide even when height-constrained
// and draws its circle centered inside that slot). The glyph sits at the control's end, and with hasStartGlyph there is
// one at the start too. maxLines is the most lines of text the control can show at a time.
internal data class PercentageSideClearance(
    val minimumHeight: Dp,
    val lineHeight: Dp,
    val twoLineHeight: Dp = lineHeight * 2,
    val addedLineHeight: Dp = twoLineHeight - lineHeight,
    val glyphDiameter: Dp = 0.dp,
    val hasStartGlyph: Boolean = false,
    val hasEndGlyph: Boolean = glyphDiameter > 0.dp,
    val maxLines: Int = Int.MAX_VALUE,
)

// The widths a narrow control leaves its content. It leaves up to wanted, or up to reduced when it can't leave required
// and the content hides a part of itself.
internal data class ContentWidths(val required: Dp, val wanted: Dp, val reduced: Dp)

// Pads an outlined control by at least minimumPadding and enough room for its focus ring and corners, clamping fixed
// corner sizes to the control's bounded size during layout so large fixed corners cannot crush compact controls. The
// sides clear the largest corners the constraints allow, because they set the content's width before its height is
// known. The top and bottom clear the corners of the size the control ends up with.
//
// Percentage corners take effect only at a fixed size, unless percentageSides gives the heights a control usually wraps
// to. They then widen the sides by what clears the ring at the vertical inset the content gets there (or at a smaller
// height the control is held to), capped to leave room on narrow widths, in measuring and intrinsic sizes alike. They
// never add to the top and bottom, which would take height from the content of a control held to that height.
//
// With contentWidths, the sides of a narrow control give up their clearance, down to at least minimumPadding and the
// outline width, to leave its content those widths. The ring (and on steep corners, the clip) can then overlap the
// content's edge. The intrinsic width of a control with clearance to give up is wide enough to keep it.
@Composable
internal fun Modifier.ringClearancePadding(
    minimumPadding: Dp,
    shape: CornerBasedShape,
    outlineWidth: Dp,
    percentageSides: PercentageSideClearance? = null,
    contentWidths: ContentWidths? = null,
): Modifier = this then RingClearancePaddingElement(
    minimumPadding = minimumPadding,
    shape = shape,
    borders = RisoTheme.borders,
    outlineWidth = outlineWidth,
    percentageSides = percentageSides,
    contentWidths = contentWidths,
)

private data class RingClearancePaddingElement(
    val minimumPadding: Dp,
    val shape: CornerBasedShape,
    val borders: RisoBorders,
    val outlineWidth: Dp,
    val percentageSides: PercentageSideClearance?,
    val contentWidths: ContentWidths?,
) : ModifierNodeElement<RingClearancePaddingNode>() {
    // The least the sides of a narrow control pad, so its content never draws on the outline.
    val leastSides: Dp get() = max(a = minimumPadding.nonNegativeFinite(), b = outlineWidth.nonNegativeFinite())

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
        properties["percentageSides"] = percentageSides
        properties["contentWidths"] = contentWidths
    }
}

private class RingClearancePaddingNode(initial: RingClearancePaddingElement) :
    Modifier.Node(),
    LayoutModifierNode {
    var config: RingClearancePaddingElement = initial

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val isFixed = constraints.hasFixedWidth && constraints.hasFixedHeight
        val fixedSize = if (isFixed && config.percentageSides == null) {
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
        val sides = leavingContentWidth(
            sides = maxOf(
                a = tallest,
                b = percentageSides(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight).padding,
            ),
            maxWidth = constraints.maxWidth,
        )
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
        val (maxWidth, maxHeight) = if (isWidth) {
            Constraints.Infinity to safeCrossAxis
        } else {
            safeCrossAxis to Constraints.Infinity
        }
        val percentageSides = percentageSides(maxWidth = maxWidth, maxHeight = maxHeight)
        val (minimumMain, minimumCross) = if (isWidth) percentageSides.padding to 0 else 0 to percentageSides.padding

        fun paddingAt(main: Float): Int {
            val size = if (isWidth) Size(width = main, height = cross) else Size(width = cross, height = main)
            return paddingPx(
                maxBoundPx = size.minDimension,
                fixedSize = size.takeIf { config.percentageSides == null },
            )
        }

        val largest = if (isCrossAxisBounded) paddingAt(main = Float.POSITIVE_INFINITY) else Constraints.Infinity
        val childCrossAxis = if (isCrossAxisBounded) {
            val crossPadding = leavingContentWidth(sides = maxOf(a = largest, b = minimumCross), maxWidth = maxWidth)
            (safeCrossAxis - bothSides(crossPadding)).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val childSize = measureChild(childCrossAxis)
        val isUnbounded = childSize == Constraints.Infinity

        fun totalWith(content: Int): Long {
            val padding = minOf(a = paddingAt(main = 0f), b = largest).raisedToFit(limit = largest) { padding ->
                paddingAt(main = content.toFloat() + bothSides(padding))
            }
            return content.toLong() + bothSides(maxOf(a = padding, b = minimumMain))
        }

        val total = when {
            isUnbounded -> childSize.toLong()

            isWidth -> keepingClearance(
                content = childSize,
                uncappedWidth = percentageSides.uncappedWidth,
                totalWith = ::totalWith,
            )

            else -> totalWith(childSize)
        }
        return intrinsicSize(total = total, otherAxis = crossAxis, isUnbounded = isUnbounded)
    }

    // A control narrower than its wanted content and clearance gives up clearance when it's measured, and percentage
    // clearance is also capped to MAX_CORNER_SHARE of the width, so one with clearance asks for enough to keep it.
    private fun Density.keepingClearance(content: Int, uncappedWidth: Long, totalWith: (Int) -> Long): Long {
        val total = maxOf(a = totalWith(content), b = uncappedWidth)
        val widths = config.contentWidths ?: return total
        val wanted = widths.wanted.nonNegativeFinite().roundToPx()
        val hasClearance = wanted > content && total > content.toLong() + bothSides(config.leastSides.roundToPx())
        return if (hasClearance) maxOf(a = total, b = totalWith(wanted)) else total
    }

    // Padding makes the control larger, and a larger control can have larger corners that need more padding. Raises the
    // padding until it's enough for the size it results in. This ends because each extra pixel of padding on both sides
    // calls for less than one more: a bounded clearance grows by at most 2 * MAX_CORNER_SHARE.
    private tailrec fun Int.raisedToFit(limit: Int, needed: (Int) -> Int): Int {
        val next = minOf(a = needed(this), b = limit)
        return if (next <= this) this else next.raisedToFit(limit = limit, needed = needed)
    }

    private fun Density.leavingContentWidth(sides: Int, maxWidth: Int): Int {
        val widths = config.contentWidths?.takeIf { maxWidth != Constraints.Infinity } ?: return sides
        val leastSides = config.leastSides.roundToPx()
        val isWhole = config.fitsRequiredWidth(density = this, maxWidth = maxWidth)
        val content = (if (isWhole) widths.wanted else widths.reduced).nonNegativeFinite().roundToPx()
        return minOf(a = sides, b = maxOf(a = (maxWidth - content) / 2, b = leastSides))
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

    private fun IntrinsicMeasureScope.percentageSides(maxWidth: Int, maxHeight: Int): PercentageSides {
        val spec = config.percentageSides ?: return PercentageSides(padding = 0, uncappedWidth = 0L)
        val maxBound = minOf(a = maxWidth, b = maxHeight)
        val maxBoundPx = if (maxBound == Constraints.Infinity) Float.POSITIVE_INFINITY else maxBound.toFloat()
        val minimumHeight = spec.minimumHeight.nonNegativeFinite().roundToPx().toFloat()

        fun paddingAt(height: Float): Int = paddingPx(maxBoundPx = height, fixedSize = null)

        val tallest = paddingAt(height = maxBoundPx)
        val content = config.clearanceHeights(
            density = this,
            spec = spec,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            verticalPadding = tallest,
        )

        // The control wraps its content and the padding that clears the ring and any fixed corners above and below it.
        fun boxAround(contentHeight: Float): WrappedBox {
            fun heightWith(padding: Int): Float =
                minOf(a = maxBoundPx, b = maxOf(a = minimumHeight, b = contentHeight + bothSides(padding)))

            val vertical = paddingAt(height = heightWith(padding = 0))
                .raisedToFit(limit = tallest) { padding -> paddingAt(height = heightWith(padding)) }
            return WrappedBox(height = heightWith(padding = vertical), vertical = vertical)
        }

        fun textClearanceIn(box: WrappedBox): Int = config.borders.ringSideClearancePx(
            shape = config.shape,
            outlineWidth = config.outlineWidth,
            density = this,
            heightPx = box.height,
            verticalPaddingPx = maxOf(a = box.vertical.toFloat(), b = (box.height - content.line) * HALF),
        )

        val box = boxAround(contentHeight = content.measured)
        val vertical = box.vertical
        // One line can need less room inside rounded or shallower (< 50%) cut corners in the glyph's taller box than in
        // its own. More lines fit beside the glyph without making the box any taller and reach closer to the corners,
        // so unless the control never shows a second line, keep at least the room one line needs without the glyph.
        val isOneLineBoxCleared = spec.maxLines > 1 && content.measured > content.line && box.height > minimumHeight
        val textClearance = maxOf(
            a = textClearanceIn(box),
            b = if (isOneLineBoxCleared) textClearanceIn(boxAround(contentHeight = content.line)) else 0,
        )
        val clearance = maxOf(
            a = textClearance,
            b = config.glyphClearancePx(
                density = this,
                layoutDirection = layoutDirection,
                box = box,
                content = content,
                spec = spec,
            ),
        )
        val widthCap = if (maxWidth != Constraints.Infinity) {
            (maxWidth * MAX_CORNER_SHARE).toInt()
        } else {
            Int.MAX_VALUE
        }
        val padding = maxOf(a = vertical, b = minOf(a = clearance, b = widthCap))
        val uncappedWidth = if (clearance > vertical) {
            ceil(clearance / MAX_CORNER_SHARE.toDouble()).toLong()
        } else {
            0L
        }
        return PercentageSides(padding = padding, uncappedWidth = uncappedWidth)
    }

    private companion object {
        fun RingClearancePaddingElement.fitsRequiredWidth(density: Density, maxWidth: Int): Boolean = with(density) {
            val widths = contentWidths?.takeIf { maxWidth != Constraints.Infinity } ?: return true
            maxWidth - bothSides(leastSides.roundToPx()) >= widths.required.nonNegativeFinite().roundToPx()
        }

        fun RingClearancePaddingElement.clearanceHeights(
            density: Density,
            spec: PercentageSideClearance,
            maxWidth: Int,
            maxHeight: Int,
            verticalPadding: Int,
        ): ClearanceHeights = with(density) {
            val line = spec.lineHeight.nonNegativeFinite().roundToPx().toFloat()
            if (!fitsRequiredWidth(density = this, maxWidth = maxWidth)) {
                return ClearanceHeights(measured = line, line = line)
            }

            // drawError uses the smaller canvas dimension. The glyph receives the height left after vertical padding.
            val available = if (maxHeight == Constraints.Infinity) {
                Int.MAX_VALUE
            } else {
                (maxHeight - bothSides(verticalPadding)).coerceAtLeast(minimumValue = 0)
            }
            val canvasWidth = spec.glyphDiameter.nonNegativeFinite().roundToPx()
            val diameter = minOf(a = canvasWidth, b = available)
            val measured = maxOf(a = line, b = diameter.toFloat())
            val glyph = if (diameter > 0) {
                CenteredCircle(radius = diameter * HALF, endInset = (canvasWidth - diameter) * HALF)
            } else {
                null
            }
            ClearanceHeights(
                measured = measured,
                line = line,
                twoLines = spec.twoLineHeight.nonNegativeFinite().roundToPx().toFloat(),
                addedLine = spec.addedLineHeight.nonNegativeFinite().roundToPx().toFloat(),
                glyph = glyph,
            )
        }

        // A glyph only comes near the corners at its own side, where height capping adds horizontal endInset inside its
        // slot. Lines of text fit beside a tall glyph without making the box any taller, and they reach toward any cut
        // on a side without a glyph. So unless the control never shows a second line, a cut on that side keeps room for
        // the whole lines (up to maxLines) that are no taller than the glyph's equivalent rectangle is without the
        // endInset, which text doesn't have. Room for part of a line would narrow the text without clearing any more
        // of it. Rounded shapes intentionally check only the corners beside a glyph.
        fun RingClearancePaddingElement.glyphClearancePx(
            density: Density,
            layoutDirection: LayoutDirection,
            box: WrappedBox,
            content: ClearanceHeights,
            spec: PercentageSideClearance,
        ): Int {
            val glyph = content.glyph.takeIf { spec.hasStartGlyph || spec.hasEndGlyph }
            val bound = box.height.takeIf { it.isFinite() && it > 0f }
            if (glyph == null || bound == null) return 0

            fun cornerPx(isEnd: Boolean): Float = sideCornerPx(
                shape = shape,
                layoutDirection = layoutDirection,
                isEnd = isEnd,
                density = density,
                bound = bound,
            )

            val endCorner = cornerPx(isEnd = true)
            val startCorner = cornerPx(isEnd = false)
            return if (shape is RoundedCornerShape || shape is AbsoluteRoundedCornerShape) {
                val corner = maxOf(
                    a = if (spec.hasEndGlyph) endCorner else 0f,
                    b = if (spec.hasStartGlyph) startCorner else 0f,
                )
                roundedGlyphClearancePx(density = density, corner = corner, bound = bound, glyph = glyph)
            } else {
                cutGlyphClearancePx(
                    density = density,
                    endCorner = endCorner,
                    startCorner = startCorner,
                    box = box,
                    content = content,
                    glyph = glyph,
                    spec = spec,
                )
            }
        }

        @Suppress("LongParameterList")
        fun RingClearancePaddingElement.cutGlyphClearancePx(
            density: Density,
            endCorner: Float,
            startCorner: Float,
            box: WrappedBox,
            content: ClearanceHeights,
            glyph: CenteredCircle,
            spec: PercentageSideClearance,
        ): Int {
            val lines = content.linesWithin(limit = glyph.uninsetHeight, maxLines = spec.maxLines)
            val endHeight = if (spec.hasEndGlyph) glyph.equivalentHeight else lines
            val startHeight = if (spec.hasStartGlyph) glyph.equivalentHeight else lines
            return maxOf(
                a = if (endHeight > 0f) {
                    diagonalClearancePx(density = density, corner = endCorner, box = box, height = endHeight)
                } else {
                    0
                },
                b = if (startHeight > 0f) {
                    diagonalClearancePx(density = density, corner = startCorner, box = box, height = startHeight)
                } else {
                    0
                },
            )
        }

        // The height of the most lines of text up to maxLines that are no taller than limit, or zero when that's fewer
        // than two: one line is cleared as text.
        fun ClearanceHeights.linesWithin(limit: Float, maxLines: Int): Float {
            val hasValidTwoLines = maxLines >= TWO_LINES && twoLines > 0f && twoLines >= line
            if (!hasValidTwoLines || limit < twoLines) return 0f
            val further = if (addedLine > 0f) {
                minOf(a = floor((limit - twoLines) / addedLine), b = (maxLines - TWO_LINES).toFloat())
            } else {
                0f
            }
            return twoLines + further * addedLine
        }

        fun RingClearancePaddingElement.roundedGlyphClearancePx(
            density: Density,
            corner: Float,
            bound: Float,
            glyph: CenteredCircle,
        ): Int = with(density) {
            // Rounded corners up to half the height stay clear of a centered circle once it clears the straight ring.
            if (corner <= bound * HALF) {
                0
            } else {
                val depth = (borders.outlineRingInset(outlineWidth) + borders.ringDepth()).toPx()
                val innerRadius = (corner - depth - glyph.radius).coerceAtLeast(minimumValue = 0f)
                val dy = corner - bound * HALF
                val raw = corner - glyph.radius - glyph.endInset -
                    sqrt((innerRadius * innerRadius - dy * dy).coerceAtLeast(minimumValue = 0f))
                val cornerClearance = cappedCornerClearance(
                    corner = corner,
                    bound = bound,
                    raw = raw,
                    halfBound = depth,
                )
                ceil(maxOf(a = depth, b = cornerClearance)).toInt().coerceAtLeast(minimumValue = 0)
            }
        }

        // The side padding that keeps a rectangle of the given height, centered in the box, clear of the ring inside a
        // cut or unrecognized corner.
        fun RingClearancePaddingElement.diagonalClearancePx(
            density: Density,
            corner: Float,
            box: WrappedBox,
            height: Float,
        ): Int = with(density) {
            if (corner <= 0f) return 0
            val bound = box.height
            val depth = (borders.outlineRingInset(outlineWidth) + borders.ringDepth()).toPx()
            val halo = borders.haloWidth().toPx()
            val verticalInset = maxOf(
                a = depth,
                b = maxOf(a = box.vertical.toFloat(), b = (bound - height) * HALF),
            )

            fun clearanceOf(cornerPx: Float): Float = when (shape) {
                is CutCornerShape, is AbsoluteCutCornerShape -> cornerPx + depth * SQRT_TWO - verticalInset
                else -> cornerPx + depth * TWO + halo * (SQRT_TWO - 1f) - verticalInset
            }

            val cornerClearance = cappedCornerClearance(
                corner = corner,
                bound = bound,
                raw = clearanceOf(corner),
                halfBound = clearanceOf(bound * HALF),
            )
            ceil(maxOf(a = depth, b = cornerClearance)).toInt().coerceAtLeast(minimumValue = 0)
        }

        // Resolves the larger corner on the control's start or end side. Absolute shapes don't mirror, so in a
        // right-to-left layout their physical left and right swap roles. Unrecognized subclasses keep all corners.
        fun sideCornerPx(
            shape: CornerBasedShape,
            layoutDirection: LayoutDirection,
            isEnd: Boolean,
            density: Density,
            bound: Float,
        ): Float {
            val shapeSize = Size(width = bound, height = bound)
            return when (shape) {
                is RoundedCornerShape, is CutCornerShape -> sidePairPx(
                    shape = shape,
                    isEndPair = isEnd,
                    shapeSize = shapeSize,
                    density = density,
                    bound = bound,
                )

                is AbsoluteRoundedCornerShape, is AbsoluteCutCornerShape -> sidePairPx(
                    shape = shape,
                    isEndPair = isEnd != (layoutDirection == LayoutDirection.Rtl),
                    shapeSize = shapeSize,
                    density = density,
                    bound = bound,
                )

                else -> maxCornerPx(shape = shape, shapeSize = shapeSize, density = density, bound = bound)
            }
        }

        fun sidePairPx(
            shape: CornerBasedShape,
            isEndPair: Boolean,
            shapeSize: Size,
            density: Density,
            bound: Float,
        ): Float = if (isEndPair) {
            largerCornerPx(
                first = shape.topEnd,
                second = shape.bottomEnd,
                shapeSize = shapeSize,
                density = density,
                limit = bound,
            )
        } else {
            largerCornerPx(
                first = shape.topStart,
                second = shape.bottomStart,
                shapeSize = shapeSize,
                density = density,
                limit = bound,
            )
        }
    }
}

private data class ClearanceHeights(
    val measured: Float,
    val line: Float,
    val twoLines: Float = 0f,
    val addedLine: Float = 0f,
    val glyph: CenteredCircle? = null,
)

private data class WrappedBox(val height: Float, val vertical: Int)

// A circle centered in its slot, endInset from the slot's end. At the slot's end, it clears a 45-degree cut like a
// rectangle of equivalentHeight: each pixel of end inset takes two pixels off the height (one above center and one
// below), and uninsetHeight is the height without any.
private data class CenteredCircle(val radius: Float, val endInset: Float) {
    val equivalentHeight: Float get() = ceil(radius * TWO * CIRCULAR_GLYPH_HEIGHT_FACTOR - endInset * TWO)
    val uninsetHeight: Float get() = ceil(radius * TWO * CIRCULAR_GLYPH_HEIGHT_FACTOR)
}

private data class PercentageSides(val padding: Int, val uncappedWidth: Long)

private fun bothSides(padding: Int): Int =
    (padding.toLong() * 2L).coerceAtMost(maximumValue = Int.MAX_VALUE.toLong()).toInt()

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
    val corner = maxCornerPx(shape = shape, shapeSize = fixedSize ?: Size.Zero, density = density, bound = bound)
    val depth = (outlineRingInset(outlineWidth) + ringDepth()).toPx()
    val halo = haloWidth().toPx()

    fun clearanceOf(corner: Float): Float = when (shape) {
        is RoundedCornerShape, is AbsoluteRoundedCornerShape -> corner - (corner - depth) * HALF_DIAGONAL
        is CutCornerShape, is AbsoluteCutCornerShape -> corner * HALF + depth * HALF_DIAGONAL
        else -> corner * HALF + depth + halo * (HALF * HALF_DIAGONAL - HALF)
    }

    val raw = clearanceOf(corner)
    val halfBound = if (bound != null) clearanceOf(bound * HALF) else raw
    val cornerClearance = cappedCornerClearance(corner = corner, bound = bound, raw = raw, halfBound = halfBound)
    ceil(maxOf(a = depth, b = cornerClearance)).toInt().coerceAtLeast(minimumValue = 0)
}

// The horizontal padding that keeps content clear of the focus ring at verticalPaddingPx inside a control of heightPx,
// used when percentage corners widen only the sides without raising the top and bottom padding.
internal fun RisoBorders.ringSideClearancePx(
    shape: CornerBasedShape,
    outlineWidth: Dp,
    density: Density,
    heightPx: Float,
    verticalPaddingPx: Float,
): Int = with(density) {
    val bound = heightPx.takeIf { it.isFinite() && it > 0f } ?: 0f
    val corner = maxCornerPx(
        shape = shape,
        shapeSize = Size(width = bound, height = bound),
        density = density,
        bound = bound,
    )
    val depth = (outlineRingInset(outlineWidth) + ringDepth()).toPx()
    val halo = haloWidth().toPx()
    val verticalInset = maxOf(a = verticalPaddingPx.takeIf { it.isFinite() } ?: 0f, b = depth)

    fun clearanceOf(corner: Float): Float = when (shape) {
        is RoundedCornerShape, is AbsoluteRoundedCornerShape -> roundedSideClearance(
            corner = corner,
            depth = depth,
            verticalInset = verticalInset,
        )

        is CutCornerShape, is AbsoluteCutCornerShape -> corner + depth * SQRT_TWO - verticalInset

        else -> corner + depth * TWO + halo * (SQRT_TWO - 1f) - verticalInset
    }

    val cornerClearance = cappedCornerClearance(
        corner = corner,
        bound = bound,
        raw = clearanceOf(corner),
        halfBound = clearanceOf(bound * HALF),
    )
    ceil(maxOf(a = depth, b = cornerClearance)).toInt().coerceAtLeast(minimumValue = 0)
}

internal fun Dp.nonNegativeFinite(): Dp = if (isSpecified && value.isFinite()) {
    coerceAtLeast(minimumValue = 0.dp)
} else {
    0.dp
}

private fun maxCornerPx(shape: CornerBasedShape, shapeSize: Size, density: Density, bound: Float?): Float = maxOf(
    a = largerCornerPx(
        first = shape.topStart,
        second = shape.bottomStart,
        shapeSize = shapeSize,
        density = density,
        limit = bound,
    ),
    b = largerCornerPx(
        first = shape.topEnd,
        second = shape.bottomEnd,
        shapeSize = shapeSize,
        density = density,
        limit = bound,
    ),
)

private fun roundedSideClearance(corner: Float, depth: Float, verticalInset: Float): Float {
    if (corner <= verticalInset) return depth
    val dy = corner - verticalInset
    val innerRadius = corner - depth
    return corner - sqrt((innerRadius * innerRadius - dy * dy).coerceAtLeast(minimumValue = 0f))
}

private fun cappedCornerClearance(corner: Float, bound: Float?, raw: Float, halfBound: Float): Float =
    if (bound == null || corner <= bound * HALF) {
        raw
    } else {
        raw.coerceAtMost(maximumValue = maxOf(a = halfBound, b = bound * MAX_CORNER_SHARE))
    }

// The larger of the two corners on the start or the end side. Compose scales both down together, and only when they add
// up to more than the control's smaller dimension.
private fun largerCornerPx(
    first: CornerSize,
    second: CornerSize,
    shapeSize: Size,
    density: Density,
    limit: Float?,
): Float {
    val isBounded = limit != null
    val firstPx = first.resolvedPx(shapeSize = shapeSize, density = density, isBounded = isBounded)
    val secondPx = second.resolvedPx(shapeSize = shapeSize, density = density, isBounded = isBounded)
    val larger = maxOf(a = firstPx, b = secondPx)
    val total = firstPx + secondPx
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
