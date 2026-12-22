@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

// Clickable without ripple, since e-ink panels cannot animate feedback. Keyboard and D-pad focus draws a static ring
// inside the bounds, so rectangular clips can't hide it. A control that draws its own outline passes its shape, so
// the ring is inset past that outline. Borderless controls use ringSpace inside the click target.
// Apply this before any clip, so the whole layout bounds stay touchable.
@Composable
internal fun Modifier.risoClickable(
    enabled: Boolean = true,
    role: Role? = null,
    outline: Shape? = null,
    outlineWidth: Dp = RisoTheme.borders.strong,
    onClick: () -> Unit,
): Modifier {
    // A parent can request focus before an interaction collector starts. Observe the target directly.
    var isFocused by remember { mutableStateOf(false) }
    return onFocusChanged { isFocused = it.isFocused }
        .risoFocusRing(outline = outline, outlineWidth = outlineWidth) { isFocused }
        .clickable(
            interactionSource = null,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

internal enum class HorizontalRingSpace {
    Flexible,
    Reserved,
    WrappingText,
}

// Rows reserve both bands. Only the link owns its text and can safely check how tall it would be
// at the narrower width. Measuring a row must never send its caller-supplied content an intrinsic query.
@Composable
internal fun Modifier.ringSpace(
    horizontalSpace: HorizontalRingSpace = HorizontalRingSpace.Flexible,
    verticalPadding: Dp = 0.dp,
): Modifier = this then RingSpaceElement(
    horizontalSpace = horizontalSpace,
    depth = RisoTheme.borders.ringDepth(),
    verticalPadding = verticalPadding,
)

private data class RingSpaceElement(val horizontalSpace: HorizontalRingSpace, val depth: Dp, val verticalPadding: Dp) :
    ModifierNodeElement<RingSpaceNode>() {
    override fun create(): RingSpaceNode = RingSpaceNode(this)

    override fun update(node: RingSpaceNode) {
        node.space = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "ringSpace"
        properties["horizontalSpace"] = horizontalSpace
        properties["depth"] = depth
        properties["verticalPadding"] = verticalPadding
    }
}

private class RingSpaceNode(initial: RingSpaceElement) :
    Modifier.Node(),
    LayoutModifierNode {
    var space: RingSpaceElement = initial

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val horizontal = horizontalInsets()
        val vertical = verticalInsets()
        val insetWidth = (constraints.maxWidth - horizontal).coerceAtLeast(minimumValue = 0)

        fun textFits(): Boolean =
            !constraints.hasBoundedHeight || measurable.minIntrinsicHeight(insetWidth) <= constraints.maxHeight

        val isWidthReserved = constraints.hasBoundedWidth && when (space.horizontalSpace) {
            HorizontalRingSpace.Flexible -> false
            HorizontalRingSpace.Reserved -> true
            HorizontalRingSpace.WrappingText -> textFits()
        }
        val child = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth - horizontal).coerceAtLeast(minimumValue = 0),
                maxWidth = if (isWidthReserved) insetWidth else constraints.maxWidth,
                minHeight = (constraints.minHeight - vertical).coerceAtLeast(minimumValue = 0),
            ),
        )
        // Clamp only to Compose's 24-bit Placeable limit (never to Constraints): a valid child is at most
        // MAX_LAYOUT_DIMENSION, so the node is never smaller than the child and centering never goes negative.
        val width = constraints.constrainWidth(layoutSize(total = child.width.toLong() + horizontal))
        val height = constraints.constrainHeight(layoutSize(total = child.height.toLong() + vertical))
        return layout(width = width, height = height) {
            child.placeRelative(x = (width - child.width) / 2, y = (height - child.height) / 2)
        }
    }

    // The default intrinsics run measure, which can't add the insets to a child that reports Constraints.Infinity.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int {
        val childWidth = measurable.minIntrinsicWidth(intrinsicCrossAxis(height))
        return intrinsicSize(
            total = childWidth.toLong() + horizontalInsets(),
            otherAxis = height,
            isUnbounded = childWidth == Constraints.Infinity,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int {
        val childWidth = measurable.maxIntrinsicWidth(intrinsicCrossAxis(height))
        return intrinsicSize(
            total = childWidth.toLong() + horizontalInsets(),
            otherAxis = height,
            isUnbounded = childWidth == Constraints.Infinity,
        )
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int {
        val childHeight = measurable.minIntrinsicHeight(childWidth(width))
        return intrinsicSize(
            total = childHeight.toLong() + verticalInsets(),
            otherAxis = width,
            isUnbounded = childHeight == Constraints.Infinity,
        )
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int {
        val childHeight = measurable.maxIntrinsicHeight(childWidth(width))
        return intrinsicSize(
            total = childHeight.toLong() + verticalInsets(),
            otherAxis = width,
            isUnbounded = childHeight == Constraints.Infinity,
        )
    }

    // The width measure gives the child. A height query has no height bound, so a link's text always fits.
    private fun Density.childWidth(width: Int): Int {
        val safeWidth = intrinsicCrossAxis(width)
        return if (safeWidth == Constraints.Infinity || space.horizontalSpace == HorizontalRingSpace.Flexible) {
            safeWidth
        } else {
            (safeWidth - horizontalInsets()).coerceAtLeast(minimumValue = 0)
        }
    }

    private fun Density.horizontalInsets(): Int = space.depth.roundToPx().coerceAtLeast(minimumValue = 0) * 2

    private fun Density.verticalInsets(): Int =
        (space.depth + space.verticalPadding).roundToPx().coerceAtLeast(minimumValue = 0) * 2
}

private val MINIMUM_RING_WIDTH = 2.dp
private val MINIMUM_HALO_WIDTH = 1.dp
private const val HALF = 0.5f
private const val TWO = 2f

internal fun RisoBorders.ringDepth(): Dp = ringWidth() + haloWidth()

internal fun RisoBorders.outlineRingInset(outlineWidth: Dp): Dp =
    max(a = outlineWidth.nonNegativeFinite(), b = strong.nonNegativeFinite()) + standard.nonNegativeFinite()

// The widths of the ring's black band and of the white band inside it.
private fun RisoBorders.ringWidth(): Dp = max(a = strong.nonNegativeFinite(), b = MINIMUM_RING_WIDTH)

internal fun RisoBorders.haloWidth(): Dp = max(a = standard.nonNegativeFinite(), b = MINIMUM_HALO_WIDTH)

internal sealed interface CachedFocusRing {
    data class Filled(val whiteBand: Path, val blackBand: Path) : CachedFocusRing

    data class Stroked(val black: StrokedBand?, val white: StrokedBand?) : CachedFocusRing
}

internal data class StrokedBand(val outline: Outline, val offset: Float, val stroke: Stroke)

// Reads focus in the draw block, never in the cache block: Compose stops observing what the cache block read once the
// node moves in the tree but keeps the cache, so the ring would miss later focus changes. The geometry is built by the
// first focused draw and then reused, so unfocused controls do no geometry work and focus toggles stay in the draw
// phase. It's derived state, so a shape that reads state still updates the ring.
@Composable
internal fun Modifier.risoFocusRing(
    outline: Shape?,
    outlineWidth: Dp = RisoTheme.borders.strong,
    isFocused: () -> Boolean,
): Modifier {
    val borders = RisoTheme.borders
    val shape = outline ?: RectangleShape
    val ringInset = if (outline != null) borders.outlineRingInset(outlineWidth) else 0.dp
    return drawWithCache {
        val cached by focusRingState(shape = shape, inset = ringInset, borders = borders)
        onDrawWithContent {
            drawContent()
            if (isFocused()) cached?.let { ring -> drawFocusRing(ring) }
        }
    }
}

private fun CacheDrawScope.focusRingState(shape: Shape, inset: Dp, borders: RisoBorders): State<CachedFocusRing?> =
    derivedStateOf {
        buildFocusRing(
            shape = shape,
            inset = inset.toPx(),
            ring = borders.ringWidth().toPx(),
            halo = borders.haloWidth().toPx(),
        )
    }

private fun CacheDrawScope.buildFocusRing(shape: Shape, inset: Float, ring: Float, halo: Float): CachedFocusRing? {
    val isFinite = inset.isFinite() && ring.isFinite() && halo.isFinite()
    val isDrawable = isFinite && ring > 0f && halo > 0f
    if (!isDrawable || size.minDimension <= inset * TWO) return null
    val full = shape.createOutline(size = size, layoutDirection = layoutDirection, density = this)
    val blackOffset = inset + ring * HALF
    val whiteOffset = inset + ring + halo * HALF
    val filled = if (full is Outline.Generic) {
        buildGenericRingBands(full = full.path, inset = inset, ring = ring, halo = halo)
    } else {
        null
    }
    return filled ?: CachedFocusRing.Stroked(
        black = buildStrokedBand(full = full, shape = shape, offset = blackOffset, width = ring),
        white = buildStrokedBand(full = full, shape = shape, offset = whiteOffset, width = halo),
    )
}

private fun DrawScope.drawFocusRing(ring: CachedFocusRing) {
    when (ring) {
        is CachedFocusRing.Filled -> {
            drawPath(path = ring.whiteBand, color = Color.White)
            drawPath(path = ring.blackBand, color = Color.Black)
        }

        is CachedFocusRing.Stroked -> {
            ring.black?.let { band -> drawStrokedBand(band = band, color = Color.Black) }
            ring.white?.let { band -> drawStrokedBand(band = band, color = Color.White) }
        }
    }
}

private fun DrawScope.drawStrokedBand(band: StrokedBand, color: Color) {
    if (band.offset == 0f) {
        drawOutline(outline = band.outline, color = color, style = band.stroke)
    } else {
        translate(left = band.offset, top = band.offset) {
            drawOutline(outline = band.outline, color = color, style = band.stroke)
        }
    }
}
