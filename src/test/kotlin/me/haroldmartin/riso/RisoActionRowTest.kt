package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoActionRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startMarkIsAButtonWithNoDisclosureState() = exercise(RisoMarkPosition.Start)

    @Test
    fun endMarkIsAButtonWithNoDisclosureState() = exercise(RisoMarkPosition.End)

    // A launcher that announced "collapsed" and offered "expand" would promise inline content it doesn't have.
    private fun exercise(position: RisoMarkPosition) {
        lateinit var input: InputModeManager
        val enabled = mutableStateOf(true)
        val clicks = mutableIntStateOf(0)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoActionRow(
                    onClick = { clicks.intValue++ },
                    modifier = Modifier.width(280.dp).testTag("row"),
                    enabled = enabled.value,
                    markPosition = position,
                ) {
                    Text("Pattern")
                    Text("Glider")
                }
            }
        }
        val row = composeRule.onNodeWithTag("row")
        row.assertHeightIsAtLeast(48.dp).assertTextEquals("Pattern", "Glider")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Collapse))
        composeRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(isFocusable(), useUnmergedTree = true).assertCountEquals(1)
        // The mark, the label and the empty space between them all take the click.
        listOf(12.dp, 72.dp, 140.dp, 268.dp).forEachIndexed { index, x ->
            row.performTouchInput { click(Offset(x.toPx(), centerY)) }
            composeRule.runOnIdle { assertEquals(index + 1, clicks.intValue) }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        row.requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle { assertEquals(5, clicks.intValue) }

        composeRule.runOnIdle { enabled.value = false }
        row.assertIsNotEnabled().performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(5, clicks.intValue) }
    }

    // With the default tokens the ellipsis is as wide as a checkbox, so labels in a mixed column start together.
    @Test
    fun startMarkLinesUpWithACheckboxRowLabel() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(280.dp)) {
                    RisoCheckboxRow(checked = false, onCheckedChange = {}) {
                        Text("Wrap edges", modifier = Modifier.testTag("checkbox"))
                    }
                    RisoActionRow(onClick = {}) { Text("Pattern", modifier = Modifier.testTag("action")) }
                }
            }
        }

        assertEquals(label("checkbox").left, label("action").left, 0.5f)
    }

    @Test
    fun endMarkSitsAtTheFarEndInLtr() = checkEndMark(LayoutDirection.Ltr)

    @Test
    fun endMarkSitsAtTheFarEndInRtl() = checkEndMark(LayoutDirection.Rtl)

    // The content starts at the ring's edge. A label that fills the row still leaves the mark its width and gap.
    private fun checkEndMark(direction: LayoutDirection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    Column(modifier = Modifier.width(280.dp)) {
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("short"),
                            markPosition = RisoMarkPosition.End,
                        ) { Text("Pattern", modifier = Modifier.testTag("shortLabel")) }
                        RisoActionRow(
                            onClick = {},
                            modifier = Modifier.testTag("filled"),
                            markPosition = RisoMarkPosition.End,
                        ) { Text("Pattern", modifier = Modifier.weight(1f).testTag("filledLabel")) }
                    }
                }
            }
        }
        val density = composeRule.density
        val depth = with(density) { RisoThemeDefaults.borders.ringDepth().toPx() }
        val markRoom = with(density) { (24.dp + RisoThemeDefaults.spacing.small).toPx() }
        val isLtr = direction == LayoutDirection.Ltr

        val short = row("short")
        val shortLabel = label("shortLabel")
        val start = if (isLtr) shortLabel.left - short.left else short.right - shortLabel.right
        assertEquals(depth, start, 1f)

        val filled = row("filled")
        val filledLabel = label("filledLabel")
        val end = if (isLtr) filled.right - filledLabel.right else filledLabel.left - filled.left
        assertEquals(depth + markRoom, end, 1f)
    }

    private fun row(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun label(tag: String): Rect =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
}
