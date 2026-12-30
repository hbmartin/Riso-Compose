package me.haroldmartin.riso

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * A month of days, one tap each, with buttons for the months before and after. Every month takes the same height, so
 * nothing around the calendar moves when the month changes, and only the calendar redraws.
 *
 * The chosen day is filled and today is outlined. The first day of the week, the names and the numerals follow the
 * device's language and region. Accessibility services hear each day's full date. For a month that shows more than
 * its days' numbers, build on [RisoMonthGrid] and [RisoDayCell], as this does.
 *
 * To ask for a date, put it in a [RisoPickerDialog]. Keep a draft of the date in the caller and take it over when the
 * user confirms, so that canceling changes nothing. In less height than it needs, it scrolls. See `TodosExample.kt` in
 * the showcase module for a complete working date dialog.
 *
 * ```
 * var draft by rememberSaveable { mutableStateOf(dueDate) }
 * RisoPickerDialog(
 *     onDismissRequest = onClose,
 *     title = "Due date",
 *     primaryPane = { RisoDatePicker(date = draft, onDateChange = { draft = it }) },
 *     dismiss = RisoPickerAction(label = "Cancel", onClick = onClose),
 *     confirm = RisoPickerAction(label = "Set", onClick = { onConfirm(draft) }, enabled = draft != null),
 * )
 * ```
 *
 * @param date The chosen day, or `null` when none is chosen yet.
 * @param onDateChange Called with the day the user clicks.
 * @param month The month to show.
 * @param onMonthChange Called with the month before or after [month] when its button is clicked.
 * @param modifier The modifier applied to the calendar.
 * @param today The day to outline.
 * @param minDate The first day that can be chosen, or `null` for no limit. Earlier days are struck through, and the
 * previous month button stops at its month.
 * @param maxDate The last day that can be chosen, or `null` for no limit. Later days are struck through, and the next
 * month button stops at its month.
 * @param firstDayOfWeek The day each week starts on, or `null` for the one the device's region uses.
 * @param paging How the calendar moves by pages when it's taller than the height it's given.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoDatePicker(
    date: LocalDate?,
    onDateChange: (LocalDate) -> Unit,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    minDate: LocalDate? = null,
    maxDate: LocalDate? = null,
    firstDayOfWeek: DayOfWeek? = null,
    paging: RisoPaging = RisoPaging(),
) {
    val text = rememberCalendarText()
    Column(modifier = modifier.scrollWithinBoundedHeight(state = rememberScrollState(), paging = paging)) {
        MonthHeader(
            month = month,
            onMonthChange = onMonthChange,
            hasPrevious = minDate == null || month > YearMonth.from(minDate),
            hasNext = maxDate == null || month < YearMonth.from(maxDate),
            text = text,
        )
        RisoMonthGrid(month = month, modifier = Modifier.selectableGroup(), firstDayOfWeek = firstDayOfWeek) { day ->
            RisoDayCell(
                date = day,
                onClick = { onDateChange(day) },
                selected = day == date,
                today = day == today,
                enabled = (minDate == null || day >= minDate) && (maxDate == null || day <= maxDate),
            )
        }
    }
}

/**
 * A [RisoDatePicker] that keeps track of the month it shows. It starts at [date]'s month, or [today]'s when no day is
 * chosen, and moves there again when the caller changes [date] to a day in another month.
 *
 * @param date The chosen day, or `null` when none is chosen yet.
 * @param onDateChange Called with the day the user clicks.
 * @param modifier The modifier applied to the calendar.
 * @param today The day to outline.
 * @param minDate The first day that can be chosen, or `null` for no limit. Earlier days are struck through, and the
 * previous month button stops at its month.
 * @param maxDate The last day that can be chosen, or `null` for no limit. Later days are struck through, and the next
 * month button stops at its month.
 * @param firstDayOfWeek The day each week starts on, or `null` for the one the device's region uses.
 * @param paging How the calendar moves by pages when it's taller than the height it's given.
 */
@Composable
@Suppress("LongParameterList")
public fun RisoDatePicker(
    date: LocalDate?,
    onDateChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
    minDate: LocalDate? = null,
    maxDate: LocalDate? = null,
    firstDayOfWeek: DayOfWeek? = null,
    paging: RisoPaging = RisoPaging(),
) {
    var month by rememberSaveable(date) { mutableStateOf(YearMonth.from(date ?: today)) }
    RisoDatePicker(
        date = date,
        onDateChange = onDateChange,
        month = month,
        onMonthChange = { month = it },
        modifier = modifier,
        today = today,
        minDate = minDate,
        maxDate = maxDate,
        firstDayOfWeek = firstDayOfWeek,
        paging = paging,
    )
}

@Composable
private fun MonthHeader(
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    hasPrevious: Boolean,
    hasNext: Boolean,
    text: CalendarText,
) {
    val previousFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    var isPreviousFocused by remember { mutableStateOf(false) }
    var isNextFocused by remember { mutableStateOf(false) }
    val longestMonth = remember(text, month.year) { text.longestMonth(month.year) }

    // Keep focus on the remaining enabled month button when reaching a limit disables the focused one.
    if (isNextFocused && !hasNext && hasPrevious) {
        SideEffect { previousFocus.requestFocus() }
    } else if (isPreviousFocused && !hasPrevious && hasNext) {
        SideEffect { nextFocus.requestFocus() }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RisoIconButton(
            onClick = { onMonthChange(month.minusMonths(1)) },
            contentDescription = stringResource(R.string.riso_previous_month),
            modifier = Modifier
                .focusRequester(previousFocus)
                .onFocusChanged { isPreviousFocused = it.isFocused },
            enabled = hasPrevious,
        ) { RisoGlyph(glyph = RisoGlyphKind.ArrowBack) }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            // Room for the longest name, so a name that wraps doesn't move the days.
            MonthTitle(title = longestMonth, modifier = Modifier.alpha(0f).clearAndSetSemantics {})
            MonthTitle(
                title = text.month(month),
                // The buttons don't announce the month they turn to.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        RisoIconButton(
            onClick = { onMonthChange(month.plusMonths(1)) },
            contentDescription = stringResource(R.string.riso_next_month),
            modifier = Modifier
                .focusRequester(nextFocus)
                .onFocusChanged { isNextFocused = it.isFocused },
            enabled = hasNext,
        ) { RisoGlyph(glyph = RisoGlyphKind.ArrowForward) }
    }
}

@Composable
private fun MonthTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        style = RisoTheme.typography.label,
    )
}
