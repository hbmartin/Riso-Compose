package me.haroldmartin.riso

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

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

        field.performTextInputSelection(TextRange(start = 2, end = 0))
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
    fun errorGlyphAndFallbackCanBeOverridden() {
        composeRule.setContent {
            RisoTheme {
                RisoPinField(
                    state = state,
                    modifier = Modifier.testTag("pin"),
                    isError = true,
                    showErrorGlyph = false,
                    showFallbackError = false,
                )
            }
        }
        val field = composeRule.onNodeWithTag("pin")
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid input"))
        composeRule.onNodeWithText(text = "Invalid input", useUnmergedTree = true).assertDoesNotExist()
        // Without the error glyph, 4 cells * 48dp + 3 gaps * 8dp = 216dp.
        assertEquals(216f, field.getUnclippedBoundsInRoot().width.value, 1f)
    }

    @Test
    fun unboundedHorizontalParentKeepsFullCellWidth() {
        composeRule.setContent {
            RisoTheme {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    RisoPinField(state = state, modifier = Modifier.testTag("pin"))
                }
            }
        }
        assertEquals(216f, composeRule.onNodeWithTag("pin").getUnclippedBoundsInRoot().width.value, 1f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun rtlPlacesTheErrorGlyphOnTheLeft() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                RisoTheme {
                    RisoPinField(
                        state = state,
                        modifier = Modifier.testTag("pin"),
                        isError = true,
                        showFallbackError = false,
                    )
                }
            }
        }
        val pixels = composeRule.onNodeWithTag("pin").captureToImage().toPixelMap()
        // In RTL, the 24dp error glyph sits on the physical left (first ~24dp), while the rightmost 24dp is a cell border/interior.
        // Vertically centered inside the 48dp row, the error glyph draws black ink around x = 12px (center of the 24dp glyph)
        // whereas the empty cell center on the right is white.
        val centerY = pixels.height / 2
        val leftStripHasInk = (0 until pixels.width / 8).any { x -> pixels[x, centerY] == Color.Black }
        val rightCellCenterIsWhite = pixels[pixels.width - pixels.width / 10, centerY] == Color.White
        assertTrue("expected error glyph ink on physical left in RTL", leftStripHasInk)
        assertTrue("expected empty digit cell interior on physical right in RTL", rightCellCenterIsWhite)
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
