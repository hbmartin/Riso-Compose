@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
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
import androidx.compose.ui.unit.isSpecified
import kotlin.math.ceil
import kotlin.math.sqrt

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
    // Measurement reads this as state, so a new value measures the control again.
    var space by mutableStateOf(initial)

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
private val HALF_DIAGONAL = sqrt(HALF)

internal fun RisoBorders.ringDepth(): Dp = ringWidth() + haloWidth()

internal fun RisoBorders.outlineRingInset(outlineWidth: Dp): Dp {
    val resolvedOutline = if (outlineWidth.isSpecified) outlineWidth else 0.dp
    return (maxOf(a = resolvedOutline, b = strong) + standard).coerceAtLeast(0.dp)
}

// The padding that keeps the corners of rectangular content clear of the ring inside an outlined shape. The ring's
// inner edge is an arc in a rounded corner and a diagonal in a cut one, so larger corners need more room. Percentage
// corners resolve to zero here, because the control's size isn't known before layout.
internal fun RisoBorders.ringClearance(shape: CornerBasedShape, outlineWidth: Dp, density: Density): Dp =
    with(density) {
        val corner = listOf(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart)
            .maxOf { size -> size.toPx(shapeSize = Size.Zero, density = density) }
        val depth = (outlineRingInset(outlineWidth) + ringDepth()).toPx()
        val halo = haloWidth().toPx()
        val cornerClearance = when (shape) {
            is RoundedCornerShape, is AbsoluteRoundedCornerShape -> corner - (corner - depth) * HALF_DIAGONAL
            else -> corner * HALF + depth + halo * (HALF_DIAGONAL - HALF)
        }
        ceil(maxOf(a = depth, b = cornerClearance)).toDp()
    }

// The widths of the ring's black band and of the white band inside it.
private fun RisoBorders.ringWidth(): Dp = maxOf(a = strong, b = MINIMUM_RING_WIDTH)

private fun RisoBorders.haloWidth(): Dp = maxOf(a = standard, b = MINIMUM_HALO_WIDTH)

// The ring reads focus while drawing. The control keeps the state across changes to its decoration.
@Composable
internal fun Modifier.risoFocusRing(
    outline: Shape?,
    outlineWidth: Dp = RisoTheme.borders.strong,
    isFocused: () -> Boolean,
): Modifier {
    val borders = RisoTheme.borders
    val shape = outline ?: RectangleShape
    val ringInset = if (outline != null) borders.outlineRingInset(outlineWidth) else 0.dp
    return drawWithContent {
        drawContent()
        if (isFocused()) {
            val inset = ringInset.toPx()
            val width = borders.ringWidth().toPx()
            drawBand(shape = shape, color = Color.Black, inset = inset, width = width)
            drawBand(shape = shape, color = Color.White, inset = inset + width, width = borders.haloWidth().toPx())
        }
    }
}

// Strokes the shape in a band of the given width that starts inset inside the bounds. Rounded corners shrink
// concentrically with the inset, matching Compose's border geometry so the ring clears padded content.
private fun DrawScope.drawBand(shape: Shape, color: Color, inset: Float, width: Float) {
    val offset = inset + width / 2
    val bandSize = Size(width = size.width - offset * 2, height = size.height - offset * 2)
    if (bandSize.minDimension <= 0f) return
    val stroke = Stroke(width = width)
    val full = shape.createOutline(size = size, layoutDirection = layoutDirection, density = this)
    if (full is Outline.Rounded) {
        val shrunk = full.roundRect.shrink(offset)
        if (shrunk.width > 0f && shrunk.height > 0f) {
            drawOutline(outline = Outline.Rounded(shrunk), color = color, style = stroke)
        }
    } else {
        val outline = shape.createOutline(size = bandSize, layoutDirection = layoutDirection, density = this)
        translate(left = offset, top = offset) {
            drawOutline(outline = outline, color = color, style = stroke)
        }
    }
}

private fun RoundRect.shrink(by: Float): RoundRect = RoundRect(
    left = left + by,
    top = top + by,
    right = right - by,
    bottom = bottom - by,
    topLeftCornerRadius = topLeftCornerRadius.shrink(by),
    topRightCornerRadius = topRightCornerRadius.shrink(by),
    bottomRightCornerRadius = bottomRightCornerRadius.shrink(by),
    bottomLeftCornerRadius = bottomLeftCornerRadius.shrink(by),
)

private fun CornerRadius.shrink(by: Float): CornerRadius =
    CornerRadius(x = (x - by).coerceAtLeast(0f), y = (y - by).coerceAtLeast(0f))
