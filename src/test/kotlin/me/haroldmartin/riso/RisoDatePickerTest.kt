package me.haroldmartin.riso

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class RisoDatePickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var date by mutableStateOf<LocalDate?>(LocalDate.of(2026, 12, 10))
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun aMonthAlwaysTakesSixWeeks() {
        for (month in 1..12) {
            for (firstDay in DayOfWeek.entries) {
                val shown = YearMonth.of(2026, month)
                val days = monthGrid(month = shown, firstDayOfWeek = firstDay)
                assertEquals(42, days.size)
                assertEquals((1..shown.lengthOfMonth()).map(shown::atDay), days.filterNotNull())
                days.forEachIndexed { index, day ->
                    if (day != null) assertEquals(firstDay.plus(index.toLong()), day.dayOfWeek)
                }
            }
        }
    }

    @Test
    fun oneTapChoosesADay() {
        setContent()
        val chosen = composeRule.onNodeWithContentDescription("Thursday, December 10, 2026")
        chosen.assertIsSelected()
        composeRule.onNodeWithContentDescription("Thursday, December 24, 2026, today").assertIsNotSelected()

        composeRule.onNodeWithText("31").performClick()

        assertEquals(LocalDate.of(2026, 12, 31), date)
        chosen.assertIsNotSelected()
        composeRule.onNodeWithContentDescription("Thursday, December 31, 2026").assertIsSelected()
    }

    @Test
    fun monthsTurnWithoutMovingAnything() {
        val fontScale = mutableStateOf(1f)
        setContent(fontScale = { fontScale.value })
        for (scale in listOf(1f, 2f)) {
            fontScale.value = scale
            composeRule.waitForIdle()
            val height = pickerHeight()
            val next = composeRule.onNodeWithContentDescription("Next month")
            val nextBounds = next.getUnclippedBoundsInRoot()
            repeat(14) {
                next.performClick()
                assertEquals(height, pickerHeight())
                assertEquals(nextBounds, next.getUnclippedBoundsInRoot())
            }
            repeat(14) { composeRule.onNodeWithContentDescription("Previous month").performClick() }
            composeRule.onNodeWithText("December 2026").assertIsDisplayed()
        }
        assertEquals(LocalDate.of(2026, 12, 10), date)
    }

    @Test
    fun limitsStopTheMonthsAndTheDays() {
        setContent(minDate = LocalDate.of(2026, 12, 10), maxDate = LocalDate.of(2027, 1, 5))
        composeRule.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
        composeRule.onNodeWithText("9").assertIsNotEnabled().performClick()
        assertEquals(LocalDate.of(2026, 12, 10), date)
        composeRule.onNodeWithText("10").assertIsEnabled()

        composeRule.onNodeWithContentDescription("Next month").performClick()

        composeRule.onNodeWithText("January 2027").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next month").assertIsNotEnabled()
        composeRule.onNodeWithText("6").assertIsNotEnabled()
        composeRule.onNodeWithText("5").performClick()
        assertEquals(LocalDate.of(2027, 1, 5), date)
    }

    @Test
    fun monthFocusMovesToTheOppositeButtonWhenHittingALimit() {
        lateinit var inputMode: InputModeManager
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            Picker(minDate = LocalDate.of(2026, 12, 1), maxDate = LocalDate.of(2027, 1, 31))
        }
        val previous = composeRule.onNodeWithContentDescription("Previous month")
        val next = composeRule.onNodeWithContentDescription("Next month")

        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        next.requestFocus().assertIsFocused()
        next.performClick()

        next.assertIsNotEnabled()
        previous.assertIsFocused()

        previous.performClick()
        previous.assertIsNotEnabled()
        next.assertIsFocused()
    }

    @Test
    fun theMonthFollowsTheDateAndSurvivesRecreation() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { Picker() }
        composeRule.onNodeWithContentDescription("Previous month").performClick()
        composeRule.onNodeWithText("November 2026").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithText("November 2026").assertIsDisplayed()

        date = LocalDate.of(2027, 3, 1)
        composeRule.onNodeWithText("March 2027").assertIsDisplayed()

        date = null
        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    @Test
    fun theCallerCanOwnTheMonth() {
        var month by mutableStateOf(YearMonth.of(2026, 2))
        composeRule.setContent {
            RisoTheme {
                RisoDatePicker(
                    date = date,
                    onDateChange = { date = it },
                    month = month,
                    onMonthChange = { month = it },
                )
            }
        }
        composeRule.onNodeWithText("February 2026").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next month").performClick()
        assertEquals(YearMonth.of(2026, 3), month)
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun theWeekAndNamesFollowTheLanguage() {
        setContent()
        composeRule.onNodeWithText("Dezember 2026").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Donnerstag, 24. Dezember 2026, heute").assertIsDisplayed()
        val monday = composeRule.onNodeWithContentDescription("Montag").assertHasNoClickAction()
        val sunday = composeRule.onNodeWithContentDescription("Sonntag")
        assertTrue(monday.getUnclippedBoundsInRoot().left < sunday.getUnclippedBoundsInRoot().left)
    }

    @Test
    fun daysAreBigEnoughToTouch() {
        setContent()
        val day = composeRule.onNodeWithText("15").getUnclippedBoundsInRoot()
        assertTrue(day.height >= 48.dp)
        assertEquals(320f / 7, day.width.value, 1f)
    }

    // In less height than it needs, the last week is a page away instead of out of reach.
    @Test
    fun aShortSpaceScrolls() {
        setContent(modifier = Modifier.height(200.dp))
        composeRule.onNodeWithText("31").performScrollTo().performClick()
        assertEquals(LocalDate.of(2026, 12, 31), date)
    }

    @Test
    fun aDialogKeepsADraftUntilItsConfirmed() {
        var isOpen by mutableStateOf(true)
        date = null
        composeRule.setContent {
            RisoTheme {
                if (isOpen) {
                    var draft by rememberSaveable { mutableStateOf(date) }
                    RisoPickerDialog(
                        onDismissRequest = { isOpen = false },
                        title = "Due date",
                        primaryPane = {
                            RisoDatePicker(date = draft, onDateChange = { draft = it }, today = today)
                        },
                        dismiss = RisoPickerAction(label = "Cancel", onClick = { isOpen = false }),
                        confirm = RisoPickerAction(
                            label = "Set",
                            onClick = {
                                date = draft
                                isOpen = false
                            },
                            enabled = draft != null,
                        ),
                    )
                }
            }
        }
        composeRule.onNodeWithText("Set").assertIsNotEnabled()
        composeRule.onNodeWithText("3").performScrollTo().performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle { assertNull(date) }

        isOpen = true
        composeRule.onNodeWithText("4").performScrollTo().performClick()
        composeRule.onNodeWithText("Set").performClick()
        composeRule.runOnIdle { assertEquals(LocalDate.of(2026, 12, 4), date) }
    }

    private fun pickerHeight() = composeRule.onNodeWithTag("picker").getUnclippedBoundsInRoot().height

    @Composable
    private fun Picker(modifier: Modifier = Modifier, minDate: LocalDate? = null, maxDate: LocalDate? = null) {
        RisoTheme {
            RisoDatePicker(
                date = date,
                onDateChange = { date = it },
                modifier = modifier.width(320.dp).testTag("picker"),
                today = today,
                minDate = minDate,
                maxDate = maxDate,
            )
        }
    }

    // An app that offers its own choice of language provides it this way, without changing the view's.
    @Test
    fun datesFollowTheLanguageTheAppProvides() {
        composeRule.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.GERMANY) }
            CompositionLocalProvider(
                LocalConfiguration provides configuration,
                LocalContext provides LocalContext.current.createConfigurationContext(configuration),
            ) {
                Picker(modifier = Modifier, minDate = null, maxDate = null)
            }
        }

        composeRule.onNodeWithContentDescription("Nächster Monat").performClick()
        composeRule.onNodeWithText("Januar 2027").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Freitag, 1. Januar 2027").assertIsDisplayed()
    }

    // A bare Configuration has an empty locale list and must fall back cleanly instead of throwing.
    @Test
    fun anEmptyConfigurationLocaleListFallsBackCleanly() {
        composeRule.setContent {
            CompositionLocalProvider(LocalConfiguration provides Configuration()) {
                Picker(modifier = Modifier, minDate = null, maxDate = null)
            }
        }

        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    // An app can override the font scale alone, which leaves the locale list empty, and the language in its context.
    @Test
    fun anEmptyConfigurationLocaleListFollowsTheContextsLanguage() {
        composeRule.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.GERMANY) }
            CompositionLocalProvider(
                LocalConfiguration provides Configuration().apply { fontScale = 1f },
                LocalContext provides LocalContext.current.createConfigurationContext(configuration),
            ) {
                Picker(modifier = Modifier, minDate = null, maxDate = null)
            }
        }

        composeRule.onNodeWithContentDescription("Nächster Monat").performClick()
        composeRule.onNodeWithText("Januar 2027").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Freitag, 1. Januar 2027").assertIsDisplayed()
    }

    // Both LocalConfiguration and LocalResources can carry empty locale lists, so fall back to LocalLocale cleanly.
    @Test
    fun emptyLocalesInConfigurationAndResourcesFallBackCleanly() {
        composeRule.setContent {
            val base = LocalContext.current.createConfigurationContext(Configuration(LocalConfiguration.current))
            val emptyResources = base.resources
            emptyResources.configuration.setLocales(LocaleList.getEmptyLocaleList())
            CompositionLocalProvider(
                LocalConfiguration provides Configuration(),
                LocalResources provides emptyResources,
            ) {
                Picker(modifier = Modifier, minDate = null, maxDate = null)
            }
        }

        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
    }

    // Providing a localized context alone updates stringResource, so the calendar follows it too.
    @Test
    fun aLocalizedContextAloneSetsThePickersLanguage() {
        composeRule.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.GERMANY) }
            CompositionLocalProvider(
                LocalContext provides LocalContext.current.createConfigurationContext(configuration),
            ) {
                Picker(modifier = Modifier, minDate = null, maxDate = null)
            }
        }

        composeRule.onNodeWithContentDescription("Nächster Monat").performClick()
        composeRule.onNodeWithText("Januar 2027").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Freitag, 1. Januar 2027").assertIsDisplayed()
    }

    private fun setContent(
        modifier: Modifier = Modifier,
        minDate: LocalDate? = null,
        maxDate: LocalDate? = null,
        fontScale: () -> Float = { 1f },
    ) {
        composeRule.setContent {
            val density = Density(density = LocalDensity.current.density, fontScale = fontScale())
            CompositionLocalProvider(LocalDensity provides density) {
                Picker(modifier = modifier, minDate = minDate, maxDate = maxDate)
            }
        }
    }
}
