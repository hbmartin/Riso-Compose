package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

private const val HALF_PIXEL = 0.5f
private const val PASSWORD = "hunter2"

// What a text field shows around its text besides the label and the error: slots, a placeholder and the caret. Also
// covers the secure field, which shares them.
@RunWith(AndroidJUnit4::class)
class RisoTextFieldSlotsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun focusedCaretStaysSteadyAcrossABlinkInterval() {
        val state = TextFieldState(initialText = "Riso", initialSelection = TextRange(2))
        composeRule.setContent {
            RisoTheme { RisoTextField(state = state, modifier = Modifier.testTag("field")) }
        }
        val field = composeRule.onNodeWithTag("field")
        val unfocused = field.captureToImage().toPixelMap().buffer
        field.requestFocus().assertIsFocused()
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.mainClock.advanceTimeBy(100)
            val first = field.captureToImage().toPixelMap().buffer
            assertTrue("focus draws nothing", !unfocused.contentEquals(first))
            composeRule.mainClock.advanceTimeBy(500)
            assertArrayEquals(first, field.captureToImage().toPixelMap().buffer)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun readOnlyFieldTakesFocusButNoEdits() {
        val state = TextFieldState("Fixed")
        composeRule.setContent {
            RisoTheme { RisoTextField(state = state, readOnly = true, modifier = Modifier.testTag("field")) }
        }

        val field = composeRule.onNodeWithTag("field")
        field.requestFocus().assertIsFocused()

        val semantics = field.fetchSemanticsNode().config
        assertNull(semantics.getOrNull(SemanticsActions.SetText))
        assertNotEquals(null, semantics.getOrNull(SemanticsActions.SetSelection))
        composeRule.runOnIdle { assertEquals("Fixed", state.text.toString()) }
    }

    @Test
    fun placeholderShowsOnlyWhileTheFieldIsEmpty() {
        val state = TextFieldState()
        composeRule.setContent {
            RisoTheme {
                RisoTextField(state = state, placeholder = "Milk, eggs", modifier = Modifier.testTag("field"))
            }
        }

        composeRule.onNodeWithText("Milk, eggs", useUnmergedTree = true).assertExists()
        val field = composeRule.onNodeWithTag("field")
        val emptyHeight = field.getBoundsInRoot().height
        field.performTextInput("B")
        composeRule.onNodeWithText("Milk, eggs", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(emptyHeight, field.getBoundsInRoot().height)
        composeRule.runOnIdle { state.clearText() }
        composeRule.onNodeWithText("Milk, eggs", useUnmergedTree = true).assertExists()
    }

    @Test
    fun aLongPlaceholderStaysOnTheLinesTheFieldHas() {
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = TextFieldState(),
                    placeholder = "Everything you need to buy for the weekend",
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.width(120.dp),
                )
            }
        }

        val placeholder = composeRule.onNodeWithText("Everything", substring = true, useUnmergedTree = true)
        assertEquals(1, placeholder.textLayout().lineCount)
    }

    @Test
    fun slotsSitBeforeAndAfterTheTextInBothDirections() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme { FieldWithSlots(isError = true) }
            }
        }

        LayoutDirection.entries.forEach { next ->
            direction = next
            val field = bounds("field")
            val isLtr = next == LayoutDirection.Ltr

            fun start(bounds: DpRect): Dp = if (isLtr) bounds.left - field.left else field.right - bounds.right

            fun end(bounds: DpRect): Dp = if (isLtr) bounds.right - field.left else field.right - bounds.left

            val leading = bounds("leading")
            val trailing = bounds("trailing")
            assertTrue("$next leading starts at ${start(leading)}", start(leading) >= 8.dp)
            // The error glyph follows the trailing slot, with a gap on both sides.
            assertEquals("$next", field.width.value - 40f, end(trailing).value, HALF_PIXEL)
            assertTrue("$next", end(leading) < start(trailing))
        }
    }

    @Test
    fun errorGlyphGivesWayBeforeTheSlotsDo() {
        var width by mutableStateOf(300.dp)
        composeRule.setContent {
            RisoTheme { FieldWithSlots(isError = true, modifier = Modifier.width(width)) }
        }
        val wideGap = bounds("field").right - bounds("trailing").right

        width = 100.dp

        val narrowGap = bounds("field").right - bounds("trailing").right
        assertTrue("wide: $wideGap", wideGap >= 40.dp)
        assertEquals(8f, narrowGap.value, HALF_PIXEL)
        assertEquals(24f, bounds("leading").width.value, HALF_PIXEL)
        assertEquals(24f, bounds("trailing").width.value, HALF_PIXEL)
    }

    @Test
    fun aWideSlotLeavesRoomForText() {
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = TextFieldState("5"),
                    trailing = { Text("kilometers per hour", modifier = Modifier.testTag("trailing")) },
                    modifier = Modifier.width(120.dp).testTag("field"),
                )
            }
        }

        val left = bounds("trailing").left - bounds("field").left
        assertTrue("text gets $left", left >= 8.dp + 12.dp + 8.dp - HALF_PIXEL.dp)
    }

    @Test
    fun twoWideSlotsLeaveRoomForTextAndBothGaps() {
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = TextFieldState("5"),
                    leading = { Box(modifier = Modifier.fillMaxWidth().height(24.dp).testTag("leading")) },
                    trailing = { Text("km", modifier = Modifier.testTag("trailing")) },
                    modifier = Modifier.width(120.dp).testTag("field"),
                )
            }
        }

        val room = composeRule.onNodeWithTag("field").textLayout().layoutInput.constraints.maxWidth
        val minimumRoom = with(composeRule.density) { 12.dp.roundToPx() }
        assertTrue("text gets $room", room >= minimumRoom)
    }

    @Test
    fun aWideLeadingSlotLeavesRoomForTrailingSlot() {
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = TextFieldState("5"),
                    leading = { Text("Very long leading label", modifier = Modifier.testTag("leading")) },
                    trailing = { Box(modifier = Modifier.size(24.dp).testTag("trailing")) },
                    modifier = Modifier.width(140.dp).testTag("field"),
                )
            }
        }

        assertEquals(24f, bounds("trailing").width.value, HALF_PIXEL)
    }

    // The slot wraps only because the text keeps its room, so the height has to come from that width.
    @Test
    fun intrinsicHeightMeasuresASlotAtTheWidthItGets() {
        var width by mutableStateOf(90.dp)
        composeRule.setContent {
            RisoTheme {
                Column {
                    for ((tag, height) in listOf("own" to Modifier, "intrinsic" to Modifier.height(IntrinsicSize.Min))) {
                        RisoTextField(
                            state = TextFieldState(),
                            trailing = { FlowRow { repeat(3) { Box(modifier = Modifier.size(40.dp, 30.dp)) } } },
                            modifier = Modifier.width(width).then(height).testTag(tag),
                        )
                    }
                }
            }
        }

        for (size in 90..200 step 5) {
            width = size.dp
            composeRule.waitForIdle()
            assertEquals("at $size", bounds("own").height, bounds("intrinsic").height)
        }
    }

    @Test
    fun slotButtonIsItsOwnTarget() {
        val state = TextFieldState("Milk")
        lateinit var inputMode: InputModeManager
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                RisoTextField(
                    state = state,
                    label = "Item",
                    trailing = { RisoLink(text = "Clear", onClick = { state.clearText() }) },
                    modifier = Modifier.testTag("field"),
                )
            }
        }

        val button = composeRule.onNodeWithText("Clear")
        assertTrue(button.getBoundsInRoot().height >= 48.dp)
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        button.requestFocus().assertIsFocused()
        composeRule.onNodeWithTag("field").assertIsNotFocused()
        button.performClick()
        composeRule.runOnIdle { assertEquals("", state.text.toString()) }
    }

    // A parent sizing to intrinsics gives the field exactly what it asks for, so nothing in it should change size.
    @Test
    fun intrinsicSizesCountTheSlots() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                        FieldWithSlots(isError = true, text = "Groceries")
                    }
                    Box(modifier = Modifier.width(200.dp).height(IntrinsicSize.Min)) {
                        RisoTextField(
                            state = TextFieldState("Milk"),
                            trailing = { Box(modifier = Modifier.size(width = 24.dp, height = 80.dp)) },
                            modifier = Modifier.testTag("tall"),
                        )
                    }
                }
            }
        }

        val field = bounds("field")
        assertEquals("the glyph is hidden", 40f, (field.right - bounds("trailing").right).value, HALF_PIXEL)
        assertEquals(1, lineCount("Groceries"))
        assertEquals(96f, bounds("tall").height.value, 1f)
    }

    @Test
    fun percentageCornersStayClearOfALeadingSlot() {
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(control = CircleShape)) {
                Column {
                    FieldWithSlots(isError = false)
                    RisoTextField(state = TextFieldState("Plain"), modifier = Modifier.testTag("plain"))
                }
            }
        }

        // A 24dp glyph in a 48dp pill: its center can come no closer to the edge than the pill's own.
        val inset = bounds("leading").left - bounds("field").left
        assertTrue("leading slot starts at $inset", inset >= 8.dp)
        assertEquals(bounds("plain").height.value, bounds("field").height.value, HALF_PIXEL)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun asymmetricRoundedCornersDoNotOverPadALeadingOnlyField() {
        val endRounded = androidx.compose.foundation.shape.RoundedCornerShape(
            topStartPercent = 0,
            topEndPercent = 100,
            bottomEndPercent = 0,
            bottomStartPercent = 0,
        )
        composeRule.setContent {
            RisoTheme(
                shapes = RisoShapes(control = endRounded),
                typography = RisoTypography(
                    body = RisoThemeDefaults.typography.body.copy(
                        fontSize = RisoThemeDefaults.typography.body.fontSize * 0.75f,
                        lineHeight = RisoThemeDefaults.typography.body.lineHeight * 0.5f,
                    ),
                ),
                layout = RisoLayoutTokens(minimumTouchTarget = 60.dp, glyphSize = 44.dp),
            ) {
                Column {
                    RisoTextField(
                        state = TextFieldState("Leading"),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        leading = { Box(modifier = Modifier.size(24.dp).testTag("leadOnly")) },
                        modifier = Modifier.width(240.dp).testTag("leadField"),
                    )
                    RisoTextField(
                        state = TextFieldState("Trailing"),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        trailing = { Box(modifier = Modifier.size(24.dp).testTag("trailOnly")) },
                        modifier = Modifier.width(240.dp).testTag("trailField"),
                    )
                }
            }
        }

        val leadInset = bounds("leadOnly").left - bounds("leadField").left
        val trailInset = bounds("trailField").right - bounds("trailOnly").right
        assertTrue("expected leadInset ($leadInset) < trailInset ($trailInset)", leadInset < trailInset)
    }

    @Test
    fun secureFieldHidesItsTextUntilRevealed() {
        var isRevealed by mutableStateOf(false)
        val state = TextFieldState(PASSWORD)
        composeRule.setContent {
            RisoTheme {
                RisoSecureTextField(
                    state = state,
                    isRevealed = isRevealed,
                    label = "Password",
                    modifier = Modifier.testTag("field"),
                )
            }
        }

        val field = composeRule.onNodeWithTag("field")
        assertNotEquals(null, field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Password))
        assertEquals("•".repeat(PASSWORD.length), displayedText("field"))
        // Not even the last character typed shows for a moment.
        field.performTextInput("3")
        assertEquals("•".repeat(PASSWORD.length + 1), displayedText("field"))

        isRevealed = true
        assertEquals("3$PASSWORD".length, displayedText("field").length)
        assertTrue(displayedText("field").contains(PASSWORD))
    }

    @Test
    fun secureFieldShowsErrorsLikeAnyField() {
        composeRule.setContent {
            RisoTheme {
                RisoSecureTextField(
                    state = TextFieldState(),
                    isError = true,
                    supportingText = "Enter your password",
                    modifier = Modifier.testTag("field"),
                )
            }
        }

        assertEquals(
            "Enter your password",
            composeRule.onNodeWithTag("field").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error),
        )
    }

    @Test
    fun slotsKeepTheirTextStyleAtLargeFontScales() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 2f)) {
                RisoTheme { FieldWithSlots(isError = true, modifier = Modifier.width(240.dp)) }
            }
        }

        assertTrue(bounds("leading").right < bounds("trailing").left)
        assertEquals(24f, bounds("trailing").width.value, HALF_PIXEL)
    }

    @Composable
    private fun FieldWithSlots(isError: Boolean, modifier: Modifier = Modifier, text: String = "Milk") {
        RisoTextField(
            state = TextFieldState(text),
            isError = isError,
            showFallbackError = false,
            leading = { Box(modifier = Modifier.size(24.dp).testTag("leading")) },
            trailing = { Box(modifier = Modifier.size(24.dp).testTag("trailing")) },
            modifier = modifier.testTag("field"),
        )
    }

    private fun bounds(tag: String): DpRect =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayouts -> assertTrue(getLayouts(layouts)) }
        return layouts.single()
    }

    private fun displayedText(tag: String): String =
        composeRule.onNodeWithTag(tag).textLayout().layoutInput.text.text

    private fun lineCount(text: String): Int {
        assertEquals(text, displayedText("field"))
        return composeRule.onNodeWithTag("field").textLayout().lineCount
    }
}
