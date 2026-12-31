package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// December 2026 starts on a Tuesday. In weeks that start on Sunday it takes five of the six weeks, from November 29
// to January 9. Robolectric's text is taller than a device's, so the tests measure the row of names.
@RunWith(AndroidJUnit4::class)
class RisoMonthGridTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val december = YearMonth.of(2026, 12)
    private val wide = Modifier.width(320.dp).testTag("grid")
    private val fullDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.US)

    @Test
    fun sevenEqualColumnsFollowTheRegionsWeek() {
        setGrid()

        val week = (6..12).map { day(it).getUnclippedBoundsInRoot() }
        week.zipWithNext { earlier, later -> assertEquals(earlier.right.value, later.left.value, 0.5f) }
        week.forEach { assertEquals(320f / 7, it.width.value, 1f) }
        assertEquals(0f, week[0].left.value, 0.5f)
        assertEquals(320f, week[6].right.value, 0.5f)

        val sunday = name("Sunday").getUnclippedBoundsInRoot()
        assertEquals(week[0].left, sunday.left)
        assertEquals(week[0].right, sunday.right)
        assertTrue(sunday.bottom <= day(1).getUnclippedBoundsInRoot().top)
        name("Sunday").assertHasNoClickAction()
    }

    @Test
    fun theWeekCanStartOnAnotherDay() {
        setGrid(firstDayOfWeek = DayOfWeek.MONDAY)

        assertEquals(0.dp, name("Monday").getUnclippedBoundsInRoot().left)
        assertEquals(0.dp, day(7).getUnclippedBoundsInRoot().left)
        assertEquals(320f, day(6).getUnclippedBoundsInRoot().right.value, 0.5f)
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun theWeekTheNamesAndTheNumbersFollowTheLanguage() {
        setGrid(showWeekNumbers = true)

        val week = composeRule.onNodeWithContentDescription("Woche 49").getUnclippedBoundsInRoot()
        val monday = composeRule.onNodeWithContentDescription("Montag").getUnclippedBoundsInRoot()
        val sunday = composeRule.onNodeWithContentDescription("Sonntag").getUnclippedBoundsInRoot()
        assertEquals(week.right, monday.left)
        assertTrue(monday.left < sunday.left)
        composeRule.onNodeWithContentDescription("Dienstag, 1. Dezember 2026").assertHasNoClickAction()
        // The week of January 1 belongs to the old year where a year's first week needs four of its days.
        composeRule.onNodeWithContentDescription("Woche 53").assertExists()
    }

    @Test
    fun theFirstColumnIsOnTheRightInARightToLeftLanguage() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Unbounded { Grid(modifier = wide, showWeekNumbers = true) }
            }
        }

        val week = composeRule.onNodeWithContentDescription("Week 50").getUnclippedBoundsInRoot()
        assertEquals(320f, week.right.value, 0.5f)
        assertEquals(week.left.value, day(6).getUnclippedBoundsInRoot().right.value, 0.5f)
        assertEquals(0f, day(12).getUnclippedBoundsInRoot().left.value, 0.5f)
    }

    // February 2026 takes four weeks, August five and May six.
    @Test
    fun everyMonthTakesTheSameRoom() {
        var month by mutableStateOf(december)
        composeRule.setContent { Unbounded { Grid(modifier = wide, month = month) } }
        val height = gridBounds().height

        for (shown in 1..12) {
            month = YearMonth.of(2026, shown)
            composeRule.waitForIdle()
            assertEquals(height, gridBounds().height)
        }
        assertEquals(namesHeight() + 48.dp * 6, height)
    }

    // A least height gives every week a share of it, and the empty places of a week without days are as tall as
    // that share. The week still takes the room of a week with days, so the months don't differ.
    @Test
    fun everyMonthTakesTheSameRoomAboveALeastHeight() {
        var month by mutableStateOf(december)
        composeRule.setContent {
            Unbounded { Grid(modifier = wide.heightIn(min = 120.dp), month = month, showWeekdayNames = false) }
        }

        for (shown in 1..12) {
            month = YearMonth.of(2026, shown)
            composeRule.waitForIdle()
            assertEquals("month $shown", 48.dp * 6, gridBounds().height)
        }
    }

    // A week whose days draw nothing has only empty places. It takes the room of the shortest week that draws
    // something, and a least height, which gives every place a share of it, doesn't change that.
    @Test
    fun aWeekThatDrawsNothingTakesAWeeksRoomWithOrWithoutALeastHeight() {
        var least by mutableStateOf(0.dp)
        composeRule.setContent {
            RisoTheme {
                Unbounded {
                    RisoMonthGrid(
                        month = december,
                        modifier = wide.heightIn(min = least),
                        showWeekdayNames = false,
                    ) { day -> if (day.dayOfMonth !in 6..12) RisoDayCell(date = day) }
                }
            }
        }

        for (height in listOf(0.dp, 120.dp)) {
            least = height
            composeRule.waitForIdle()
            assertEquals("least height $height", 48.dp * 2, day(13).getUnclippedBoundsInRoot().top)
            assertEquals("least height $height", 48.dp * 6, gridBounds().height)
        }
    }

    // Three pixels for six weeks: three weeks get one each. No week grows past its share, so the last one ends
    // where the grid does.
    @Test
    fun weeksThatShareAFewPixelsStayInsideThem() {
        val may = YearMonth.of(2026, 5)
        composeRule.setContent {
            val height = with(LocalDensity.current) { 3.toDp() }
            Grid(modifier = Modifier.width(320.dp).height(height).testTag("grid"), month = may, showWeekdayNames = false)
        }

        val grid = gridBounds()
        val lastDay = composeRule.onNodeWithContentDescription(fullDate.format(may.atDay(31))).getUnclippedBoundsInRoot()
        assertTrue("$lastDay leaves $grid", lastDay.bottom <= grid.bottom)
    }

    @Test
    fun aFixedHeightIsSharedByTheWeeks() {
        setGrid(modifier = Modifier.size(width = 320.dp, height = 275.dp).testTag("grid"))

        val names = namesHeight()
        val week = (275.dp - names) / 6
        val first = day(1).getUnclippedBoundsInRoot()
        val last = day(31).getUnclippedBoundsInRoot()
        // A week has less than a touch target here, and a day takes its place all the same.
        assertTrue(week < 48.dp)
        assertEquals(names, first.top)
        assertEquals(week.value, first.height.value, 0.5f)
        assertEquals(week.value, last.height.value, 0.5f)
        assertEquals(names.value + week.value * 5, last.bottom.value, 0.5f)
        assertEquals(275.dp, gridBounds().height)
    }

    @Test
    fun aWeekIsAsTallAsItsTallestDay() {
        composeRule.setContent {
            RisoTheme {
                Unbounded {
                    RisoMonthGrid(month = december, modifier = Modifier.width(320.dp).testTag("grid")) { day ->
                        RisoDayCell(date = day) {
                            if (day.dayOfMonth == 15) Box(modifier = Modifier.size(width = 20.dp, height = 100.dp))
                        }
                    }
                }
            }
        }

        val tall = day(15).getUnclippedBoundsInRoot()
        val short = day(14).getUnclippedBoundsInRoot()
        assertTrue(tall.height > 100.dp)
        assertTrue(short.height >= 48.dp && short.height < tall.height)
        assertEquals(tall.top, short.top)
        assertEquals(tall.bottom, day(20).getUnclippedBoundsInRoot().top)
        // The sixth week has none of the month's days, and is as tall as the shortest week that has.
        assertEquals(namesHeight() + short.height * 5 + tall.height, gridBounds().height)
    }

    @Test
    fun theHeightItAsksForIsTheHeightItTakes() {
        composeRule.setContent {
            Unbounded {
                Row {
                    Box(modifier = Modifier.width(160.dp).height(IntrinsicSize.Min).testTag("asked")) {
                        Grid(showWeekNumbers = true)
                    }
                    Grid(modifier = Modifier.width(160.dp).testTag("grid"), showWeekNumbers = true)
                }
            }
        }

        assertEquals(gridBounds().height, composeRule.onNodeWithTag("asked").getUnclippedBoundsInRoot().height)
    }

    @Test
    fun withoutAWidthLimitAColumnIsAsWideAsATouchTarget() {
        composeRule.setContent {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Grid(modifier = Modifier.testTag("grid"))
            }
        }

        assertEquals(48.dp * 7, gridBounds().width)
        assertEquals(48.dp, day(15).getUnclippedBoundsInRoot().width)
    }

    @Test
    fun theWeekdayNamesCanBeLeftOut() {
        setGrid(showWeekdayNames = false)

        composeRule.onNodeWithContentDescription("Sunday").assertDoesNotExist()
        assertEquals(0.dp, day(1).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun weekNumbersStandBeforeTheirWeeksOnTheLineOfTheDays() {
        setGrid(showWeekNumbers = true)

        val numbers = listOf("Week 49", "Week 50", "Week 51", "Week 52", "Week 1").map { name(it) }
        val firstDays = listOf(1, 6, 13, 20, 27).map { day(it).getUnclippedBoundsInRoot() }
        numbers.zip(firstDays).forEach { (number, firstDay) ->
            val bounds = number.assertHasNoClickAction().getUnclippedBoundsInRoot()
            assertEquals(0.dp, bounds.left)
            assertTrue(bounds.top >= firstDay.top && bounds.bottom <= firstDay.bottom)
            assertEquals(firstDay.middle(), bounds.middle(), 2f)
        }
        val column = name("Week 50").getUnclippedBoundsInRoot().width
        assertTrue(column < 48.dp)
        assertEquals(column, day(6).getUnclippedBoundsInRoot().left)
        assertEquals((320f - column.value) / 7, day(6).getUnclippedBoundsInRoot().width.value, 1f)
        // The sixth week has no day of December, so its place stays empty.
        composeRule.onNodeWithContentDescription("Week 2").assertDoesNotExist()
    }

    // Weeks that share a fixed height can be shorter than a line of text. A number is cut off at its week's edge
    // then, as the days are, and doesn't reach into the week above or below.
    @Test
    fun weekNumbersStayInWeeksThatAreShorterThanTheirText() {
        setGrid(
            modifier = Modifier.size(width = 320.dp, height = 120.dp).testTag("grid"),
            showWeekdayNames = false,
            showWeekNumbers = true,
        )

        val numbers = listOf("Week 49", "Week 50", "Week 51", "Week 52", "Week 1").map { name(it) }
        val firstDays = listOf(1, 6, 13, 20, 27).map { day(it).getUnclippedBoundsInRoot() }
        numbers.zip(firstDays).forEach { (number, firstDay) ->
            val bounds = number.getUnclippedBoundsInRoot()
            assertEquals(20.dp, firstDay.height)
            assertTrue("$bounds leaves $firstDay", bounds.top >= firstDay.top && bounds.bottom <= firstDay.bottom)
        }
    }

    @Test
    fun adjacentDaysAreDrawnOnlyWhenAsked() {
        var showsAdjacent by mutableStateOf(false)
        val drawn = mutableSetOf<LocalDate>()
        composeRule.setContent {
            RisoTheme {
                RisoMonthGrid(
                    month = december,
                    modifier = Modifier.width(320.dp),
                    showWeekNumbers = true,
                    showAdjacentDays = showsAdjacent,
                ) { day ->
                    drawn += day
                    RisoDayCell(date = day)
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals((1..31).map(december::atDay).toSet(), drawn)

        showsAdjacent = true
        composeRule.waitForIdle()

        assertEquals(42, drawn.size)
        assertEquals(LocalDate.of(2026, 11, 29), drawn.min())
        assertEquals(LocalDate.of(2027, 1, 9), drawn.max())
        composeRule.onNodeWithContentDescription("Week 2").assertExists()
        composeRule.onNodeWithContentDescription("Sunday, November 29, 2026").assertExists()
        composeRule.onNodeWithContentDescription("Saturday, January 9, 2027").assertExists()
    }

    @Test
    fun aDayReportsItsClickAndSaysWhetherItIsChosen() {
        var chosen by mutableStateOf(LocalDate.of(2026, 12, 10))
        composeRule.setContent {
            RisoTheme {
                RisoMonthGrid(month = december, modifier = Modifier.width(320.dp)) { day ->
                    RisoDayCell(
                        date = day,
                        onClick = { chosen = day },
                        selected = day == chosen,
                        today = day.dayOfMonth == 24,
                        enabled = day.dayOfMonth != 25,
                    )
                }
            }
        }

        day(10).assertHasClickAction().assertIsSelected()
        composeRule.onNodeWithContentDescription("Thursday, December 24, 2026, today").assertIsNotSelected()
        composeRule.onNodeWithText("31").performClick()

        assertEquals(LocalDate.of(2026, 12, 31), chosen)
        day(31).assertIsSelected()
        day(10).assertIsNotSelected()

        day(25).assertIsNotEnabled().performClick()
        assertEquals(LocalDate.of(2026, 12, 31), chosen)
    }

    @Test
    fun aDayWithoutAClickOnlyShows() {
        composeRule.setContent {
            RisoTheme {
                Box { RisoDayCell(date = december.atDay(15), modifier = Modifier.width(60.dp), selected = true) }
            }
        }

        val cell = day(15).assertHasNoClickAction().assertIsSelected().getUnclippedBoundsInRoot()
        assertEquals(60.dp, cell.width)
        assertEquals(48.dp, cell.height)
    }

    // "Not selected" is for a day that could be chosen. A day that only shows says so only when it is the chosen one.
    @Test
    fun aDayThatOnlyShowsIsNotAChoiceUnlessItIsTheChosenOne() {
        composeRule.setContent {
            RisoTheme {
                Row {
                    RisoDayCell(date = december.atDay(14))
                    RisoDayCell(date = december.atDay(15), selected = true)
                    RisoDayCell(date = december.atDay(16), onClick = {})
                }
            }
        }

        day(14).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
        day(15).assertIsSelected()
        day(16).assertIsNotSelected()
    }

    @Test
    fun aDayIsAtLeastATouchTargetWideAndTall() {
        composeRule.setContent {
            RisoTheme {
                Row {
                    RisoDayCell(date = december.atDay(14), onClick = {})
                    RisoDayCell(date = december.atDay(15))
                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        RisoDayCell(date = december.atDay(16), onClick = {}) {}
                    }
                }
            }
        }

        for (dayOfMonth in 14..15) {
            val cell = day(dayOfMonth).getUnclippedBoundsInRoot()
            assertEquals(48.dp, cell.width)
            assertEquals(48.dp, cell.height)
        }
        val withContent = day(16).getUnclippedBoundsInRoot()
        assertEquals(48.dp, withContent.width)
        assertTrue("day cell with content height ${withContent.height} < 48.dp", withContent.height >= 48.dp)
    }

    @Test
    fun contentStandsBelowTheNumberAndIsReadAfterTheDate() {
        composeRule.setContent {
            RisoTheme {
                Box {
                    RisoDayCell(date = december.atDay(15), modifier = Modifier.width(80.dp), onClick = {}) {
                        Text(text = "Dentist")
                    }
                }
            }
        }

        day(15).assert(hasText("Dentist")).assert(hasText("15"))
        val number = composeRule.onNodeWithText("15", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val content = composeRule.onNodeWithText("Dentist", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(content.top >= number.bottom)
        assertTrue(day(15).getUnclippedBoundsInRoot().height >= 48.dp)
    }

    // The room for the focus ring is there in both, so a week of days that can and can't be clicked reads as a line.
    @Test
    fun daysWithAndWithoutAClickLineUp() {
        composeRule.setContent {
            RisoTheme {
                Row {
                    RisoDayCell(date = december.atDay(14), modifier = Modifier.width(60.dp), onClick = {}) {}
                    RisoDayCell(date = december.atDay(15), modifier = Modifier.width(60.dp)) {}
                }
            }
        }

        val clickable = composeRule.onNodeWithText("14", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val shown = composeRule.onNodeWithText("15", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(clickable.top, shown.top)
        assertEquals(clickable.height, shown.height)
        assertEquals(day(14).getUnclippedBoundsInRoot().height, day(15).getUnclippedBoundsInRoot().height)
    }

    @Test
    fun aFixedPlaceCutsOffContentThatIsTooTall() {
        composeRule.setContent {
            RisoTheme {
                Box {
                    RisoDayCell(date = december.atDay(15), modifier = Modifier.size(width = 80.dp, height = 60.dp)) {
                        Box(modifier = Modifier.size(width = 20.dp, height = 200.dp).testTag("content"))
                    }
                }
            }
        }

        val cell = day(15).getUnclippedBoundsInRoot()
        val content = composeRule.onNodeWithTag("content", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(60.dp, cell.height)
        assertTrue(content.bottom <= cell.bottom)
    }

    private fun day(dayOfMonth: Int): SemanticsNodeInteraction =
        composeRule.onNodeWithContentDescription(fullDate.format(december.atDay(dayOfMonth)))

    private fun name(description: String): SemanticsNodeInteraction =
        composeRule.onNodeWithContentDescription(description)

    private fun namesHeight() = name("Sunday").getUnclippedBoundsInRoot().height

    private fun gridBounds(): DpRect = composeRule.onNodeWithTag("grid").getUnclippedBoundsInRoot()

    private fun DpRect.middle(): Float = (top.value + bottom.value) / 2

    private fun setGrid(
        modifier: Modifier = wide,
        firstDayOfWeek: DayOfWeek? = null,
        showWeekdayNames: Boolean = true,
        showWeekNumbers: Boolean = false,
    ) {
        composeRule.setContent {
            Unbounded {
                Grid(
                    modifier = modifier,
                    firstDayOfWeek = firstDayOfWeek,
                    showWeekdayNames = showWeekdayNames,
                    showWeekNumbers = showWeekNumbers,
                )
            }
        }
    }

    @Composable
    private fun Grid(
        modifier: Modifier = Modifier,
        month: YearMonth = december,
        firstDayOfWeek: DayOfWeek? = null,
        showWeekdayNames: Boolean = true,
        showWeekNumbers: Boolean = false,
    ) {
        RisoTheme {
            RisoMonthGrid(
                month = month,
                modifier = modifier,
                firstDayOfWeek = firstDayOfWeek,
                showWeekdayNames = showWeekdayNames,
                showWeekNumbers = showWeekNumbers,
            ) { day -> RisoDayCell(date = day) }
        }
    }

    // The test's window fixes the height of what it holds, and a grid with a fixed height shares it among its weeks.
    // This lets the grid take the height it wants.
    @Composable
    private fun Unbounded(content: @Composable () -> Unit) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) { content() }
    }
}
