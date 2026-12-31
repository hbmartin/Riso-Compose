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
 * A round button that is on or off, for a label of one or two letters: the initials of the days an alarm repeats on.
 * When checked it is filled, as a selected day in a [RisoDatePicker] is, and its label is bold. For longer labels use
 * [RisoToggleButton].
 *
 * The disc is [RisoLayoutTokens.dayButtonSize] wide and the button around it at least
 * [RisoLayoutTokens.minimumTouchTarget] high and, unless its parent leaves less, wide. Give the seven days of a week
 * the same weight in a `Row` and they fit on a phone, where the discs shrink with the row when they have to.
 *
 * ```
 * Row {
 *     DayOfWeek.entries.forEach { day ->
 *         RisoDayButton(
 *             checked = day in days,
 *             onCheckedChange = { isOn -> days = if (isOn) days + day else days - day },
 *             contentDescription = day.getDisplayName(TextStyle.FULL_STANDALONE, locale),
 *             modifier = Modifier.weight(1f),
 *         ) { Text(day.getDisplayName(TextStyle.NARROW_STANDALONE, locale)) }
 *     }
 * }
 * ```
 *
 * @param checked Whether the button is on.
 * @param onCheckedChange Called with the new value when the button is clicked.
 * @param contentDescription What accessibility services announce in place of the label, such as the day's whole name.
 * An initial alone doesn't tell Tuesday from Thursday.
 * @param modifier The modifier applied to the button.
 * @param enabled Whether the button can be clicked.
 * @param content The button's label.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoDayButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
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
            .widthIn(max = RisoTheme.layout.dayButtonSize)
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
            // The button's description names the day. The letter would be read beside it, not in its place.
            Box(modifier = Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center, content = content)
        }
    }
}
