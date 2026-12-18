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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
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
 * An outlined button with no ripple or elevation. Focus is shown with a strong, accent-colored outline.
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
@Suppress("LongParameterList")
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
    var isFocused by remember { mutableStateOf(false) }
    val colors = RisoTheme.colors
    val shape = RisoTheme.shapes.control
    val borderWidth = when {
        isFocused -> RisoTheme.borders.strong
        emphasis == RisoButtonEmphasis.Strong -> RisoTheme.borders.strong
        else -> RisoTheme.borders.standard
    }
    val borderColor = when {
        !enabled -> colors.disabled
        isFocused -> colors.accent
        else -> colors.outline
    }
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
            .onFocusChanged { state -> isFocused = state.isFocused }
            .clip(shape)
            .background(colors.surface)
            .border(borderWidth, borderColor, shape)
            .risoClickable(enabled = enabled, role = role, onClick = onClick)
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
 * @param modifier The modifier applied to the button. Add a content description here.
 * @param enabled Whether the button can be clicked.
 * @param content The button's glyph or symbol.
 */
@Composable
@NonRestartableComposable
public fun RisoIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    RisoButton(
        onClick = onClick,
        modifier = modifier.sizeIn(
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
 * Underlined text that acts as a button.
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
            .sizeIn(minHeight = RisoTheme.layout.minimumTouchTarget)
            .risoClickable(enabled = enabled, role = Role.Button, onClick = onClick),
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
