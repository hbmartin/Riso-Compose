package me.haroldmartin.riso

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/** The vector marks [RisoGlyph] can draw. */
public enum class RisoGlyphs {
    /** A stroked arrow pointing up, with round caps. */
    ArrowUp,

    /** A stroked arrow pointing down, with round caps. */
    ArrowDown,

    /** A stroked X, with round caps. */
    Close,

    /** A stroked checkmark, with square caps. */
    Check,

    /**
     * A filled triangle pointing toward the end, for a closed [RisoDisclosure]: right, or left in a right-to-left
     * layout.
     */
    DisclosureCollapsed,

    /** A filled triangle pointing down, for an open [RisoDisclosure]. */
    DisclosureExpanded,

    /** A stroked circle around an exclamation mark, for a field in error. */
    Error,
}

/**
 * Draws a [RisoGlyphs] mark without any semantics, so callers describe it on the control that contains it.
 *
 * The glyph is [RisoLayoutTokens.glyphSize] square unless [modifier] sets a size first, as with Material's `Icon`.
 *
 * @param glyph The mark to draw.
 * @param modifier The modifier applied to the glyph's canvas.
 * @param color The color of the mark. Defaults to the surrounding content color.
 * @param strokeWidth The stroke width of stroked marks. Filled marks ignore it.
 */
@Composable
public fun RisoGlyph(
    glyph: RisoGlyphs,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    strokeWidth: Dp = RisoTheme.borders.strong,
) {
    Canvas(modifier = modifier.size(RisoTheme.layout.glyphSize)) {
        val strokePx = strokeWidth.toPx()
        when (glyph) {
            RisoGlyphs.ArrowUp -> drawArrow(color = color, strokeWidth = strokePx, pointsUp = true)
            RisoGlyphs.ArrowDown -> drawArrow(color = color, strokeWidth = strokePx, pointsUp = false)
            RisoGlyphs.Close -> drawClose(color = color, strokeWidth = strokePx)
            RisoGlyphs.Check -> drawCheck(color = color, strokeWidth = strokePx)
            RisoGlyphs.DisclosureCollapsed -> drawDisclosure(color = color, isExpanded = false)
            RisoGlyphs.DisclosureExpanded -> drawDisclosure(color = color, isExpanded = true)
            RisoGlyphs.Error -> drawError(color = color, strokeWidth = strokePx)
        }
    }
}

// Fractions of the canvas that the arrow and close strokes span.
private const val NEAR_EDGE = 0.2f
private const val CENTER = 0.5f
private const val FAR_EDGE = 0.8f

private fun DrawScope.fraction(x: Float, y: Float): Offset = Offset(x = size.width * x, y = size.height * y)

private fun DrawScope.stroke(color: Color, start: Offset, end: Offset, strokeWidth: Float, cap: StrokeCap) {
    drawLine(color = color, start = start, end = end, strokeWidth = strokeWidth, cap = cap)
}

private fun DrawScope.drawArrow(color: Color, strokeWidth: Float, pointsUp: Boolean) {
    val tip = fraction(x = CENTER, y = if (pointsUp) NEAR_EDGE else FAR_EDGE)
    val tail = fraction(x = CENTER, y = if (pointsUp) FAR_EDGE else NEAR_EDGE)
    stroke(color = color, start = tail, end = tip, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    stroke(
        color = color,
        start = tip,
        end = fraction(x = NEAR_EDGE, y = CENTER),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    stroke(
        color = color,
        start = tip,
        end = fraction(x = FAR_EDGE, y = CENTER),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawClose(color: Color, strokeWidth: Float) {
    stroke(
        color = color,
        start = fraction(x = NEAR_EDGE, y = NEAR_EDGE),
        end = fraction(x = FAR_EDGE, y = FAR_EDGE),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    stroke(
        color = color,
        start = fraction(x = FAR_EDGE, y = NEAR_EDGE),
        end = fraction(x = NEAR_EDGE, y = FAR_EDGE),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
}

@Suppress("MagicNumber")
private fun DrawScope.drawCheck(color: Color, strokeWidth: Float) {
    val corner = fraction(x = 0.35f, y = 0.85f)
    stroke(
        color = color,
        start = fraction(x = 0.05f, y = 0.55f),
        end = corner,
        strokeWidth = strokeWidth,
        cap = StrokeCap.Square,
    )
    stroke(
        color = color,
        start = corner,
        end = fraction(x = 0.95f, y = 0.1f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Square,
    )
}

// The collapsed triangle points toward the end, so it's mirrored in a right-to-left layout.
@Suppress("MagicNumber")
private fun DrawScope.drawDisclosure(color: Color, isExpanded: Boolean) {
    val fractions = if (isExpanded) {
        listOf(0.15f to 0.3f, 0.85f to 0.3f, 0.5f to 0.75f)
    } else {
        listOf(0.3f to 0.15f, 0.75f to 0.5f, 0.3f to 0.85f)
    }
    val isMirrored = layoutDirection == LayoutDirection.Rtl
    val points = fractions.map { (x, y) -> fraction(x = if (isMirrored) 1f - x else x, y = y) }
    val path = Path()
    points.forEachIndexed { index, point ->
        if (index == 0) path.moveTo(x = point.x, y = point.y) else path.lineTo(x = point.x, y = point.y)
    }
    path.close()
    drawPath(path = path, color = color, style = Fill)
}

@Suppress("MagicNumber")
private fun DrawScope.drawError(color: Color, strokeWidth: Float) {
    drawCircle(
        color = color,
        radius = size.minDimension / 2 - strokeWidth / 2,
        style = Stroke(width = strokeWidth),
    )
    stroke(
        color = color,
        start = fraction(x = CENTER, y = 0.27f),
        end = fraction(x = CENTER, y = 0.55f),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    drawCircle(color = color, radius = strokeWidth * 0.75f, center = fraction(x = CENTER, y = 0.72f))
}
