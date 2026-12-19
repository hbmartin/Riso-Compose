package me.haroldmartin.riso

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

// Clickable without ripple, since e-ink panels cannot animate feedback. Keyboard and D-pad focus draws a static ring
// inside the bounds, so rectangular clips can't hide it. A control that draws its own outline passes its shape, so
// the ring is inset past that outline in the same shape, inside the control's own padding. A borderless control has no
// such room, so it keeps the ring's depth as room inside its touch area, and its ring has square corners, so the ring
// never covers its content, whatever the theme's corners, and the content doesn't move when focus comes and goes.
// Apply this before any clip, so the whole layout bounds stay touchable.
@Composable
internal fun Modifier.risoClickable(
    enabled: Boolean = true,
    role: Role? = null,
    outline: Shape? = null,
    onClick: () -> Unit,
): Modifier {
    // A parent can request focus before an interaction collector starts. Observe the target directly.
    var isFocused by remember { mutableStateOf(false) }
    val clickable = onFocusChanged { isFocused = it.isFocused }
        .risoFocusRing(outline) { isFocused }
        .clickable(
            interactionSource = null,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
    val borders = RisoTheme.borders
    return if (outline != null) clickable else clickable.ringRoom(depth = borders.ringWidth() + borders.haloWidth())
}

// Keeps the ring's depth as room on each side of a borderless control's content. Where the caller's size leaves the
// content too little width or height for both, the room along that axis shrinks just enough for the content to lay out
// as it would without it: the content keeps its room, and the ring may then overlap its edge while focused. Content
// that wraps or fills its room anyway, or can't report its size in advance, keeps the whole depth around it.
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
            natural = measurable.maxIntrinsicWidthOrNull(height = innerHeight),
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
            natural = measurable.maxIntrinsicHeightOrNull(width = innerWidth),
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

private val MINIMUM_RING_WIDTH = 2.dp
private val MINIMUM_HALO_WIDTH = 1.dp

// The widths of the ring's black band and of the white band inside it.
private fun RisoBorders.ringWidth(): Dp = maxOf(a = strong, b = MINIMUM_RING_WIDTH)

private fun RisoBorders.haloWidth(): Dp = maxOf(a = standard, b = MINIMUM_HALO_WIDTH)

// The ring reads focus while drawing. The control keeps the state across changes to its decoration.
@Composable
internal fun Modifier.risoFocusRing(outline: Shape?, isFocused: () -> Boolean): Modifier {
    val borders = RisoTheme.borders
    val shape = outline ?: RectangleShape
    val ringInset = if (outline != null) borders.strong + borders.standard else 0.dp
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
