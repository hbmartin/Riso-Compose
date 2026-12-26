package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoPinFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = TextFieldState()

    @Test
    fun itTakesOnlyItsDigits() {
        setContent()
        val field = composeRule.onNodeWithTag("pin")
        field.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.MaxTextLength, 4))
        field.performClick().assertIsFocused()

        field.performTextInput("1")
        field.performTextInput("a")
        field.performTextInput("2")
        assertEquals("12", state.text.toString())
        field.performTextInput("345")
        assertEquals("1234", state.text.toString())
        field.performTextInput("6")
        assertEquals("1234", state.text.toString())
    }

    @Test
    fun aPastedCodeLosesItsSeparators() {
        setContent(length = 6)
        composeRule.onNodeWithTag("pin").performTextInput("G-123 ٤٥٦ 7")
        assertEquals("123456", state.text.toString())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun digitsAlwaysGoAtTheEnd() {
        setContent()
        val field = composeRule.onNodeWithTag("pin")
        field.performTextInput("12")
        field.performTextInputSelection(TextRange(0))
        composeRule.waitForIdle()
        assertEquals(TextRange(2), state.selection)

        composeRule.runOnIdle { state.setTextAndPlaceCursorAtEnd("") }
        field.performTextInput("9")
        assertEquals("9", state.text.toString())
    }

    // Typing over a selection would replace the digits, which way ever it was made.
    @Test
    fun aSelectionMadeBackwardsIsDropped() {
        val selected = TextFieldState(initialText = "12", initialSelection = TextRange(start = 2, end = 0))
        composeRule.setContent { RisoTheme { RisoPinField(state = selected, modifier = Modifier.testTag("pin")) } }
        composeRule.waitForIdle()
        assertEquals(TextRange(2), selected.selection)

        composeRule.onNodeWithTag("pin").performTextInput("3")

        assertEquals("123", selected.text.toString())
    }

    @Test
    fun doneReachesTheCaller() {
        var done = 0
        composeRule.setContent {
            RisoTheme {
                RisoPinField(state = state, modifier = Modifier.testTag("pin"), onKeyboardAction = { done++ })
            }
        }
        composeRule.onNodeWithTag("pin").performClick()
        composeRule.onNodeWithTag("pin").performImeAction()
        composeRule.runOnIdle { assertEquals(1, done) }
    }

    @Test
    fun anErrorIsAnnouncedAndDigitsNeverMoveTheField() {
        var isWrong by mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoPinField(
                        state = state,
                        modifier = Modifier.width(320.dp).testTag("pin"),
                        label = "PIN",
                        isError = isWrong,
                        supportingText = if (isWrong) "Try again" else "4 digits",
                    )
                }
            }
        }
        val field = composeRule.onNodeWithTag("pin")
        val height = field.getUnclippedBoundsInRoot().height
        field.performTextInput("1234")
        assertEquals(height, field.getUnclippedBoundsInRoot().height)

        isWrong = true
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Try again"))
        composeRule.onNodeWithText(text = "PIN", useUnmergedTree = true).assertExists()
        assertEquals(height, field.getUnclippedBoundsInRoot().height)
    }

    @Test
    fun aDisabledFieldTakesNothing() {
        composeRule.setContent {
            RisoTheme { RisoPinField(state = state, modifier = Modifier.testTag("pin"), enabled = false) }
        }
        composeRule.onNodeWithTag("pin").assertIsNotEnabled()
    }

    @Test
    fun theLengthMustBePositive() {
        val failure = assertThrows(IllegalArgumentException::class.java) { setContent(length = 0) }
        assertTrue(failure.message.orEmpty().contains("positive"))
    }

    private fun setContent(length: Int = 4) {
        composeRule.setContent {
            RisoTheme { RisoPinField(state = state, modifier = Modifier.testTag("pin"), length = length) }
        }
    }
}
