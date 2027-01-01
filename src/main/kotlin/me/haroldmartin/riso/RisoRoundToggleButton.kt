package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight

/**
 * A circular toggle for a short label or icon. A checked toggle is filled and its content inverted.
 * Supply a full accessible name even when the content is one initial. Use [RisoToggleButton] for longer text.
 * Give groups room to wrap so every target can keep its minimum size.
 *
 * @param checked Whether the button is on.
 * @param onCheckedChange Called with the new value when the button is clicked.
 * @param contentDescription What accessibility services announce in place of the label, such as the day's whole name.
 * An initial alone doesn't tell Tuesday from Thursday.
 * @param modifier The modifier applied to the button.
 * @param enabled Whether the button can be clicked.
 * @param content A short label or decorative icon.
 */
@Composable
public fun RisoRoundToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    require(contentDescription.isNotBlank()) { "A round toggle needs an accessible name" }
    val target = RisoTheme.layout.minimumTouchTarget
    Box(
        modifier = modifier
            .sizeIn(minWidth = target, minHeight = target)
            .risoClickable(enabled = enabled, role = Role.Checkbox) { onCheckedChange(!checked) }
            .semantics {
                this.contentDescription = contentDescription
                toggleableState = ToggleableState(checked)
                if (!enabled) disabled()
            }
            .ringSpace(),
        contentAlignment = Alignment.Center,
    ) {
        Disc(isFilled = checked, enabled = enabled, content = content)
    }
}

@Composable
private fun Disc(isFilled: Boolean, enabled: Boolean, content: @Composable BoxScope.() -> Unit) {
    val colors = RisoTheme.colors
    val mark = if (enabled) colors.content else colors.disabled
    val style = LocalTextStyle.current.merge(other = RisoTheme.typography.label)
    Box(
        modifier = Modifier
            .widthIn(max = RisoTheme.layout.minimumTouchTarget - RisoTheme.borders.ringDepth() * 2)
            .fillMaxWidth()
            .aspectRatio(ratio = 1f)
            .background(color = if (isFilled) mark else colors.surface, shape = CircleShape)
            .border(
                width = RisoTheme.borders.standard,
                color = if (enabled) colors.outline else colors.disabled,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (isFilled) colors.background else mark,
            LocalTextStyle provides if (isFilled) style.copy(fontWeight = FontWeight.Bold) else style,
        ) {
            // The outer control supplies the full accessible name.
            Box(modifier = Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center, content = content)
        }
    }
}
