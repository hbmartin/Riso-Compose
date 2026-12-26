@file:Suppress("OneTopLevelClassOrObjectPerFile")

package me.haroldmartin.riso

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max

/**
 * Draws Riso's focus ring inside the bounds while the focus target after it is focused. Use it for a control that
 * handles input itself, such as one built on `draggable` or `BasicTextField`. For a click, use [risoClickable], which
 * includes the ring.
 *
 * The ring is black with a white band inside it, so it shows on any background of one color. It never changes the
 * control's size: a borderless control applies [risoFocusRingPadding] after its focus target to keep its content
 * clear of the ring.
 *
 * ```
 * Modifier.risoFocusRing().focusable().risoFocusRingPadding()
 * ```
 *
 * @param outline The shape of the outline the control draws, or `null` for a borderless control, which gets a square
 * ring along its edge.
 * @param outlineWidth The width of that outline. The ring stays clear of it.
 */
@Composable
public fun Modifier.risoFocusRing(outline: Shape? = null, outlineWidth: Dp = RisoTheme.borders.strong): Modifier {
    // A parent can request focus before an interaction collector starts. Observe the target directly.
    var isFocused by remember { mutableStateOf(false) }
    return onFocusChanged { isFocused = it.isFocused }
        .risoFocusRing(outline = outline, outlineWidth = outlineWidth) { isFocused }
}

private val MINIMUM_RING_WIDTH = 2.dp
private val MINIMUM_HALO_WIDTH = 1.dp

internal fun RisoBorders.ringDepth(): Dp = ringWidth() + haloWidth()

internal fun RisoBorders.outlineRingInset(outlineWidth: Dp): Dp =
    max(a = outlineWidth.nonNegativeFinite(), b = strong.nonNegativeFinite()) + standard.nonNegativeFinite()

// The widths of the ring's black band and of the white band inside it.
private fun RisoBorders.ringWidth(): Dp = max(a = strong.nonNegativeFinite(), b = MINIMUM_RING_WIDTH)

internal fun RisoBorders.haloWidth(): Dp = max(a = standard.nonNegativeFinite(), b = MINIMUM_HALO_WIDTH)

internal sealed interface CachedFocusRing {
    data class Filled(val whiteBand: Path, val blackBand: Path) : CachedFocusRing

    data class Stroked(val black: StrokedBand, val white: StrokedBand) : CachedFocusRing
}

internal data class StrokedBand(val outline: Outline, val offset: Float, val stroke: Stroke)

internal data class FocusRingSpec(
    val size: Size,
    val layoutDirection: LayoutDirection,
    val density: Density,
    val inset: Float,
    val ring: Float,
    val halo: Float,
    val minimumRing: Float,
    val minimumHalo: Float,
)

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

private fun CacheDrawScope.focusRingState(shape: Shape, inset: Dp, borders: RisoBorders): State<CachedFocusRing?> {
    // Snapshot CacheDrawScope's geometry and pixel sizes while building the cache so derivedStateOf never reads live
    // Modifier.Node state during a later snapshot commit or off-thread write to a stateful Shape.
    val spec = FocusRingSpec(
        size = size,
        layoutDirection = layoutDirection,
        density = Density(density = density, fontScale = fontScale),
        inset = inset.toPx(),
        ring = borders.ringWidth().toPx(),
        halo = borders.haloWidth().toPx(),
        minimumRing = MINIMUM_RING_WIDTH.toPx(),
        minimumHalo = MINIMUM_HALO_WIDTH.toPx(),
    )
    return derivedStateOf { buildFocusRing(shape = shape, spec = spec) }
}

private fun DrawScope.drawFocusRing(ring: CachedFocusRing) {
    when (ring) {
        is CachedFocusRing.Filled -> {
            drawPath(path = ring.whiteBand, color = Color.White)
            drawPath(path = ring.blackBand, color = Color.Black)
        }

        is CachedFocusRing.Stroked -> {
            drawStrokedBand(band = ring.black, color = Color.Black)
            drawStrokedBand(band = ring.white, color = Color.White)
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
