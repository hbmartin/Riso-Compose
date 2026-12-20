package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoControlRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun checkbox() = exercise(Role.Checkbox)

    @Test
    fun switch() = exercise(Role.Switch)

    @Test
    fun radio() = exercise(Role.RadioButton)

    @Test
    fun disclosure() = exercise(Role.Button)

    private fun exercise(role: Role) {
        lateinit var input: InputModeManager
        val enabled = mutableStateOf(true)
        val calls = mutableListOf<Boolean>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                val modifier = Modifier.width(280.dp).testTag("row")
                val content: @Composable RowScope.() -> Unit = {
                    Text("Name\nAccount", Modifier.weight(1f))
                    Text("+")
                }
                val change: (Boolean) -> Unit = { calls.add(it) }
                when (role) {
                    Role.Checkbox -> RisoCheckboxRow(false, change, modifier, enabled.value, content)
                    Role.Switch -> RisoSwitchRow(false, change, modifier, enabled.value, content)
                    Role.RadioButton -> RisoRadioRow(false, { change(true) }, modifier, enabled.value, content)
                    Role.Button -> RisoDisclosureRow(false, change, modifier, enabled.value, content)
                    else -> error("Unexpected role")
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        row.assertHeightIsAtLeast(48.dp).assertTextEquals("Name\nAccount", "+")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role))
        when (role) {
            Role.Checkbox, Role.Switch -> row.assertIsOff()
            Role.RadioButton -> row.assertIsNotSelected()
            Role.Button -> row.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        }
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(isFocusable(), useUnmergedTree = true).assertCountEquals(1)
        listOf(12.dp, 72.dp, 240.dp).forEachIndexed { index, x ->
            row.performTouchInput { click(Offset(x.toPx(), centerY)) }
            composeRule.runOnIdle { assertEquals(List(index + 1) { true }, calls) }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        row.requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle { assertEquals(List(4) { true }, calls) }

        composeRule.runOnIdle { enabled.value = false }
        row.assertIsNotEnabled().performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(4, calls.size) }
        // A disabled disclosure offers no expand action to accessibility services either.
        if (role == Role.Button) row.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
    }

    // A parent sizing a row to its content gets the size measuring gives it: the label keeps the width left
    // after the mark and the gap, instead of wrapping beside a mark reported as wide as the whole row.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun parentIntrinsicSizesMatchMeasuredRows() {
        val short = "Wrap edges"
        val wrapping = "A considerably longer action row label that wraps onto another line"
        var textWidth = 0
        composeRule.setContent {
            RisoTheme {
                textWidth = rememberTextMeasurer().measure(text = short, style = RisoTheme.typography.body).size.width
                Column(modifier = Modifier.width(280.dp)) {
                    RisoCheckboxRow(false, {}, Modifier.testTag("measured")) { Text(short) }
                    RisoActionRow({}, Modifier.testTag("measuredEnd"), markPosition = RisoMarkPosition.End) {
                        Text(wrapping, Modifier.testTag("measuredEndLabel"))
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Min).testTag("min")) {
                        RisoCheckboxRow(false, {}, Modifier.weight(1f)) { Text(short) }
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Max).testTag("maxEnd")) {
                        RisoActionRow({}, Modifier.weight(1f), markPosition = RisoMarkPosition.End) {
                            Text(wrapping, Modifier.testTag("maxEndLabel"))
                        }
                    }
                    Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                        RisoCheckboxRow(false, {}, Modifier.testTag("fitted")) {
                            Text(short, Modifier.testTag("fittedLabel"))
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("min").assertHeightIsEqualTo(heightOf("measured"))
        composeRule.onNodeWithTag("maxEnd").assertHeightIsEqualTo(heightOf("measuredEnd"))
        assertTrue("expected the end-marked label to wrap", lineCount("measuredEndLabel") > 1)
        assertEquals(lineCount("measuredEndLabel"), lineCount("maxEndLabel"))

        val fitted = with(composeRule.density) {
            textWidth.toDp() + RisoThemeDefaults.borders.ringDepth() * 2 + RisoThemeDefaults.layout.glyphSize +
                RisoThemeDefaults.spacing.small
        }
        composeRule.onNodeWithTag("fitted").assertWidthIsEqualTo(fitted)
        assertEquals(1, lineCount("fittedLabel"))
    }

    private fun heightOf(tag: String): Dp = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().height

    private fun lineCount(tag: String): Int {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> assertTrue(getLayout(layouts)) }
        return layouts.single().lineCount
    }
}
