package me.haroldmartin.riso

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val WEEK = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

@RunWith(AndroidJUnit4::class)
class RisoDayButtonTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickReportsTheOtherValueAndTheButtonAnnouncesItsState() {
        var isChecked by mutableStateOf(false)
        val reports = mutableListOf<Boolean>()
        composeRule.setContent {
            RisoTheme {
                RisoDayButton(
                    checked = isChecked,
                    onCheckedChange = {
                        reports += it
                        isChecked = it
                    },
                    contentDescription = "Tuesday",
                ) {
                    Text("T")
                }
            }
        }

        composeRule.onNodeWithContentDescription("Tuesday")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assertIsOff()
            .performClick()
            .assertIsOn()
            .performClick()
            .assertIsOff()
        assertEquals(listOf(true, false), reports)
    }

    // A description is read beside the text of what it describes, so the letter would come after the day's name.
    @Test
    fun theLetterIsNotAnnouncedBesideTheName() {
        composeRule.setContent {
            RisoTheme {
                RisoDayButton(checked = true, onCheckedChange = {}, contentDescription = "Tuesday") { Text("T") }
            }
        }

        composeRule.onAllNodesWithText("T").assertCountEquals(0)
    }

    @Test
    fun theWholeSquareAroundTheDiscTakesClicks() {
        var clicks = 0
        composeRule.setContent {
            RisoTheme {
                RisoDayButton(checked = false, onCheckedChange = { clicks++ }, contentDescription = "Monday") { Text("M") }
            }
        }

        composeRule.onNodeWithContentDescription("Monday")
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
            .performTouchInput { click(position = Offset(x = 1.dp.toPx(), y = 1.dp.toPx())) }

        assertEquals(1, clicks)
    }

    @Test
    fun aDisabledButtonTakesNoClicks() {
        var clicks = 0
        composeRule.setContent {
            RisoTheme {
                RisoDayButton(
                    checked = true,
                    onCheckedChange = { clicks++ },
                    contentDescription = "Monday",
                    enabled = false,
                ) { Text("M") }
            }
        }

        composeRule.onNodeWithContentDescription("Monday").assertIsNotEnabled().assertIsOn().performClick()

        assertEquals(0, clicks)
    }

    // A phone 360dp wide leaves a week 296dp inside the padding of a page, less than seven touch targets.
    @Test
    fun aWeekSharesARowNarrowerThanItsTouchTargets() {
        composeRule.setContent {
            RisoTheme {
                Row(modifier = Modifier.width(296.dp)) {
                    WEEK.forEach { day ->
                        RisoDayButton(
                            checked = day == "Monday",
                            onCheckedChange = {},
                            contentDescription = day,
                            modifier = Modifier.weight(1f),
                        ) { Text(day.take(1)) }
                    }
                }
            }
        }

        val bounds = WEEK.map { day -> composeRule.onNodeWithContentDescription(day).getBoundsInRoot() }
        bounds.zipWithNext().forEach { (day, next) -> assertEquals(day.right.value, next.left.value, 0.5f) }
        assertEquals(296f, bounds.last().right.value, 0.5f)
        bounds.forEach { day -> assertEquals(48f, (day.bottom - day.top).value, 0.5f) }
    }
}
