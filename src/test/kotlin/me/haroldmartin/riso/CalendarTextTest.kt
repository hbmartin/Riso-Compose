package me.haroldmartin.riso

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale

// The language comes from the configuration, which an app can set apart from the default locale these tests run in.
@RunWith(AndroidJUnit4::class)
class CalendarTextTest {
    @Test
    fun namesFollowTheGivenLanguage() {
        val german = CalendarText(Locale.GERMANY)
        assertEquals("Mittwoch, 7. Oktober 2026", german.date(LocalDate.of(2026, 10, 7)))
        assertEquals("Oktober 2026", german.month(YearMonth.of(2026, 10)))
        assertEquals("Mittwoch", german.fullDay(DayOfWeek.WEDNESDAY))
        assertEquals("M", german.narrowDay(DayOfWeek.WEDNESDAY))
        assertEquals(DayOfWeek.MONDAY, german.firstDayOfWeek)

        // A month without a day takes the nominative, not the genitive a full date does.
        val russian = CalendarText(Locale.forLanguageTag("ru-RU"))
        assertEquals("октябрь 2026 г.", russian.month(YearMonth.of(2026, 10)).withPlainSpaces())
        assertEquals("среда, 7 октября 2026 г.", russian.date(LocalDate.of(2026, 10, 7)).withPlainSpaces())
    }

    @Test
    fun timesFollowTheGivenLanguage() {
        val afternoon = LocalTime.of(14, 5)
        assertEquals("14:05", CalendarText(Locale.US).time(time = afternoon, is24Hour = true))
        assertEquals("下午2:05", CalendarText(Locale.CHINA).time(time = afternoon, is24Hour = false))
        assertEquals(listOf("上午", "下午"), CalendarText(Locale.CHINA).halvesOfDay())
    }

    @Test
    fun allNumbersUseTheSameNumerals() {
        val arabic = CalendarText(Locale.forLanguageTag("ar-EG"))
        assertEquals("٢٤", arabic.number(24))
        assertEquals("٠٥", arabic.paddedNumber(5))
        assertEquals("أكتوبر ٢٠٢٦", arabic.month(YearMonth.of(2026, 10)))
    }

    @Test
    fun theLongestMonthLeavesRoomForTheOthers() {
        assertEquals("September 2026", CalendarText(Locale.US).longestMonth(2026))
    }

    // Which spaces are no-break ones depends on the version of the locale data.
    private fun String.withPlainSpaces(): String = replace(regex = Regex("\\p{Zs}"), replacement = " ")
}
