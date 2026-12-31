package me.haroldmartin.riso

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoToggleButtonTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickReportsTheOtherValueAndTheButtonAnnouncesItsState() {
        var isChecked by mutableStateOf(false)
        val reports = mutableListOf<Boolean>()
        composeRule.setContent {
            RisoTheme {
                RisoToggleButton(
                    checked = isChecked,
                    onCheckedChange = {
                        reports += it
                        isChecked = it
                    },
                ) {
                    Text("Mon")
                }
            }
        }

        composeRule.onNodeWithText("Mon")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assertIsOff()
            .performClick()
            .assertIsOn()
            .performClick()
            .assertIsOff()
        assertEquals(listOf(true, false), reports)
    }

    // The checked form adds a check and a bold label, which only native graphics measures at their real widths.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun checkingItMovesNothing() {
        var isChecked by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                Row {
                    RisoToggleButton(
                        checked = isChecked,
                        onCheckedChange = { isChecked = it },
                        modifier = Modifier.testTag("toggle"),
                    ) {
                        Text("Monday")
                    }
                    Text("After", modifier = Modifier.testTag("after"))
                }
            }
        }
        val unchecked = composeRule.onNodeWithTag("toggle").getBoundsInRoot()
        val after = composeRule.onNodeWithTag("after").getBoundsInRoot()

        composeRule.onNodeWithTag("toggle").performClick().assertIsOn()

        assertEquals(unchecked, composeRule.onNodeWithTag("toggle").getBoundsInRoot())
        assertEquals(after, composeRule.onNodeWithTag("after").getBoundsInRoot())
    }

    // The label is composed for both forms, and accessibility services must hear it once.
    @Test
    fun theFormThatIsNotShownIsNotAnnounced() {
        var isChecked by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoToggleButton(checked = isChecked, onCheckedChange = { isChecked = it }) { Text("Mon") }
            }
        }
        fun announced() = composeRule.onNodeWithText("Mon").fetchSemanticsNode().config[SemanticsProperties.Text]

        assertEquals(listOf(AnnotatedString("Mon")), announced())
        composeRule.onNodeWithText("Mon").performClick().assertIsOn()
        assertEquals(listOf(AnnotatedString("Mon")), announced())
    }

    // As a RisoButton's label does: the theme's label style says nothing about slant, so the one around it stays.
    @Test
    fun bothLooksKeepWhatTheStyleAroundTheButtonSays() {
        composeRule.setContent {
            RisoTheme {
                ProvideTextStyle(value = TextStyle(fontStyle = FontStyle.Italic)) {
                    RisoToggleButton(checked = false, onCheckedChange = {}) { Text("Mon") }
                }
            }
        }

        // The checked look comes first, and isn't shown.
        val looks = composeRule.onAllNodesWithText("Mon", useUnmergedTree = true)
        val (checked, unchecked) = listOf(0, 1).map { index ->
            val layouts = mutableListOf<TextLayoutResult>()
            looks[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            layouts.single().layoutInput.style
        }
        assertEquals(FontStyle.Italic, checked.fontStyle)
        assertEquals(FontStyle.Italic, unchecked.fontStyle)
        assertEquals(FontWeight.Bold, checked.fontWeight)
        assertEquals(RisoThemeDefaults.typography.label.fontWeight, unchecked.fontWeight)
        assertEquals(RisoThemeDefaults.typography.label.fontSize, unchecked.fontSize)
    }

    @Test
    fun disabledButtonReportsNothing() {
        val reports = mutableListOf<Boolean>()
        composeRule.setContent {
            RisoTheme {
                RisoToggleButton(checked = true, onCheckedChange = { reports += it }, enabled = false) { Text("Mon") }
            }
        }

        composeRule.onNodeWithText("Mon").assertIsNotEnabled().assertIsOn().performClick()
        assertEquals(emptyList<Boolean>(), reports)
    }
}
