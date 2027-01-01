package me.haroldmartin.riso

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp

/**
 * Draws a [RisoGlyphKind] mark without any semantics, so callers describe it on the control that contains it.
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
    glyph: RisoGlyphKind,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    strokeWidth: Dp = RisoTheme.borders.strong,
) {
    Canvas(modifier = modifier.size(RisoTheme.layout.glyphSize)) {
        drawGlyph(glyph = glyph, ink = GlyphInk(color = color, strokeWidth = strokeWidth.toPx()))
    }
}

// One branch for each glyph, so the compiler says when a new one has no drawing.
@Suppress("CyclomaticComplexMethod")
private fun DrawScope.drawGlyph(glyph: RisoGlyphKind, ink: GlyphInk) {
    when (glyph) {
        RisoGlyphKind.ArrowUp -> drawArrow(ink = ink, tip = ARROW_TOP)
        RisoGlyphKind.ArrowDown -> drawArrow(ink = ink, tip = ARROW_BOTTOM)
        RisoGlyphKind.ArrowBack -> drawArrow(ink = ink, tip = arrowSideTip(isStart = true))
        RisoGlyphKind.ArrowForward -> drawArrow(ink = ink, tip = arrowSideTip(isStart = false))
        RisoGlyphKind.Close -> drawClose(ink)
        RisoGlyphKind.Check -> drawCheck(ink)
        RisoGlyphKind.DisclosureCollapsed -> drawDisclosure(color = ink.color, isExpanded = false)
        RisoGlyphKind.DisclosureExpanded -> drawDisclosure(color = ink.color, isExpanded = true)
        RisoGlyphKind.Error -> drawError(ink)
        RisoGlyphKind.Ellipsis -> drawEllipsis(ink.color)
        RisoGlyphKind.Plus -> drawPlus(ink)
        RisoGlyphKind.Search -> drawSearch(ink)
        RisoGlyphKind.Settings -> drawSettings(ink)
        RisoGlyphKind.Calendar -> drawCalendar(ink)
        RisoGlyphKind.Edit -> drawEdit(ink)
        RisoGlyphKind.Delete -> drawDelete(ink)
        RisoGlyphKind.Play -> drawPlay(ink)
        RisoGlyphKind.Pause -> drawPause(ink)
        RisoGlyphKind.Stop -> drawStop(ink)
        RisoGlyphKind.Share -> drawShare(ink)
        RisoGlyphKind.Clock -> drawClock(ink)
        RisoGlyphKind.Globe -> drawGlobe(ink)
        RisoGlyphKind.Refresh -> drawRefresh(ink)
    }
}
