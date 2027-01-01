package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.math.BigDecimal
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoNewControlsTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun stepperDisablesBothButtonsAndFormatsWithResources() {
        rule.setContent {
            RisoTheme {
                RisoStepper(value = 5, valueRange = 1..10, onValueChange = {}, enabled = false) {
                    stringResource(R.string.riso_hour_named, it.toString())
                }
            }
        }
        rule.onNodeWithText("Hour 5").assertExists()
        rule.onNodeWithContentDescription("Decrease").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Increase").assertIsNotEnabled()
    }

    @Test
    fun sameInitialHasTwoIndependentNamesAndStates() {
        var checked by mutableStateOf(false)
        rule.setContent {
            RisoTheme {
                Column {
                    RisoRoundToggleButton(checked, { checked = it }, "Tuesday") { Text("T") }
                    RisoRoundToggleButton(false, {}, "Thursday", enabled = false) { Text("T") }
                }
            }
        }
        rule.onNodeWithContentDescription("Tuesday").assertIsOff().performClick().assertIsOn()
        rule.onNodeWithContentDescription("Thursday").assertIsNotEnabled().assertIsOff()
    }

    @Test
    fun tabsShareOneLayoutAndKeepNamesAndSelectionWhenLabelsDisappear() {
        var index by mutableStateOf(0)
        var width by mutableStateOf(320.dp)
        val tabs = listOf("Home", "Reading", "More").map {
            RisoTab(label = it, icon = { RisoGlyph(RisoGlyphKind.Clock) })
        }
        rule.setContent {
            RisoTheme {
                Box(modifier = Modifier.width(width)) {
                    RisoTabBar(tabs = tabs, selectedIndex = index, onSelect = { index = it })
                }
            }
        }
        val first = rule.onNodeWithContentDescription("Home")
        val middle = rule.onNodeWithContentDescription("Reading")
        first.assertIsSelected()
        val wide = first.fetchSemanticsNode().size
        assertTrue(kotlin.math.abs(wide.width - middle.fetchSemanticsNode().size.width) <= 1)
        middle.performClick().assertIsSelected()
        rule.runOnIdle { width = 210.dp }
        val stacked = first.fetchSemanticsNode().size
        assertTrue("wide=$wide stacked=$stacked", stacked.height > wide.height)
        rule.runOnIdle { width = 150.dp }
        assertTrue(first.fetchSemanticsNode().size.height < stacked.height)
        middle.assertIsSelected()
        rule.onNodeWithContentDescription("More").performClick().assertIsSelected()
    }

    @Test
    fun holdCancelsOnEarlyReleaseAndFiresOnlyOnceUntilNextPress() {
        var count = 0
        lateinit var input: InputModeManager
        rule.setContent {
            input = LocalInputModeManager.current
            RisoTheme { RisoHoldButton("Hold", { count++ }) }
        }
        val button = rule.onNodeWithText("Hold")
        rule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(800)
        button.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        assertEquals(0, count)
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1100)
        assertEquals(1, count)
        rule.mainClock.advanceTimeBy(1200)
        button.performTouchInput { up() }
        assertEquals(1, count)
        rule.mainClock.autoAdvance = true
        button.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(2, count)
        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        button.requestFocus().performKeyInput { pressKey(Key.Enter) }
        assertEquals(3, count)
    }

    @Test
    fun disablingOrCancellingMidHoldRequiresANewPress() {
        var enabled by mutableStateOf(true)
        var count = 0
        rule.setContent { RisoTheme { RisoHoldButton("Hold", { count++ }, enabled = enabled) } }
        val button = rule.onNodeWithText("Hold")
        rule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        rule.runOnUiThread { enabled = false }
        rule.mainClock.advanceTimeBy(750)
        button.performTouchInput { up() }
        assertEquals(0, count)
        rule.runOnUiThread { enabled = true }
        rule.mainClock.advanceTimeByFrame()
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(500)
        button.performTouchInput { cancel() }
        rule.mainClock.advanceTimeBy(750)
        assertEquals(0, count)
        button.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1100)
        button.performTouchInput { up() }
        assertEquals(1, count)
    }

    @Test
    fun keypadValidatesBoundsAndKeepsUnitsOutOfSubmission() {
        var value by mutableStateOf("")
        val results = mutableListOf<BigDecimal>()
        rule.setContent {
            RisoTheme {
                RisoNumberEntry(
                    value = value,
                    onValueChange = { value = it },
                    submitLabel = "Apply",
                    onSubmit = { results += it },
                    allowDecimals = true,
                    allowNegative = true,
                    range = BigDecimal("-1.5")..BigDecimal("1.5"),
                ) { "$it %" }
            }
        }
        val submit = rule.onNodeWithText("Apply")
        submit.assertIsNotEnabled()
        rule.onNodeWithContentDescription("Change sign").performClick()
        submit.assertIsNotEnabled()
        rule.onNodeWithText("1").performClick()
        rule.onNodeWithText(".").performClick().assertIsNotEnabled()
        submit.assertIsNotEnabled()
        rule.onNodeWithText("6").performClick()
        submit.assertIsNotEnabled()
        rule.onNodeWithText("Invalid input").assertExists()
        rule.onNodeWithContentDescription("Delete last digit").performClick()
        rule.onNodeWithText("5").performClick()
        rule.onNodeWithText("-1.5 %").assertExists()
        submit.performClick()
        assertEquals(listOf(BigDecimal("-1.5")), results)
    }

    @Test
    fun physicalDigitsBackspaceAndEnterWorkOnTheDisplay() {
        var value by mutableStateOf("")
        lateinit var input: InputModeManager
        val submitted = mutableListOf<BigDecimal>()
        rule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoNumberEntry(value, { value = it }, "Apply", { submitted += it }) { "$it kg" }
            }
        }
        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        rule.onNodeWithText("— kg").requestFocus().performKeyInput { pressKey(Key.Enter) }
        assertTrue(submitted.isEmpty())
        rule.onNodeWithText("— kg").performKeyInput { pressKey(Key.One) }
        rule.onNodeWithText("1 kg").performKeyInput { pressKey(Key.Two) }
        rule.onNodeWithText("12 kg").performKeyInput { pressKey(Key.Backspace) }
        rule.onNodeWithText("1 kg").performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf(BigDecimal.ONE), submitted)
    }

    // After the decimal point there is no second one, so pressing that key turns it off. It keeps the focus it has.
    @Test
    fun aKeyThatTurnsItselfOffKeepsFocusAndIgnoresPresses() {
        var value by mutableStateOf("1")
        lateinit var input: InputModeManager
        rule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoNumberEntry(value, { value = it }, "Apply", {}, allowDecimals = true)
            }
        }
        rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val point = rule.onNodeWithText(".")
        point.requestFocus().assertIsEnabled().performKeyInput { pressKey(Key.Enter) }
        rule.runOnIdle { assertEquals("1.", value) }
        point.assertIsFocused().assertIsNotEnabled()

        point.performKeyInput { pressKey(Key.Enter) }
        point.performClick()
        rule.runOnIdle { assertEquals("1.", value) }
        point.assertIsFocused()
    }

    @Test
    fun commaEditsAndPartialValuesStaySeparateFromExactNumbers() {
        val input = NumericInput("-", decimals = true, negative = true, separator = ',')
        assertNull(input.number())
        assertEquals("-0.", input.edit(','))
        assertNull(NumericInput("1.", true, false, ',').number())
        assertNull(NumericInput("-1", true, false, ',').number())
        assertNull(NumericInput("1.1", false, false, ',').number())
        assertNull(NumericInput("1e2", true, true, ',').number())
        assertEquals(BigDecimal("1.20"), NumericInput("1.20", true, true, ',').number())
    }

    @Test
    fun fittedHeadingsAvoidBreakingWordsAndRespectEllipsisAtMinimum() {
        val layouts = mutableMapOf<String, TextLayoutResult>()
        rule.setContent {
            RisoTheme {
                Column {
                    listOf("Welcome", "Welcome home", "電話番号", "ABC שלום", "W".repeat(80)).forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier.width(90.dp),
                            autoSize = RisoTextAutoSize(10.sp, 30.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { layouts[label] = it },
                        )
                    }
                }
            }
        }
        rule.runOnIdle {
            val word = layouts.getValue("Welcome")
            assertEquals(1, word.lineCount)
            assertTrue(word.layoutInput.style.fontSize.value in 11f..29f)
            val heading = layouts.getValue("Welcome home")
            assertEquals(2, heading.lineCount)
            assertEquals("Welcome ".length, heading.getLineStart(1))
            for (label in listOf("電話番号", "ABC שלום")) {
                val layout = layouts.getValue(label)
                assertTrue(layout.layoutInput.style.fontSize.value > 10f)
                assertTrue((0 until layout.lineCount).none { layout.isLineEllipsized(it) })
            }
            val tooLong = layouts.getValue("W".repeat(80))
            assertEquals(10f, tooLong.layoutInput.style.fontSize.value)
            assertTrue(tooLong.isLineEllipsized(1))
        }
    }

    // Every size tried lays the text out again, so a step too fine for its range is widened to 256 sizes.
    @Test
    fun aStepTooFineForItsRangeIsWidened() {
        var size = 0f
        rule.setContent {
            RisoTheme {
                Text(
                    text = "Welcome",
                    modifier = Modifier.width(90.dp),
                    autoSize = RisoTextAutoSize(minFontSize = 10.sp, maxFontSize = 30.sp, stepSize = 0.0001.sp),
                    maxLines = 1,
                    onTextLayout = { size = it.layoutInput.style.fontSize.value },
                )
            }
        }
        rule.runOnIdle {
            val steps = (30f - size) / (20f / 255)
            assertTrue("a size between the two: $size", size in 11f..29f)
            assertEquals("a whole number of the wider steps", steps.roundToInt().toFloat(), steps, 0.001f)
        }
    }

    @Test
    fun autoSizeReservesALayoutForTheMinimumWithinItsAttemptLimit() {
        lateinit var clipped: TextLayoutResult
        rule.setContent {
            RisoTheme {
                Text(
                    text = "Unbreakable",
                    modifier = Modifier.width(24.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { clipped = it },
                )
            }
        }

        rule.runOnIdle {
            assertTrue(clipped.hasVisualOverflow || clipped.isLineEllipsized(0))
            val sizes = mutableListOf<TextUnit>()
            val options = listOf(
                RisoTextAutoSize(10.sp, 30.sp, 0.0001.sp),
                RisoTextAutoSize(29.99927.sp, 30.sp, 0.0000001.sp),
            )
            for (autoSize in options) {
                sizes.clear()
                val result = autoSize.fitFontSize(clipped.layoutInput.text) { size ->
                    sizes.add(size)
                    clipped
                }
                assertEquals(autoSize.minFontSize, result)
                assertEquals(autoSize.maxFontSize, sizes.first())
                assertEquals(autoSize.minFontSize, sizes.last())
                assertTrue("expected at most 256 layouts but got ${sizes.size}", sizes.size <= 256)
            }
        }
    }

    @Test
    fun fitUsesMaximumWhenPossibleAndMinimumForUnbreakableOverflow() {
        val sizes = mutableMapOf<String, Float>()
        rule.setContent {
            RisoTheme {
                Column {
                    listOf("12", "supercalifragilisticexpialidocious").forEach { label ->
                        Text(
                            text = label,
                            modifier = Modifier.width(90.dp),
                            autoSize = RisoTextAutoSize(10.sp, 30.sp),
                            maxLines = 1,
                            onTextLayout = { sizes[label] = it.layoutInput.style.fontSize.value },
                        )
                    }
                }
            }
        }
        rule.runOnIdle {
            assertEquals(30f, sizes["12"])
            assertEquals(10f, sizes["supercalifragilisticexpialidocious"])
        }
    }
}
