@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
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

/**
 * Makes a control of your own clickable the way Riso's controls are. There is no ripple, since an e-ink display can't
 * animate one. Keyboard and D-pad focus draws a static black and white ring inside the control's bounds, where a
 * parent's rectangular clip can't hide it.
 *
 * Apply it before any `clip`, or the parts the clip cuts away can't be touched. A control that draws its own outline
 * passes that shape as [outline], and the ring sits inside it in the same shape. A borderless control applies
 * [risoFocusRingPadding] after this one, so the ring doesn't cover its content. Give the control at least
 * [RisoLayoutTokens.minimumTouchTarget] in both directions, for example with `sizeIn`.
 *
 * ```
 * Row(
 *     modifier = Modifier
 *         .risoClickable(role = Role.Button, onClickLabel = "Open the list", onClick = onOpen)
 *         .risoFocusRingPadding()
 *         .heightIn(min = RisoTheme.layout.minimumTouchTarget),
 * ) { … }
 * ```
 *
 * @param enabled Whether the control responds to touch and keys. A disabled control can't be focused. Draw the
 * disabled state yourself, with [RisoColors.disabled] and something other than color.
 * @param role The kind of control accessibility services announce.
 * @param onClickLabel What a click does, for accessibility services to announce. Leave it out when the control's own
 * text already says so.
 * @param outline The shape of the outline the control draws, or `null` for a borderless control, which gets a square
 * ring along its edge.
 * @param outlineWidth The width of that outline. The ring stays clear of it.
 * @param onClick Called on a click, or on Enter or the D-pad center key while the control is focused.
 */
@Composable
@Suppress("LongParameterList")
public fun Modifier.risoClickable(
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    outline: Shape? = null,
    outlineWidth: Dp = RisoTheme.borders.strong,
    onClick: () -> Unit,
): Modifier = risoFocusRing(outline = outline, outlineWidth = outlineWidth)
    .clickable(
        interactionSource = null,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )

/**
 * Adds the room a borderless control needs around its content for Riso's focus ring. Apply it after [risoClickable] or
 * the control's own focus target. The space is there whether or not the control is focused, so focus never moves
 * anything.
 *
 * The padding gives way before the content does: when the width runs out, the content keeps it and the ring overlaps
 * the content's edge.
 */
@Composable
public fun Modifier.risoFocusRingPadding(): Modifier = ringSpace()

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
