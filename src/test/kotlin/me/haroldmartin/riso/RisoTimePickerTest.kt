package me.haroldmartin.riso

import android.content.res.Configuration
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalTime
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w400dp-h900dp")
class RisoTimePickerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var time by mutableStateOf(LocalTime.of(14, 32, 10))

    @Test
    fun twelveHourTimesTakeATapEach() {
        setContent(is24Hour = false)
        shownTime("2:32 PM")
        composeRule.onNodeWithText("2").assertIsSelected()
        composeRule.onNodeWithText("PM").assertIsSelected()

        composeRule.onNodeWithText("9").performClick()
        assertEquals(LocalTime.of(21, 32), time)
        composeRule.onNodeWithText("05").performClick()
        assertEquals(LocalTime.of(21, 5), time)
        composeRule.onNodeWithText("05").assertIsSelected()
        composeRule.onNodeWithText("AM").performClick()

        assertEquals(LocalTime.of(9, 5), time)
        shownTime("9:05 AM")
    }

    @Test
    fun twelveIsMidnightAndNoon() {
        setContent(is24Hour = false)
        composeRule.onNodeWithText("12").performClick()
        assertEquals(LocalTime.of(12, 32), time)
        composeRule.onNodeWithText("AM").performClick()
        assertEquals(LocalTime.of(0, 32), time)
        composeRule.onNodeWithText("12").assertIsSelected()
        composeRule.onNodeWithText("PM").performClick()
        assertEquals(LocalTime.of(12, 32), time)
    }

    @Test
    fun twentyFourHoursNeedNoHalves() {
        setContent(is24Hour = true)
        shownTime("14:32")
        composeRule.onAllNodesWithText("PM").assertCountEquals(0)

        composeRule.onNodeWithContentDescription("Hour 20").performClick()
        composeRule.onNodeWithContentDescription("Minute 00").performScrollTo().performClick()

        assertEquals(LocalTime.of(20, 0), time)
        composeRule.onNodeWithContentDescription("Hour 20").assertIsSelected()
        shownTime("20:00")
    }

    @Test
    fun hoursAndMinutesHaveDistinctUnitDescriptions() {
        setContent(is24Hour = true)

        composeRule.onNodeWithContentDescription("Hour 20").performClick()
        composeRule.onNodeWithContentDescription("Minute 20").performScrollTo().performClick()

        assertEquals(LocalTime.of(20, 20), time)
    }

    @Test
    fun incompleteChoiceGridRowKeepsColumnWidthsEqual() {
        composeRule.setContent {
            RisoTheme {
                ChoiceGrid(
                    choices = (1..5).map { number ->
                        GridChoice(key = number, text = "$number", description = "Item $number")
                    },
                    columns = 3,
                    onClick = {},
                    modifier = Modifier.width(300.dp),
                )
            }
        }

        val firstWidth = composeRule.onNodeWithText("1").getUnclippedBoundsInRoot().width
        val lastWidth = composeRule.onNodeWithText("5").getUnclippedBoundsInRoot().width
        assertEquals(firstWidth.value, lastWidth.value, 0.5f)
    }

    @Test
    fun theButtonsReachTheMinutesInBetween() {
        setContent(is24Hour = true)
        composeRule.onNodeWithContentDescription("Increase Minute").performClick()
        assertEquals(LocalTime.of(14, 33), time)
        composeRule.onAllNodes(isSelected()).assertCountEquals(1)

        time = LocalTime.MIDNIGHT
        composeRule.onNodeWithContentDescription("Decrease Minute").performClick()
        assertEquals(LocalTime.of(23, 59), time)
        shownTime("23:59").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
        )
    }

    @Test
    fun timesFollowTheLanguageTheAppProvides() {
        composeRule.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.CHINA) }
            CompositionLocalProvider(
                LocalConfiguration provides configuration,
                LocalContext provides LocalContext.current.createConfigurationContext(configuration),
            ) {
                RisoTheme { RisoTimePicker(time = time, onTimeChange = { time = it }, is24Hour = false) }
            }
        }

        shownTime("下午2:32")
        composeRule.onNodeWithText("上午").assertIsDisplayed()
        composeRule.onNodeWithText("下午").assertIsDisplayed().assertIsSelected()
    }

    // ICU puts a narrow no-break space before AM and PM in some versions, and a plain one in others.
    private fun shownTime(expected: String): SemanticsNodeInteraction = composeRule.onNode(
        SemanticsMatcher("shows $expected") { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }
                .any { it.text.replace(oldChar = '\u202F', newChar = ' ') == expected }
        },
    ).assertExists()

    private fun setContent(is24Hour: Boolean) {
        composeRule.setContent {
            RisoTheme { RisoTimePicker(time = time, onTimeChange = { time = it }, is24Hour = is24Hour) }
        }
    }
}
