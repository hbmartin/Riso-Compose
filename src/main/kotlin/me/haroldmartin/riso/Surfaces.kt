package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * An opaque, outlined container with no elevation or shadow.
 *
 * @param modifier The modifier applied to the surface.
 * @param shape The surface's corner shape.
 * @param backgroundColor The fill color.
 * @param borderColor The outline color.
 * @param borderWidth The outline width.
 * @param content The surface's content.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RisoTheme.shapes.surface,
    backgroundColor: Color = RisoTheme.colors.surface,
    borderColor: Color = RisoTheme.colors.outline,
    borderWidth: Dp = RisoTheme.borders.standard,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(borderWidth, borderColor, shape),
        content = content,
    )
}

/**
 * A [RisoSurface] with the default surface colors and shape.
 *
 * @param modifier The modifier applied to the card.
 * @param borderWidth The outline width.
 * @param content The card's content.
 */
@Composable
@NonRestartableComposable
public fun RisoCard(
    modifier: Modifier = Modifier,
    borderWidth: Dp = RisoTheme.borders.standard,
    content: @Composable BoxScope.() -> Unit,
) {
    RisoSurface(
        modifier = modifier,
        borderWidth = borderWidth,
        content = content,
    )
}
