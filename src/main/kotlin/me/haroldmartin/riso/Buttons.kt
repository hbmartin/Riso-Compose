@file:Suppress("MatchingDeclarationName")

package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/** The visual weight of a [RisoButton]. */
public enum class RisoButtonEmphasis {
    /** A standard outline and label. */
    Standard,

    /** A strong outline and bold label, for the primary action. */
    Strong,
}

/**
 * An outlined button with no ripple or elevation. Keyboard and D-pad focus is shown with a separate focus ring inside
 * the outline, so it stays distinct from [RisoButtonEmphasis.Strong].
 *
 * @param onClick Called when the button is clicked.
 * @param modifier The modifier applied to the button.
 * @param enabled Whether the button can be clicked.
 * @param role The accessibility role announced for the button.
 * @param emphasis The button's visual weight.
 * @param contentPadding The padding around [content].
 * @param content The button's label, which inherits the button's content color and label style.
 */
@Composable
public fun RisoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.Button,
    emphasis: RisoButtonEmphasis = RisoButtonEmphasis.Standard,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = RisoTheme.spacing.medium,
        vertical = RisoTheme.spacing.small,
    ),
    content: @Composable RowScope.() -> Unit,
) {
    RisoButtonBody(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        isFocusKept = enabled,
        role = role,
        emphasis = emphasis,
        contentPadding = contentPadding,
        content = content,
    )
}

// A button that can keep its place in the focus order while it has nothing to do: it looks disabled, says so and
// ignores clicks. A key that turns itself off when it's pressed, as a keypad's does, would otherwise drop the focus
// it has, and a D-pad starts again from the top of the screen.
@Composable
internal fun RisoButtonBody(
    onClick: () -> Unit,
    enabled: Boolean,
    isFocusKept: Boolean,
    modifier: Modifier = Modifier,
    role: Role = Role.Button,
    emphasis: RisoButtonEmphasis = RisoButtonEmphasis.Standard,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = RisoTheme.spacing.medium,
        vertical = RisoTheme.spacing.small,
    ),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = RisoTheme.colors
    val shape = RisoTheme.shapes.control
    val isIdle = isFocusKept && !enabled
    val borderWidth = when (emphasis) {
        RisoButtonEmphasis.Strong -> RisoTheme.borders.strong
        RisoButtonEmphasis.Standard -> RisoTheme.borders.standard
    }
    val borderColor = if (enabled) colors.outline else colors.disabled
    val contentColor = if (enabled) colors.content else colors.disabled
    val textStyle = if (emphasis == RisoButtonEmphasis.Strong) {
        RisoTheme.typography.label.copy(fontWeight = FontWeight.Bold)
    } else {
        RisoTheme.typography.label
    }

    Row(
        modifier = modifier
            .defaultMinSize(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(
                enabled = enabled || isFocusKept,
                role = role,
                outline = shape,
                onClick = { if (enabled) onClick() },
            )
            .semantics { if (isIdle) disabled() }
            .clip(shape)
            .background(colors.surface)
            .border(borderWidth, borderColor, shape)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            ProvideTextStyle(value = textStyle, content = { content() })
        }
    }
}

/**
 * A compact [RisoButton] sized to the minimum touch target, for a glyph or short symbol.
 *
 * @param onClick Called when the button is clicked.
 * @param contentDescription Describes the button's action to accessibility services, or `null` when [content] already
 * does, for example with text.
 * @param modifier The modifier applied to the button.
 * @param enabled Whether the button can be clicked.
 * @param content The button's glyph or symbol.
 */
@Composable
@NonRestartableComposable
public fun RisoIconButton(
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val described = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    RisoButton(
        onClick = onClick,
        modifier = described.sizeIn(
            minWidth = RisoTheme.layout.minimumTouchTarget,
            minHeight = RisoTheme.layout.minimumTouchTarget,
        ),
        enabled = enabled,
        contentPadding = PaddingValues(RisoTheme.spacing.small),
        content = content,
    )
}

/**
 * A strongly emphasized [RisoButton] for a screen's floating action.
 *
 * @param onClick Called when the button is clicked.
 * @param modifier The modifier applied to the button.
 * @param content The button's label.
 */
@Composable
@NonRestartableComposable
public fun RisoFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    RisoButton(
        onClick = onClick,
        modifier = modifier,
        emphasis = RisoButtonEmphasis.Strong,
        content = content,
    )
}

/**
 * Underlined text that acts as a button. The link is at least the minimum touch target wide and tall, with short text
 * centered in it. The text wraps inside the focus ring when its height permits. If wrapping would clip the last line,
 * the link uses its full width and the ring may overlap the text.
 *
 * @param text The link text.
 * @param onClick Called when the link is clicked.
 * @param modifier The modifier applied to the link.
 * @param enabled Whether the link can be clicked.
 * @param color The text color.
 */
@Composable
public fun RisoLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = if (enabled) RisoTheme.colors.content else RisoTheme.colors.disabled,
) {
    Row(
        modifier = modifier
            .sizeIn(
                minWidth = RisoTheme.layout.minimumTouchTarget,
                minHeight = RisoTheme.layout.minimumTouchTarget,
            )
            .risoClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .ringSpace(horizontalSpace = HorizontalRingSpace.WrappingText),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = color,
            style = RisoTheme.typography.body,
            textDecoration = TextDecoration.Underline,
        )
    }
}
