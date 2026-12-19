package me.haroldmartin.riso

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.launch

// Clickable without ripple, since e-ink panels cannot animate feedback. Keyboard and D-pad focus draws a static ring
// inside the bounds, so rectangular clips can't hide it. A control that draws its own outline passes its shape, so
// the ring is inset past that outline in the same shape, inside the control's own padding. A borderless control has no
// such room, so it keeps the ring's depth as room inside its touch area, and its ring has square corners, so the ring
// never covers its content, whatever the theme's corners, and the content doesn't move when focus comes and goes. A
// control whose content is the library's own, such as a link's text or a toggle's glyph, passes roomYieldsToContent,
// so a caller's tight size gives the content its room first. That asks the content its size in advance, which a
// caller's slot may not support, so a control holding one keeps plain padding. Apply this before any clip, so the
// whole layout bounds stay touchable.
@Composable
internal fun Modifier.risoClickable(
    enabled: Boolean = true,
    role: Role? = null,
    outline: Shape? = null,
    roomYieldsToContent: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    val clickable = clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = rememberRisoFocusIndication(shape = outline ?: RectangleShape, outlined = outline != null),
        enabled = enabled,
        role = role,
        onClick = onClick,
    )
    val borders = RisoTheme.borders
    val depth = borders.ringWidth() + borders.haloWidth()
    return when {
        outline != null -> clickable
        roomYieldsToContent -> clickable.ringRoom(depth = depth)
        else -> clickable.padding(depth)
    }
}

// Keeps the ring's depth as room on each side of a borderless control's content. Where the caller's size leaves the
// content too little width or height for both, the room along that axis shrinks just enough for the content to lay out
// as it would without it: the content keeps its room, and the ring may then overlap its edge while focused. Content
// that wraps or fills its room anyway keeps the whole depth around it.
private fun Modifier.ringRoom(depth: Dp): Modifier = layout { measurable, constraints ->
    val full = depth.roundToPx()
    // Asked at the height the content can get at most, so content that needs a finite height is never asked at an
    // infinite one.
    val roomX = if (constraints.hasBoundedWidth) {
        val innerHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - full * 2).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        roomAlong(
            max = constraints.maxWidth,
            full = full,
            natural = measurable.naturalWidthOrNull(height = innerHeight),
        )
    } else {
        full
    }
    val roomY = if (constraints.hasBoundedHeight) {
        val innerWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - roomX * 2).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        roomAlong(
            max = constraints.maxHeight,
            full = full,
            natural = measurable.naturalHeightOrNull(width = innerWidth),
        )
    } else {
        full
    }
    val placeable = measurable.measure(constraints.offset(horizontal = -roomX * 2, vertical = -roomY * 2))
    layout(
        width = constraints.constrainWidth(placeable.width + roomX * 2),
        height = constraints.constrainHeight(placeable.height + roomY * 2),
    ) {
        placeable.place(x = roomX, y = roomY)
    }
}

// The room on each side along an axis of the given maximum size: the full depth, unless the content's natural size
// fits within the maximum but not within the maximum less the full room on both sides.
private fun roomAlong(max: Int, full: Int, natural: Int?): Int =
    if (natural != null && natural <= max && natural > max - full * 2) (max - natural) / 2 else full

// The content's natural size, or null for content such as a lazy list or BoxWithConstraints, which throws when asked.
private fun IntrinsicMeasurable.naturalWidthOrNull(height: Int): Int? = try {
    maxIntrinsicWidth(height = height)
} catch (expected: IllegalStateException) {
    null
}

private fun IntrinsicMeasurable.naturalHeightOrNull(width: Int): Int? = try {
    maxIntrinsicHeight(width = width)
} catch (expected: IllegalStateException) {
    null
}

// The focus ring every interactive component shares. On an outlined control it is inset past the strongest outline
// with a gap, so it stays distinct from strong borders, which mean selection or emphasis. On a borderless control it
// runs along the edge. It is a black band with a thinner white band just inside it. Whatever single color is behind
// the ring, a control's fill or a host's background, opaque or not, one of the two stands out from it by at least
// 4.5:1, so the ring needs no color of its own to be computed. The bands follow the theme's outlines but never get
// thinner than their minimums, so a light or a dark control still shows a full band changing when it takes focus.
@Composable
internal fun rememberRisoFocusIndication(
    shape: Shape = RisoTheme.shapes.control,
    outlined: Boolean = false,
): IndicationNodeFactory {
    val borders = RisoTheme.borders
    val style = rememberUpdatedState(
        RisoFocusIndication.Style(
            width = borders.ringWidth(),
            haloWidth = borders.haloWidth(),
            inset = if (outlined) borders.strong + borders.standard else 0.dp,
            shape = shape,
        ),
    )
    return remember { RisoFocusIndication(style) }
}

private val MINIMUM_RING_WIDTH = 2.dp
private val MINIMUM_HALO_WIDTH = 1.dp

// The widths of the ring's black band and of the white band inside it.
private fun RisoBorders.ringWidth(): Dp = maxOf(a = strong, b = MINIMUM_RING_WIDTH)

private fun RisoBorders.haloWidth(): Dp = maxOf(a = standard, b = MINIMUM_HALO_WIDTH)

// Each remembered instance is its own indication, so clickable keeps the same node, and with it the focus state, while
// the theme changes the style. The node reads the style during draw, so a change only redraws it.
internal class RisoFocusIndication(private val style: State<Style>) : IndicationNodeFactory {
    data class Style(val width: Dp, val haloWidth: Dp, val inset: Dp, val shape: Shape)

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        FocusRingNode(interactionSource = interactionSource, style = style)

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)

    private class FocusRingNode(private val interactionSource: InteractionSource, private val style: State<Style>) :
        Modifier.Node(),
        DrawModifierNode {
        // Reading this state in draw() makes focus changes redraw the node.
        private var isFocused by mutableStateOf(false)

        override fun onAttach() {
            coroutineScope.launch {
                interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is FocusInteraction.Focus -> isFocused = true
                        is FocusInteraction.Unfocus -> isFocused = false
                    }
                }
            }
        }

        override fun onDetach() {
            isFocused = false
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (!isFocused) return
            val ring = style.value
            val inset = ring.inset.toPx()
            val width = ring.width.toPx()
            drawBand(shape = ring.shape, color = Color.Black, inset = inset, width = width)
            drawBand(shape = ring.shape, color = Color.White, inset = inset + width, width = ring.haloWidth.toPx())
        }

        // Strokes the shape in a band of the given width that starts inset inside the bounds.
        private fun DrawScope.drawBand(shape: Shape, color: Color, inset: Float, width: Float) {
            val offset = inset + width / 2
            val bandSize = Size(width = size.width - offset * 2, height = size.height - offset * 2)
            if (bandSize.minDimension <= 0f) return
            val outline = shape.createOutline(size = bandSize, layoutDirection = layoutDirection, density = this)
            translate(left = offset, top = offset) {
                drawOutline(outline = outline, color = color, style = Stroke(width = width))
            }
        }
    }
}
