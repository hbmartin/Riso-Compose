package me.haroldmartin.riso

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
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath

private const val HALF = 0.5f
private const val TWO = 2f
private const val MITER_LIMIT = 4f
private const val CLAMP_EPSILON = 1e-3f

// Builds both bands of the focus ring, or null when the outline leaves no room inside the inset. The theme's bands can
// be too wide for the room there is. Focus still has to show, so both bands then take their minimum widths instead.
internal fun buildFocusRing(shape: Shape, spec: FocusRingSpec): CachedFocusRing? {
    val isFinite = spec.inset.isFinite() && spec.ring.isFinite() && spec.halo.isFinite()
    val isDrawable = isFinite && spec.ring > 0f && spec.halo > 0f
    if (!isDrawable || !(spec.size.minDimension > spec.inset * TWO)) return null
    val full = shape.createOutline(size = spec.size, layoutDirection = spec.layoutDirection, density = spec.density)
    return spec.fittedTo(full = full)?.buildBands(full = full, shape = shape)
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

// Keeps the theme's widths only when both bands fit with room inside them, because a band that meets itself across the
// middle covers the content (and in Outline.Generic, the black band would overpaint the white halo when ring >= room).
// The minimum widths cover the least, and when even those don't fit, the bands share the room in the same proportion.
private fun FocusRingSpec.fittedTo(full: Outline): FocusRingSpec? {
    val room = full.bounds.minDimension * HALF - inset
    val scale = (room / (minimumRing + minimumHalo)).coerceAtMost(maximumValue = 1f)
    return when {
        ring + halo < room -> this
        scale > 0f -> copy(ring = minimumRing * scale, halo = minimumHalo * scale)
        else -> null
    }
}

// Returns a Path to expand concentrically when stroked shrinking cannot preserve concentric bands: Outline.Generic
// always uses path ops, and an Outline.Rounded whose shrunk corner radii would exceed the shrunk box (such as a lone
// full-height rounded corner) avoids Skia's RoundRect radius clamping by using the same path ops.
private fun Outline.concentricRingPath(whiteOffset: Float): Path? = when (this) {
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

private fun FocusRingSpec.buildStrokedBand(full: Outline, shape: Shape, offset: Float, width: Float): StrokedBand? {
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
private fun buildGenericRingBands(full: Path, inset: Float, ring: Float, halo: Float): CachedFocusRing.Filled? {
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

private fun RoundRect.shrink(by: Float): RoundRect {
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
