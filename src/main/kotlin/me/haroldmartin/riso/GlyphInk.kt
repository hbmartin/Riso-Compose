package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

// Fractions of the canvas that the arrow, close and plus strokes span.
internal const val GLYPH_NEAR_EDGE = 0.2f
internal const val GLYPH_CENTER = 0.5f
internal const val GLYPH_FAR_EDGE = 0.8f

// What a glyph is drawn with: its color, and the width of its strokes in pixels.
internal data class GlyphInk(val color: Color, val strokeWidth: Float)

// A point of the canvas, from fractions of its width and height.
internal fun DrawScope.glyphPoint(x: Float, y: Float): Offset = Offset(x = size.width * x, y = size.height * y)

// A point at a distance from the center of the canvas. The angle starts at three o'clock and grows clockwise.
internal fun DrawScope.glyphPolar(radius: Float, degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    return Offset(x = center.x + radius * cos(radians).toFloat(), y = center.y + radius * sin(radians).toFloat())
}

internal fun DrawScope.glyphLine(ink: GlyphInk, start: Offset, end: Offset, cap: StrokeCap = StrokeCap.Round) {
    drawLine(color = ink.color, start = start, end = end, strokeWidth = ink.strokeWidth, cap = cap)
}

// One stroke through all the points, with round corners and ends.
internal fun DrawScope.glyphOutline(ink: GlyphInk, points: List<Offset>, isClosed: Boolean = false) {
    val path = Path()
    points.forEachIndexed { index, point ->
        if (index == 0) path.moveTo(x = point.x, y = point.y) else path.lineTo(x = point.x, y = point.y)
    }
    if (isClosed) path.close()
    drawPath(
        path = path,
        color = ink.color,
        style = Stroke(width = ink.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
