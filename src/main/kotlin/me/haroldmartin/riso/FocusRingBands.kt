package me.haroldmartin.riso

import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape

private const val HALF = 0.5f
private const val TWO = 2f

// Builds both bands of the focus ring, or null when the outline leaves no room inside the inset. The theme's bands can
// be too wide for the room there is. Focus still has to show, so both bands then take their minimum widths instead.
internal fun buildFocusRing(shape: Shape, spec: FocusRingSpec): CachedFocusRing? {
    val isFinite = spec.inset.isFinite() && spec.ring.isFinite() && spec.halo.isFinite()
    val isDrawable = isFinite && spec.ring > 0f && spec.halo > 0f
    if (!isDrawable || spec.size.minDimension <= spec.inset * TWO) return null
    val full = shape.createOutline(size = spec.size, layoutDirection = spec.layoutDirection, density = spec.density)
    return spec.buildBands(full = full, shape = shape)
        ?: spec.withMinimumBands(full = full)?.buildBands(full = full, shape = shape)
}

private fun FocusRingSpec.buildBands(full: Outline, shape: Shape): CachedFocusRing? {
    val blackOffset = inset + ring * HALF
    val whiteOffset = inset + ring + halo * HALF
    val filled = full.concentricRingPath(whiteOffset = whiteOffset)?.let { path ->
        buildGenericRingBands(full = path, inset = inset, ring = ring, halo = halo)
    }
    return filled ?: run {
        val black = buildStrokedBand(full = full, shape = shape, offset = blackOffset, width = ring)
        val white = buildStrokedBand(full = full, shape = shape, offset = whiteOffset, width = halo)
        if (black != null && white != null) CachedFocusRing.Stroked(black = black, white = white) else null
    }
}

// The minimum widths cover the least content. When even those don't fit, the bands share the room in the same
// proportion.
private fun FocusRingSpec.withMinimumBands(full: Outline): FocusRingSpec? {
    val room = full.bounds.minDimension * HALF - inset
    val scale = (room / (minimumRing + minimumHalo)).coerceAtMost(maximumValue = 1f)
    return copy(ring = minimumRing * scale, halo = minimumHalo * scale).takeIf { scale > 0f }
}
