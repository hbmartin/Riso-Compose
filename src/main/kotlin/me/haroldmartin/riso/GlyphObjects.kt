// These drawings are fractions of the canvas, which read best as plain numbers.
@file:Suppress("MagicNumber")

package me.haroldmartin.riso

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

private const val GEAR_TEETH = 8
private const val FULL_TURN = 360f

// Half of the square root of two: how far along each axis a point is that lies diagonally on a circle of radius one.
private const val DIAGONAL = 0.7071f

// The strokes of a close mark, turned upright.
internal fun DrawScope.drawPlus(ink: GlyphInk) {
    glyphLine(
        ink = ink,
        start = glyphPoint(x = GLYPH_NEAR_EDGE, y = GLYPH_CENTER),
        end = glyphPoint(x = GLYPH_FAR_EDGE, y = GLYPH_CENTER),
    )
    glyphLine(
        ink = ink,
        start = glyphPoint(x = GLYPH_CENTER, y = GLYPH_NEAR_EDGE),
        end = glyphPoint(x = GLYPH_CENTER, y = GLYPH_FAR_EDGE),
    )
}

// A lens with its handle toward the bottom right, in either layout direction.
internal fun DrawScope.drawSearch(ink: GlyphInk) {
    val lens = glyphPoint(x = 0.42f, y = 0.42f)
    val radius = size.minDimension * 0.26f
    drawCircle(color = ink.color, radius = radius, center = lens, style = Stroke(width = ink.strokeWidth))
    val reach = radius * DIAGONAL
    glyphLine(
        ink = ink,
        start = Offset(x = lens.x + reach, y = lens.y + reach),
        end = glyphPoint(x = 0.85f, y = 0.85f),
    )
}

// A gear: a ring with a tooth every eighth of a turn, around a hub.
internal fun DrawScope.drawSettings(ink: GlyphInk) {
    val unit = size.minDimension
    val root = unit * 0.31f
    val crown = unit * 0.42f
    val points = (0 until GEAR_TEETH).flatMap { tooth ->
        val middle = tooth * FULL_TURN / GEAR_TEETH
        listOf(
            glyphPolar(radius = root, degrees = middle - 13f),
            glyphPolar(radius = crown, degrees = middle - 8f),
            glyphPolar(radius = crown, degrees = middle + 8f),
            glyphPolar(radius = root, degrees = middle + 13f),
        )
    }
    glyphOutline(ink = ink, points = points, isClosed = true)
    drawCircle(color = ink.color, radius = unit * 0.12f, style = Stroke(width = ink.strokeWidth))
}

// A page with a line under its heading and two rings that bind it at the top.
internal fun DrawScope.drawCalendar(ink: GlyphInk) {
    val topStart = glyphPoint(x = 0.14f, y = 0.24f)
    val bottomEnd = glyphPoint(x = 0.86f, y = 0.88f)
    drawRoundRect(
        color = ink.color,
        topLeft = topStart,
        size = Size(width = bottomEnd.x - topStart.x, height = bottomEnd.y - topStart.y),
        cornerRadius = CornerRadius(size.minDimension * 0.08f),
        style = Stroke(width = ink.strokeWidth),
    )
    glyphLine(
        ink = ink,
        start = glyphPoint(x = 0.14f, y = 0.44f),
        end = glyphPoint(x = 0.86f, y = 0.44f),
        cap = StrokeCap.Butt,
    )
    for (x in listOf(0.34f, 0.66f)) {
        glyphLine(ink = ink, start = glyphPoint(x = x, y = 0.12f), end = glyphPoint(x = x, y = 0.3f))
    }
}

// A pencil with its point at the bottom left, in either layout direction, and a line where its eraser begins.
internal fun DrawScope.drawEdit(ink: GlyphInk) {
    glyphOutline(
        ink = ink,
        points = listOf(
            glyphPoint(x = 0.14f, y = 0.86f),
            glyphPoint(x = 0.22f, y = 0.63f),
            glyphPoint(x = 0.755f, y = 0.09f),
            glyphPoint(x = 0.91f, y = 0.245f),
            glyphPoint(x = 0.37f, y = 0.78f),
        ),
        isClosed = true,
    )
    glyphLine(ink = ink, start = glyphPoint(x = 0.615f, y = 0.23f), end = glyphPoint(x = 0.77f, y = 0.385f))
}

// A bin: a lid with a handle, and two ribs on a body that narrows toward the bottom.
internal fun DrawScope.drawDelete(ink: GlyphInk) {
    glyphLine(ink = ink, start = glyphPoint(x = 0.14f, y = 0.26f), end = glyphPoint(x = 0.86f, y = 0.26f))
    glyphOutline(
        ink = ink,
        points = listOf(
            glyphPoint(x = 0.38f, y = 0.26f),
            glyphPoint(x = 0.38f, y = 0.12f),
            glyphPoint(x = 0.62f, y = 0.12f),
            glyphPoint(x = 0.62f, y = 0.26f),
        ),
    )
    glyphOutline(
        ink = ink,
        points = listOf(
            glyphPoint(x = 0.22f, y = 0.26f),
            glyphPoint(x = 0.27f, y = 0.9f),
            glyphPoint(x = 0.73f, y = 0.9f),
            glyphPoint(x = 0.78f, y = 0.26f),
        ),
    )
    for (x in listOf(0.42f, 0.58f)) {
        glyphLine(ink = ink, start = glyphPoint(x = x, y = 0.44f), end = glyphPoint(x = x, y = 0.72f))
    }
}

// Most of a circle, drawn clockwise in either layout direction. The stroke ends at the top right in an arrowhead
// with one barb upright and one level. The head sits on the circle: the stroke runs straight only far enough to
// bring the head's corner clear of the curve, so the circle stays in the middle and the head doesn't stand out of it.
internal fun DrawScope.drawRefresh(ink: GlyphInk) {
    val unit = size.minDimension
    val middle = glyphPoint(x = 0.5f, y = 0.53f)
    val radius = unit * 0.33f
    val straight = unit * 0.05f
    val tip = Offset(
        x = middle.x + (radius + straight) * DIAGONAL,
        y = middle.y - (radius - straight) * DIAGONAL,
    )
    val circle = Path().apply {
        arcTo(
            rect = Rect(center = middle, radius = radius),
            startAngleDegrees = 20f,
            sweepAngleDegrees = 295f,
            forceMoveTo = true,
        )
        lineTo(x = tip.x, y = tip.y)
    }
    drawPath(
        path = circle,
        color = ink.color,
        style = Stroke(width = ink.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    val barb = unit * 0.2f
    glyphOutline(
        ink = ink,
        points = listOf(Offset(x = tip.x, y = tip.y - barb), tip, Offset(x = tip.x - barb, y = tip.y)),
    )
}
