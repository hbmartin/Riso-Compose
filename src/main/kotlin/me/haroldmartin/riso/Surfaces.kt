package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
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
    SurfaceContent(
        modifier = modifier.surfaceStyle(
            shape = shape,
            fill = backgroundColor,
            outline = borderColor,
            borderWidth = borderWidth,
        ),
        contentColor = contentColor,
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

/**
 * An outlined card that can be clicked across its surface. Keyboard and D-pad focus draw a static ring
 * inside the card. Interactive children keep their own actions.
 *
 * @param onClick Called when the card is clicked.
 * @param modifier The modifier applied to the card.
 * @param enabled Whether the card itself can be clicked.
 * @param borderWidth The outline width.
 * @param content The card's content, with room around it for the focus ring.
 */
@Composable
public fun RisoCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderWidth: Dp = RisoTheme.borders.standard,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = RisoTheme.colors
    val shape = RisoTheme.shapes.surface
    val borders = RisoTheme.borders
    val touchTarget = RisoTheme.layout.minimumTouchTarget
    val padding = maxOf(a = RisoTheme.spacing.medium, b = borders.outlineRingInset(borderWidth) + borders.ringDepth())
    val outlineColor = if (enabled) colors.outline else colors.disabled
    SurfaceContent(
        modifier = modifier
            .defaultMinSize(minWidth = touchTarget, minHeight = touchTarget)
            .risoClickable(
                enabled = enabled,
                role = Role.Button,
                outline = shape,
                outlineWidth = borderWidth,
                onClick = onClick,
            )
            .surfaceStyle(shape = shape, fill = colors.surface, outline = outlineColor, borderWidth = borderWidth)
            .padding(padding),
        contentColor = if (enabled) colors.content else colors.disabled,
        content = content,
    )
}

private fun Modifier.surfaceStyle(shape: Shape, fill: Color, outline: Color, borderWidth: Dp): Modifier =
    clip(shape).background(fill).border(borderWidth, outline, shape)

@Composable
private fun SurfaceContent(
    contentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}
