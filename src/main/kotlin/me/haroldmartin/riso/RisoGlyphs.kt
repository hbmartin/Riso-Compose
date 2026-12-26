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
import androidx.compose.ui.graphics.StrokeJoin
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

    /** A stroked arrow pointing toward the start, for Back: left, or right in a right-to-left layout. */
    ArrowBack,

    /** A stroked arrow pointing toward the end, for Next: right, or left in a right-to-left layout. */
    ArrowForward,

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

    /**
     * Three filled dots in a row, for a control that opens a dialog or another screen, such as a [RisoActionRow], or
     * for [RisoLoadingState].
     */
    Ellipsis,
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
            RisoGlyphs.ArrowUp -> drawArrow(color = color, strokeWidth = strokePx, tip = TOP)
            RisoGlyphs.ArrowDown -> drawArrow(color = color, strokeWidth = strokePx, tip = BOTTOM)
            RisoGlyphs.ArrowBack -> drawArrow(color = color, strokeWidth = strokePx, tip = sideTip(isStart = true))
            RisoGlyphs.ArrowForward -> drawArrow(color = color, strokeWidth = strokePx, tip = sideTip(isStart = false))
            RisoGlyphs.Close -> drawClose(color = color, strokeWidth = strokePx)
            RisoGlyphs.Check -> drawCheck(color = color, strokeWidth = strokePx)
            RisoGlyphs.DisclosureCollapsed -> drawDisclosure(color = color, isExpanded = false)
            RisoGlyphs.DisclosureExpanded -> drawDisclosure(color = color, isExpanded = true)
            RisoGlyphs.Error -> drawError(color = color, strokeWidth = strokePx)
            RisoGlyphs.Ellipsis -> drawEllipsis(color = color)
        }
    }
}

// Fractions of the canvas that the arrow and close strokes span.
private const val NEAR_EDGE = 0.2f
private const val CENTER = 0.5f
private const val FAR_EDGE = 0.8f

// Where an upward and a downward arrow point.
private val TOP = Offset(x = CENTER, y = NEAR_EDGE)
private val BOTTOM = Offset(x = CENTER, y = FAR_EDGE)

// The radius of each ellipsis dot, as a fraction of the canvas's smaller side.
private const val DOT_RADIUS = 0.1f

private fun DrawScope.fraction(x: Float, y: Float): Offset = Offset(x = size.width * x, y = size.height * y)

private fun DrawScope.stroke(color: Color, start: Offset, end: Offset, strokeWidth: Float, cap: StrokeCap) {
    drawLine(color = color, start = start, end = end, strokeWidth = strokeWidth, cap = cap)
}

// The tip of an arrow that points along the text, as fractions of the canvas.
private fun DrawScope.sideTip(isStart: Boolean): Offset {
    val isLeft = isStart == (layoutDirection == LayoutDirection.Ltr)
    return Offset(x = if (isLeft) NEAR_EDGE else FAR_EDGE, y = CENTER)
}

// The tail is opposite the tip, and the barbs end in the middle of the two sides beside it.
private fun DrawScope.drawArrow(color: Color, strokeWidth: Float, tip: Offset) {
    val point = fraction(x = tip.x, y = tip.y)
    val tail = fraction(x = NEAR_EDGE + FAR_EDGE - tip.x, y = NEAR_EDGE + FAR_EDGE - tip.y)
    stroke(color = color, start = tail, end = point, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    for (edge in listOf(NEAR_EDGE, FAR_EDGE)) {
        val barb = if (tip.x == CENTER) fraction(x = edge, y = CENTER) else fraction(x = CENTER, y = edge)
        stroke(color = color, start = point, end = barb, strokeWidth = strokeWidth, cap = StrokeCap.Round)
    }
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
    val start = fraction(x = 0.05f, y = 0.55f)
    val corner = fraction(x = 0.35f, y = 0.85f)
    val end = fraction(x = 0.95f, y = 0.1f)
    val path = Path().apply {
        moveTo(x = start.x, y = start.y)
        lineTo(x = corner.x, y = corner.y)
        lineTo(x = end.x, y = end.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Square, join = StrokeJoin.Miter),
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

// The dots sit where the arrow and close strokes start, end and cross, so the three marks share a width.
private fun DrawScope.drawEllipsis(color: Color) {
    val radius = size.minDimension * DOT_RADIUS
    drawCircle(color = color, radius = radius, center = fraction(x = NEAR_EDGE, y = CENTER))
    drawCircle(color = color, radius = radius, center = fraction(x = CENTER, y = CENTER))
    drawCircle(color = color, radius = radius, center = fraction(x = FAR_EDGE, y = CENTER))
}

@Suppress("MagicNumber")
private fun DrawScope.drawError(color: Color, strokeWidth: Float) {
    val diameter = size.minDimension
    val radius = (diameter - strokeWidth) / 2f
    if (radius <= 0f) return
    drawCircle(
        color = color,
        radius = radius,
        style = Stroke(width = strokeWidth),
    )
    val stemTop = center.y - diameter * 0.23f
    val stemBottom = center.y + diameter * 0.05f
    stroke(
        color = color,
        start = Offset(x = center.x, y = stemTop),
        end = Offset(x = center.x, y = stemBottom),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
    )
    val dotCenterY = center.y + diameter * 0.22f
    val maxDotRadius = (dotCenterY - stemBottom - strokeWidth * 0.75f).coerceAtLeast(minimumValue = 0f)
    val dotRadius = minOf(a = strokeWidth * 0.75f, b = maxDotRadius)
    if (dotRadius > 0f) {
        drawCircle(color = color, radius = dotRadius, center = Offset(x = center.x, y = dotCenterY))
    }
}
