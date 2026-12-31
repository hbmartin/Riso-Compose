package me.haroldmartin.riso

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import java.text.DateFormatSymbols
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

private const val MONTH_SKELETON = "yMMMM"
private const val TIME_24_SKELETON = "Hm"
private const val TIME_12_SKELETON = "hm"

// The names, numerals and patterns dates and times are written with in one language and region.
@Stable
internal class CalendarText(val region: Locale) {
    val firstDayOfWeek: DayOfWeek = WeekFields.of(region).firstDayOfWeek

    // How many days of a week must fall in a year for it to be the year's first week: four in most of Europe.
    val daysInFirstWeek: Int = WeekFields.of(region).minimalDaysInFirstWeek

    private val fullDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).localized()
    private val monthTitle = pattern(MONTH_SKELETON)
    private val time24 = pattern(TIME_24_SKELETON)
    private val time12 = pattern(TIME_12_SKELETON)
    private val halves = DateFormatSymbols.getInstance(region).amPmStrings.toList()
    private val numbers = NumberFormat.getIntegerInstance(region).apply { isGroupingUsed = false }
    private val twoDigits = NumberFormat.getIntegerInstance(region).apply {
        isGroupingUsed = false
        minimumIntegerDigits = 2
    }

    // "24". Every composition in the process shares this object, and a NumberFormat, unlike the formatters of dates
    // here, isn't safe for two threads to use at once.
    fun number(value: Int): String = synchronized(numbers) { numbers.format(value.toLong()) }

    // "05"
    fun paddedNumber(value: Int): String = synchronized(twoDigits) { twoDigits.format(value.toLong()) }

    // "Thursday, December 24, 2026"
    fun date(date: LocalDate): String = fullDate.format(date)

    // "December 2026", with the month in the form it takes without a day.
    fun month(month: YearMonth): String = monthTitle.format(month)

    // The longest title a month of that year has.
    fun longestMonth(year: Int): String =
        Month.entries.map { month -> month(YearMonth.of(year, month)) }.maxByOrNull { it.length }.orEmpty()

    // "T"
    fun narrowDay(day: DayOfWeek): String = day.getDisplayName(TextStyle.NARROW_STANDALONE, region)

    // "Thursday"
    fun fullDay(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL_STANDALONE, region)

    // "2:35 PM" or "14:35"
    fun time(time: LocalTime, is24Hour: Boolean): String = (if (is24Hour) time24 else time12).format(time)

    // "AM" and "PM"
    fun halvesOfDay(): List<String> = halves

    private fun pattern(skeleton: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(region, skeleton)).localized()

    private fun DateTimeFormatter.localized(): DateTimeFormatter =
        withLocale(region).withDecimalStyle(DecimalStyle.of(region))
}

// The one made last. The days of a month each ask for the same one, and making it reads the region's patterns.
private val lastCalendarText = AtomicReference<CalendarText?>(null)

private fun calendarText(locale: Locale): CalendarText =
    lastCalendarText.get()?.takeIf { it.region == locale } ?: CalendarText(locale).also(lastCalendarText::set)

// Takes the language from where stringResource does. LocalLocale would take it from the view instead, and miss the one
// an app provides.
@Composable
internal fun rememberCalendarText(): CalendarText {
    val resourceLocales = LocalResources.current.configuration.locales
    val configLocales = LocalConfiguration.current.locales
    val locale = when {
        !resourceLocales.isEmpty -> resourceLocales[0]
        !configLocales.isEmpty -> configLocales[0]
        else -> LocalLocale.current.platformLocale
    }
    return remember(locale) { calendarText(locale) }
}
