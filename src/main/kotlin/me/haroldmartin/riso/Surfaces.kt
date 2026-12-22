package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
 * An outlined card that can be clicked across its surface. Keyboard and D-pad focus draw a static focus ring inside
 * the card.
 *
 * Unlike the passive [RisoCard] overload, this overload applies [contentPadding] internally so content clears the
 * outline and focus ring by default. Merging interactive children (such as [RisoButton]) keep their own click actions,
 * while callers own child enabled states when disabling the card; prefer the passive [RisoCard] for complex
 * multi-control layouts.
 *
 * @param onClick Called when the card is clicked.
 * @param modifier The modifier applied to the card.
 * @param enabled Whether the card itself can be clicked.
 * @param borderWidth The outline width. Pass `0.dp` or [Dp.Unspecified] to omit the outline.
 * @param contentPadding The padding around [content]. Defaults to at least [RisoSpacing.medium] and enough room for
 * the outline and focus ring, including where [RisoShapes.surface] has large corners of a fixed size. Corners sized as
 * a percentage don't add to it, so pass more padding if the ring touches content near them.
 * @param content The card's content.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderWidth: Dp = RisoTheme.borders.standard,
    contentPadding: PaddingValues = PaddingValues(
        maxOf(
            a = RisoTheme.spacing.medium,
            b = RisoTheme.borders.ringClearance(
                shape = RisoTheme.shapes.surface,
                outlineWidth = borderWidth,
                density = LocalDensity.current,
            ),
        ),
    ),
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = RisoTheme.colors
    val shape = RisoTheme.shapes.surface
    val touchTarget = RisoTheme.layout.minimumTouchTarget
    val outlineColor = if (enabled) colors.outline else colors.disabled
    SurfaceContent(
        modifier = modifier
            .sizeIn(minWidth = touchTarget, minHeight = touchTarget)
            .risoClickable(
                enabled = enabled,
                role = Role.Button,
                outline = shape,
                outlineWidth = borderWidth,
                onClick = onClick,
            )
            .surfaceStyle(
                shape = shape,
                fill = colors.surface,
                outline = outlineColor,
                // Dp.Hairline equals 0.dp and would draw a 1px outline.
                borderWidth = if (borderWidth > 0.dp) borderWidth else Dp.Unspecified,
            )
            .padding(contentPadding),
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
