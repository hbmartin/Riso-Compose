// Fractions of the glyph canvas.
@file:Suppress("MagicNumber")

package me.haroldmartin.riso

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal fun DrawScope.drawPlay(ink: GlyphInk) {
    val triangle = Path().apply {
        moveTo(x = size.width * 0.25f, y = size.height * 0.12f)
        lineTo(x = size.width * 0.87f, y = center.y)
        lineTo(x = size.width * 0.25f, y = size.height * 0.88f)
        close()
    }
    drawPath(path = triangle, color = ink.color)
}

internal fun DrawScope.drawPause(ink: GlyphInk) {
    val bar = Size(width = size.width * 0.19f, height = size.height * 0.7f)
    drawRect(color = ink.color, topLeft = glyphPoint(x = 0.22f, y = 0.15f), size = bar)
    drawRect(color = ink.color, topLeft = glyphPoint(x = 0.59f, y = 0.15f), size = bar)
}

internal fun DrawScope.drawStop(ink: GlyphInk) {
    drawRect(color = ink.color, topLeft = glyphPoint(x = 0.17f, y = 0.17f), size = size * 0.66f)
}

internal fun DrawScope.drawShare(ink: GlyphInk) {
    val nodes = listOf(glyphPoint(x = 0.77f, y = 0.2f), glyphPoint(x = 0.2f, y = 0.5f), glyphPoint(x = 0.77f, y = 0.8f))
    glyphOutline(ink = ink, points = nodes)
    nodes.forEach { drawCircle(color = ink.color, radius = size.minDimension * 0.14f, center = it) }
}

internal fun DrawScope.drawClock(ink: GlyphInk) {
    drawCircle(color = ink.color, radius = size.minDimension * 0.4f, style = Stroke(ink.strokeWidth))
    glyphOutline(ink = ink, points = listOf(glyphPoint(x = 0.5f, y = 0.25f), center, glyphPoint(x = 0.68f, y = 0.61f)))
}

internal fun DrawScope.drawGlobe(ink: GlyphInk) {
    val stroke = Stroke(ink.strokeWidth)
    // The meridian and the equator come from the square the circle is drawn in, so they stay inside it when the
    // canvas isn't square.
    val side = size.minDimension
    val left = center.x - side / 2
    drawCircle(color = ink.color, radius = side * 0.4f, style = stroke)
    drawOval(
        color = ink.color,
        topLeft = Offset(x = left + side * 0.32f, y = center.y - side / 2 + side * 0.1f),
        size = Size(width = side * 0.36f, height = side * 0.8f),
        style = stroke,
    )
    glyphLine(
        ink = ink,
        start = Offset(x = left + side * 0.1f, y = center.y),
        end = Offset(x = left + side * 0.9f, y = center.y),
    )
}
