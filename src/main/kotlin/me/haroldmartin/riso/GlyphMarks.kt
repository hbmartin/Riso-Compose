package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection

// Where an upward and a downward arrow point, as fractions of the canvas.
internal val ARROW_TOP = Offset(x = GLYPH_CENTER, y = GLYPH_NEAR_EDGE)
internal val ARROW_BOTTOM = Offset(x = GLYPH_CENTER, y = GLYPH_FAR_EDGE)

// The radius of each ellipsis dot, as a fraction of the canvas's smaller side.
private const val DOT_RADIUS = 0.1f

// The tip of an arrow that points along the text, as fractions of the canvas.
internal fun DrawScope.arrowSideTip(isStart: Boolean): Offset {
    val isLeft = isStart == (layoutDirection == LayoutDirection.Ltr)
    return Offset(x = if (isLeft) GLYPH_NEAR_EDGE else GLYPH_FAR_EDGE, y = GLYPH_CENTER)
}

// The tail is opposite the tip, and the barbs end in the middle of the two sides beside it.
internal fun DrawScope.drawArrow(ink: GlyphInk, tip: Offset) {
    val point = glyphPoint(x = tip.x, y = tip.y)
    val tail = glyphPoint(
        x = GLYPH_NEAR_EDGE + GLYPH_FAR_EDGE - tip.x,
        y = GLYPH_NEAR_EDGE + GLYPH_FAR_EDGE - tip.y,
    )
    glyphLine(ink = ink, start = tail, end = point)
    for (edge in listOf(GLYPH_NEAR_EDGE, GLYPH_FAR_EDGE)) {
        val barb = if (tip.x == GLYPH_CENTER) {
            glyphPoint(x = edge, y = GLYPH_CENTER)
        } else {
            glyphPoint(x = GLYPH_CENTER, y = edge)
        }
        glyphLine(ink = ink, start = point, end = barb)
    }
}

internal fun DrawScope.drawClose(ink: GlyphInk) {
    glyphLine(
        ink = ink,
        start = glyphPoint(x = GLYPH_NEAR_EDGE, y = GLYPH_NEAR_EDGE),
        end = glyphPoint(x = GLYPH_FAR_EDGE, y = GLYPH_FAR_EDGE),
    )
    glyphLine(
        ink = ink,
        start = glyphPoint(x = GLYPH_FAR_EDGE, y = GLYPH_NEAR_EDGE),
        end = glyphPoint(x = GLYPH_NEAR_EDGE, y = GLYPH_FAR_EDGE),
    )
}

@Suppress("MagicNumber")
internal fun DrawScope.drawCheck(ink: GlyphInk) {
    val start = glyphPoint(x = 0.05f, y = 0.55f)
    val corner = glyphPoint(x = 0.35f, y = 0.85f)
    val end = glyphPoint(x = 0.95f, y = 0.1f)
    val path = Path().apply {
        moveTo(x = start.x, y = start.y)
        lineTo(x = corner.x, y = corner.y)
        lineTo(x = end.x, y = end.y)
    }
    drawPath(
        path = path,
        color = ink.color,
        style = Stroke(width = ink.strokeWidth, cap = StrokeCap.Square, join = StrokeJoin.Miter),
    )
}

// The collapsed triangle points toward the end, so it's mirrored in a right-to-left layout.
@Suppress("MagicNumber")
internal fun DrawScope.drawDisclosure(color: Color, isExpanded: Boolean) {
    val fractions = if (isExpanded) {
        listOf(0.15f to 0.3f, 0.85f to 0.3f, 0.5f to 0.75f)
    } else {
        listOf(0.3f to 0.15f, 0.75f to 0.5f, 0.3f to 0.85f)
    }
    val isMirrored = layoutDirection == LayoutDirection.Rtl
    val points = fractions.map { (x, y) -> glyphPoint(x = if (isMirrored) 1f - x else x, y = y) }
    val path = Path()
    points.forEachIndexed { index, point ->
        if (index == 0) path.moveTo(x = point.x, y = point.y) else path.lineTo(x = point.x, y = point.y)
    }
    path.close()
    drawPath(path = path, color = color, style = Fill)
}

// The dots sit where the arrow and close strokes start, end and cross, so the three marks share a width.
internal fun DrawScope.drawEllipsis(color: Color) {
    val radius = size.minDimension * DOT_RADIUS
    drawCircle(color = color, radius = radius, center = glyphPoint(x = GLYPH_NEAR_EDGE, y = GLYPH_CENTER))
    drawCircle(color = color, radius = radius, center = glyphPoint(x = GLYPH_CENTER, y = GLYPH_CENTER))
    drawCircle(color = color, radius = radius, center = glyphPoint(x = GLYPH_FAR_EDGE, y = GLYPH_CENTER))
}

@Suppress("MagicNumber")
internal fun DrawScope.drawError(ink: GlyphInk) {
    val strokeWidth = ink.strokeWidth
    val diameter = size.minDimension
    val radius = (diameter - strokeWidth) / 2f
    if (radius <= 0f) return
    drawCircle(color = ink.color, radius = radius, style = Stroke(width = strokeWidth))
    val stemTop = center.y - diameter * 0.23f
    val stemBottom = center.y + diameter * 0.05f
    glyphLine(ink = ink, start = Offset(x = center.x, y = stemTop), end = Offset(x = center.x, y = stemBottom))
    val dotCenterY = center.y + diameter * 0.22f
    val maxDotRadius = (dotCenterY - stemBottom - strokeWidth * 0.75f).coerceAtLeast(minimumValue = 0f)
    val dotRadius = minOf(a = strokeWidth * 0.75f, b = maxDotRadius)
    if (dotRadius > 0f) {
        drawCircle(color = ink.color, radius = dotRadius, center = Offset(x = center.x, y = dotCenterY))
    }
}
