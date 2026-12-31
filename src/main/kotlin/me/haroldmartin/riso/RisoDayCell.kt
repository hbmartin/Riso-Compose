package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import java.time.LocalDate

/**
 * One day of a month, for the days of a [RisoMonthGrid] or a week of your own. It draws the day's number: filled for
 * the chosen day, outlined for today, and struck through for a day that can't be chosen, since gray text alone could
 * pass for a rendering artifact.
 *
 * Without [content], the number fills the cell, as in [RisoDatePicker]. With it, the number stands in a box along
 * the top and [content] below, cut off where the cell ends. Give every day of a month the same of the two, with an
 * empty [content] for a day that has nothing to show, so the numbers line up. A cell is at least as tall and as wide
 * as a touch target unless its parent fixes its size, as a [RisoMonthGrid] fixes its width.
 *
 * Accessibility services hear the day's full date, whether it is today, and then what [content] says. With
 * [onClick], the day is one choice of the month's days, and they also hear whether it is the chosen one. A day that
 * only shows says so only when it is. Put the days of a month you can choose from in a parent with
 * `Modifier.selectableGroup()`.
 *
 * ```
 * RisoDayCell(date = day, onClick = { onDayClick(day) }, selected = day == selectedDay, today = day == today) {
 *     if (day in busyDays) RisoGlyph(glyph = RisoGlyphKind.Check)
 * }
 * ```
 *
 * @param date The day to draw.
 * @param modifier The modifier applied to the cell.
 * @param onClick Called when the day is clicked, or `null` for a day that only shows.
 * @param selected Whether this is the chosen day.
 * @param today Whether this day is today.
 * @param enabled Whether the day can be chosen. A day that can't be is struck through and doesn't respond.
 * @param adjacent Whether the day belongs to the month before or after the one it is shown with. Its number is gray
 * and nothing more: its place among the weeks already sets it apart, and its full date says which month it is in.
 * @param content What the day holds, below its number in a column, or `null` for a cell of the number alone.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoDayCell(
    date: LocalDate,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    today: Boolean = false,
    enabled: Boolean = true,
    adjacent: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val text = rememberCalendarText()
    val named = text.date(date)
    val description = if (today) stringResource(R.string.riso_today_named, named) else named
    val number = text.number(date.dayOfMonth)
    val look = ChoiceLook(isSelected = selected, isMarked = today, isEnabled = enabled, isFaint = adjacent)
    // The date belongs to the number and not to the cell, so accessibility services read the content after it.
    val described = Modifier.semantics { contentDescription = description }
    val touch = RisoTheme.layout.minimumTouchTarget
    val sized = modifier.sizeIn(minWidth = touch, minHeight = touch)
    val target = if (onClick == null) {
        sized.semantics(mergeDescendants = true) {}
    } else {
        sized.risoClickable(
            enabled = enabled,
            role = Role.RadioButton,
            // A number that fills the cell is the cell's outline. Around content the cell has none of its own.
            outline = if (content == null) RisoTheme.shapes.control else null,
            onClick = onClick,
        )
    }
    // "Not selected" is for a day that could be chosen, so a day that only shows says nothing unless it is chosen.
    val isChoice = onClick != null || selected
    val cell = target.semantics {
        if (isChoice) this.selected = selected
        if (!enabled) disabled()
    }
    if (content == null) {
        ChoiceMark(text = number, look = look, modifier = cell, textModifier = described)
    } else {
        // The room for the ring is there with or without a click, so both kinds of day line up in one week.
        Layout(
            content = {
                ChoiceMark(
                    text = number,
                    look = look,
                    modifier = Modifier.fillMaxWidth(),
                    textModifier = described,
                    verticalPadding = RisoTheme.spacing.extraSmall,
                )
                Column(modifier = Modifier.clipToBounds(), content = content)
            },
            modifier = cell.ringSpace(horizontalSpace = HorizontalRingSpace.Reserved),
            measurePolicy = DayCellMeasurePolicy,
        )
    }
}

// The number along the top, and the content in whatever height is left below it, as wide as the number. A Column
// can't do this: with no limit on its height, it gives a weighted child only what its least height leaves over.
// Both are as wide as the cell, so the default intrinsic sizes measure them as this does.
private object DayCellMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val (numberBox, contentBox) = twoSlots(measurables)
        val number = numberBox.measure(constraints.copy(minHeight = 0))
        val left = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - number.height).coerceAtLeast(minimumValue = 0)
        } else {
            Constraints.Infinity
        }
        val content = contentBox.measure(
            Constraints(minWidth = number.width, maxWidth = number.width, minHeight = 0, maxHeight = left),
        )
        val height = constraints.constrainHeight(layoutSize(total = number.height.toLong() + content.height))
        return layout(width = constraints.constrainWidth(number.width), height = height) {
            number.placeRelative(x = 0, y = 0)
            content.placeRelative(x = 0, y = number.height)
        }
    }
}
