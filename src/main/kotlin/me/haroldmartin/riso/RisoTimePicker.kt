package me.haroldmartin.riso

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private const val HOURS_IN_DAY = 24
private const val HOURS_IN_HALF_DAY = 12
private const val MINUTES_IN_HOUR = 60
private const val MINUTES_BETWEEN_CHOICES = 5
private const val GRID_COLUMNS = 6

/**
 * Hours and minutes, one tap each, under the time they add up to. The minutes are five apart, and the buttons beside
 * the time change it by one minute for those in between. There's nothing to drag or scroll through, so setting a time
 * takes two or three redraws.
 *
 * The device's setting decides between 24 hours and 12 with AM and PM unless [is24Hour] overrides it. Period labels,
 * formatting and numerals follow the device's locale. The caller owns the [time] value (and any separate draft value
 * inside a [RisoPickerDialog]); [onTimeChange] reports whole minutes without mutating state until the caller passes the
 * new [LocalTime] back. In less height than it needs, it scrolls.
 *
 * @param time The caller-owned current time. Its seconds aren't shown.
 * @param onTimeChange Called with the new time, in whole minutes.
 * @param modifier The modifier applied to the picker.
 * @param is24Hour Whether to show 24 hours instead of 12 with AM and PM. Defaults to the device's 24-hour setting.
 * @param paging How the picker moves by pages when it's taller than the height it's given.
 */
@Composable
public fun RisoTimePicker(
    time: LocalTime,
    onTimeChange: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    is24Hour: Boolean = DateFormat.is24HourFormat(LocalContext.current),
    paging: RisoPaging = RisoTheme.paging,
) {
    val text = rememberCalendarText()
    val minutes = time.truncatedTo(ChronoUnit.MINUTES)
    val minuteLabel = stringResource(R.string.riso_minute)
    Column(
        modifier = modifier.scrollWithinBoundedHeight(state = rememberScrollState(), paging = paging),
        verticalArrangement = Arrangement.spacedBy(RisoTheme.spacing.small),
    ) {
        StepperRow(
            value = text.time(time = time, is24Hour = is24Hour),
            decrease = StepperAction(
                description = stringResource(R.string.riso_decrease_named, minuteLabel),
                onClick = { onTimeChange(minutes.minusMinutes(1)) },
            ),
            increase = StepperAction(
                description = stringResource(R.string.riso_increase_named, minuteLabel),
                onClick = { onTimeChange(minutes.plusMinutes(1)) },
            ),
            style = RisoTheme.typography.heading,
        )
        HourChoices(time = minutes, onTimeChange = onTimeChange, is24Hour = is24Hour, text = text)
        LabeledGroup(label = minuteLabel, enabled = true) {
            ChoiceGrid(
                choices = (0 until MINUTES_IN_HOUR step MINUTES_BETWEEN_CHOICES).map { minute ->
                    val shown = text.paddedNumber(minute)
                    GridChoice(
                        key = minute,
                        text = shown,
                        description = stringResource(R.string.riso_minute_named, shown),
                        isSelected = minute == time.minute,
                    )
                },
                columns = GRID_COLUMNS,
                onClick = { index -> onTimeChange(minutes.withMinute(index * MINUTES_BETWEEN_CHOICES)) },
            )
        }
    }
}

@Composable
private fun HourChoices(time: LocalTime, onTimeChange: (LocalTime) -> Unit, is24Hour: Boolean, text: CalendarText) {
    // The first of the hours to choose from: noon in the afternoon half of a 12-hour day.
    val start = if (is24Hour) 0 else time.hour / HOURS_IN_HALF_DAY * HOURS_IN_HALF_DAY
    LabeledGroup(label = stringResource(R.string.riso_hour), enabled = true) {
        ChoiceGrid(
            choices = List(if (is24Hour) HOURS_IN_DAY else HOURS_IN_HALF_DAY) { index ->
                val shown = when {
                    is24Hour -> text.paddedNumber(index)
                    index == 0 -> text.number(HOURS_IN_HALF_DAY)
                    else -> text.number(index)
                }
                GridChoice(
                    key = index,
                    text = shown,
                    description = stringResource(R.string.riso_hour_named, shown),
                    isSelected = start + index == time.hour,
                )
            },
            columns = GRID_COLUMNS,
            onClick = { index -> onTimeChange(time.withHour(start + index)) },
        )
    }
    if (!is24Hour) {
        val halves = text.halvesOfDay()
        RisoSegmentedControl(
            options = halves.indices.toList(),
            selected = time.hour / HOURS_IN_HALF_DAY,
            onSelectionChange = { half ->
                onTimeChange(time.withHour(half * HOURS_IN_HALF_DAY + time.hour % HOURS_IN_HALF_DAY))
            },
        ) { half -> halves[half] }
    }
}
