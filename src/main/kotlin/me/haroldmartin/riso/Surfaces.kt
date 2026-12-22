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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

/**
 * An opaque, outlined container with no elevation or shadow. Text and glyphs inside it default to [contentColor].
 *
 * @param modifier The modifier applied to the surface.
 * @param shape The surface's corner shape.
 * @param backgroundColor The fill color.
 * @param contentColor The default color of text and glyphs inside the surface. Change it along with [backgroundColor]
 * so the content stays legible.
 * @param borderColor The outline color.
 * @param borderWidth The outline width. Pass [Dp.Hairline] (`0.dp`) for a 1px outline, or [Dp.Unspecified] to omit
 * the outline.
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
 * @param borderWidth The outline width. Pass [Dp.Hairline] (`0.dp`) for a 1px outline, or [Dp.Unspecified] to omit
 * the outline.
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
 * @param borderWidth The outline width. Pass [Dp.Hairline] (`0.dp`) for a 1px outline, or [Dp.Unspecified] to omit
 * the outline. The focus ring stays inset from the card's shape even when the outline is omitted.
 * @param contentPadding The padding around [content], or `null` for the default. Defaults to at least
 * [RisoSpacing.medium] and enough room on all four sides for the outline and focus ring, clamped to the card's bounded
 * size when [RisoShapes.surface] has large fixed corners. The top and bottom follow the card's own height, so on a
 * short wrap-content card they can be smaller than the sides. Percentage corners add clearance when both axes have
 * fixed sizes; on wrap-content or unbounded cards, or with one cut corner larger than half the card, pass explicit
 * padding if the ring touches content near them.
 * @param content The card's content.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderWidth: Dp = RisoTheme.borders.standard,
    contentPadding: PaddingValues? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = RisoTheme.colors
    val shape = RisoTheme.shapes.surface
    val touchTarget = RisoTheme.layout.minimumTouchTarget
    val outlineColor = if (enabled) colors.outline else colors.disabled
    val paddingModifier = if (contentPadding != null) {
        Modifier.padding(contentPadding)
    } else {
        Modifier.ringClearancePadding(
            minimumPadding = RisoTheme.spacing.medium,
            shape = shape,
            outlineWidth = borderWidth,
        )
    }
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
                borderWidth = borderWidth,
            )
            .then(paddingModifier),
        contentColor = if (enabled) colors.content else colors.disabled,
        content = content,
    )
}

private fun Modifier.surfaceStyle(shape: Shape, fill: Color, outline: Color, borderWidth: Dp): Modifier {
    val outlined = if (borderWidth.isSpecified && borderWidth >= 0.dp) {
        Modifier.border(borderWidth, outline, shape)
    } else {
        Modifier
    }
    return clip(shape).background(fill).then(outlined)
}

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
