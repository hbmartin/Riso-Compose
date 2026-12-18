package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * An opaque, outlined container with no elevation or shadow. Text and glyphs inside it default to [contentColor].
 *
 * @param modifier The modifier applied to the surface.
 * @param shape The surface's corner shape.
 * @param backgroundColor The fill color.
 * @param contentColor The default color of text and glyphs inside the surface. Change it along with [backgroundColor]
 * so the content stays legible.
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
    contentColor: Color = RisoTheme.colors.content,
    borderColor: Color = RisoTheme.colors.outline,
    borderWidth: Dp = RisoTheme.borders.standard,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(borderWidth, borderColor, shape),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalRisoBackdrop provides backgroundColor.paintedOver(LocalRisoBackdrop.current),
        ) {
            content()
        }
    }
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

// The color Riso painted behind the current content, or unspecified where that's unknown, as on a host's own
// background. A focus ring on a control that paints no fill checks its contrast against it. Internal, so only Riso's
// own containers set it.
@Suppress("CompositionLocalAllowlist")
internal val LocalRisoBackdrop = compositionLocalOf { Color.Unspecified }

// Gives content the backdrop a container paints behind it: its fill, over whatever was behind the container.
@Composable
internal fun ProvideRisoBackdrop(fill: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRisoBackdrop provides fill.paintedOver(LocalRisoBackdrop.current), content = content)
}
