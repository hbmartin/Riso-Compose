package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields

/**
 * A month laid out as a calendar, for a view of your own: seven equal columns, one for each day of the week, and
 * always six weeks, so every month takes the same room and nothing around it moves when the month changes. The grid
 * places the days and you draw them, with [RisoDayCell] or anything else. To ask for a date, use [RisoDatePicker],
 * which is built on this.
 *
 * With a fixed height, such as from `Modifier.fillMaxHeight()` or a `weight`, the six weeks share it equally and
 * each day gets exactly its place, so a month fills a window. Without one, each week is as tall as its tallest day,
 * and a shorter day sits at the top of its week. The grid doesn't scroll: a month that can be taller than its room
 * needs a fixed height or a scrolling container.
 *
 * ```
 * RisoMonthGrid(month = month, modifier = Modifier.fillMaxSize(), showWeekNumbers = true) { day ->
 *     RisoDayCell(
 *         date = day,
 *         onClick = { onDayClick(day) },
 *         selected = day == selectedDay,
 *         today = day == today,
 *     ) {
 *         events(day).forEach { event -> Text(text = event.title, maxLines = 1) }
 *     }
 * }
 * ```
 *
 * The weekday names, the numerals and the week numbers follow the device's language and region. Accessibility
 * services hear each weekday's full name, and "Week 12" for a week's number.
 *
 * @param month The month to show.
 * @param modifier The modifier applied to the grid.
 * @param firstDayOfWeek The day each week starts on, or `null` for the one the device's region uses.
 * @param showWeekdayNames Whether a row of the weekdays' narrow names stands above the days.
 * @param showWeekNumbers Whether each week's number in its year stands before it, in a narrow column of its own. The
 * region decides which week is the year's first.
 * @param showAdjacentDays Whether the days of the months before and after that fall in the six weeks are drawn too.
 * [dayContent] gets them like any other day: compare a day's month with [month], and pass the answer to
 * [RisoDayCell] as `adjacent` to have its number in gray. Without them their places stay empty, and so does the
 * number of a week that has no day of [month].
 * @param dayContent Draws one day. It gets exactly the width of a column, and the least height a week has to share.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoMonthGrid(
    month: YearMonth,
    modifier: Modifier = Modifier,
    firstDayOfWeek: DayOfWeek? = null,
    showWeekdayNames: Boolean = true,
    showWeekNumbers: Boolean = false,
    showAdjacentDays: Boolean = false,
    dayContent: @Composable (LocalDate) -> Unit,
) {
    val text = rememberCalendarText()
    val weekStart = firstDayOfWeek ?: text.firstDayOfWeek
    val firstShown = remember(month, weekStart) { firstDayShown(month = month, firstDayOfWeek = weekStart) }
    val column = RisoTheme.layout.minimumTouchTarget
    // A month's days are in the first weeks shown: the first week has the first day.
    val weeksWithDays = if (showAdjacentDays) {
        WEEKS_SHOWN
    } else {
        (0 until WEEKS_SHOWN).count { week ->
            hasDayOf(month = month, weekFrom = firstShown.plusDays(week.toLong() * DAYS_IN_WEEK))
        }
    }
    val policy = remember(showWeekdayNames, showWeekNumbers, column, weeksWithDays) {
        MonthGridMeasurePolicy(
            hasNames = showWeekdayNames,
            hasWeekNumbers = showWeekNumbers,
            unboundedColumn = column,
            weeksWithDays = weeksWithDays,
        )
    }
    Layout(
        content = {
            if (showWeekdayNames) WeekdayNames(text = text, firstDayOfWeek = weekStart)
            if (showWeekNumbers) {
                WeekNumbers(
                    // A week with no day to draw has no number either.
                    firstDays = List(WEEKS_SHOWN) { week ->
                        firstShown.plusDays(week.toLong() * DAYS_IN_WEEK).takeIf { week < weeksWithDays }
                    },
                    firstDayOfWeek = weekStart,
                    text = text,
                )
            }
            repeat(WEEKS_SHOWN * DAYS_IN_WEEK) { index ->
                val day = firstShown.plusDays(index.toLong())
                key(day) {
                    // One place for the policy to measure, whatever the caller draws in it.
                    Box(propagateMinConstraints = true) {
                        if (showAdjacentDays || YearMonth.from(day) == month) dayContent(day)
                    }
                }
            }
        },
        modifier = modifier,
        measurePolicy = policy,
    )
}

// The first day of the six weeks a month is shown in, which belongs to the month before unless the month starts a
// week.
internal fun firstDayShown(month: YearMonth, firstDayOfWeek: DayOfWeek): LocalDate {
    val first = month.atDay(1)
    return first.minusDays((first.dayOfWeek.value - firstDayOfWeek.value).mod(DAYS_IN_WEEK).toLong())
}

// The days of a month in rows of a week. The places before the first day and after the last are empty.
internal fun monthGrid(month: YearMonth, firstDayOfWeek: DayOfWeek): List<LocalDate?> {
    val firstShown = firstDayShown(month = month, firstDayOfWeek = firstDayOfWeek)
    return List(WEEKS_SHOWN * DAYS_IN_WEEK) { index ->
        firstShown.plusDays(index.toLong()).takeIf { day -> YearMonth.from(day) == month }
    }
}

// Whether the week that starts on a day has a day of the month. Its first or its last day is one if any is.
private fun hasDayOf(month: YearMonth, weekFrom: LocalDate): Boolean =
    YearMonth.from(weekFrom) == month || YearMonth.from(weekFrom.plusDays(DAYS_IN_WEEK - 1L)) == month

// The number in its year of the week a day is in, for weeks that start on the given day. The region decides how many
// days of a week must fall in a year for it to be the year's first.
private fun CalendarText.weekOfYear(day: LocalDate, firstDayOfWeek: DayOfWeek): Int =
    day.get(WeekFields.of(firstDayOfWeek, daysInFirstWeek).weekOfWeekBasedYear())

@Composable
private fun WeekdayNames(text: CalendarText, firstDayOfWeek: DayOfWeek) {
    repeat(DAYS_IN_WEEK) { index ->
        val day = firstDayOfWeek + index.toLong()
        val name = text.fullDay(day)
        Text(
            text = text.narrowDay(day),
            modifier = Modifier.semantics { contentDescription = name },
            textAlign = TextAlign.Center,
            softWrap = false,
            maxLines = 1,
            style = RisoTheme.typography.supporting,
        )
    }
}

// One place for each of the six weeks, so the policy can count on them, with a number where the week has a first day.
@Composable
private fun WeekNumbers(firstDays: List<LocalDate?>, firstDayOfWeek: DayOfWeek, text: CalendarText) {
    firstDays.forEach { first ->
        if (first == null) {
            Box {}
        } else {
            val number = text.number(text.weekOfYear(day = first, firstDayOfWeek = firstDayOfWeek))
            val name = stringResource(R.string.riso_week_named, number)
            Text(
                text = number,
                modifier = Modifier
                    .semantics { contentDescription = name }
                    .padding(horizontal = RisoTheme.spacing.extraSmall),
                textAlign = TextAlign.Center,
                softWrap = false,
                maxLines = 1,
                style = RisoTheme.typography.supporting,
            )
        }
    }
}
