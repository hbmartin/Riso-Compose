package me.haroldmartin.riso

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoListItemTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()

    @Test
    fun theThreePartsAreSeparateTargets() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoListItem(
                    title = { Text("Buy milk") },
                    modifier = Modifier.width(320.dp),
                    onClick = { events += "open" },
                    onClickLabel = "Edit",
                    supporting = { Text("Today") },
                    leading = { RisoCheckbox(checked = true, onCheckedChange = { events += "done $it" }) },
                    trailing = {
                        RisoIconButton(onClick = { events += "delete" }, contentDescription = "Delete") {
                            RisoGlyph(glyph = RisoGlyphKind.Close)
                        }
                    },
                )
            }
        }
        val checkbox = composeRule.onNode(isToggleable()).assertIsOn()
        val body = composeRule.onNodeWithText("Buy milk").assertTextEquals("Buy milk", "Today")
        val delete = composeRule.onNodeWithContentDescription("Delete")

        listOf(checkbox, body, delete).forEach { it.performClick() }

        composeRule.runOnIdle { assertEquals(listOf("done false", "open", "delete"), events) }
        val config = body.fetchSemanticsNode().config
        assertEquals(Role.Button, config.getOrNull(SemanticsProperties.Role))
        assertEquals("Edit", config.getOrNull(SemanticsActions.OnClick)?.label)
        body.assertHeightIsAtLeast(48.dp)
        // They share the row without overlapping, so a tap has only one meaning.
        val bounds = listOf(checkbox, body, delete).map { it.getUnclippedBoundsInRoot() }
        bounds.zipWithNext().forEach { (start, end) -> assertTrue("$start overlaps $end", start.right <= end.left) }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        listOf(checkbox, body, delete).forEach { it.requestFocus().assertIsFocused() }
    }

    @Test
    fun aPlainItemLinesUpWithAClickableOne() {
        composeRule.setContent {
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoListItem(title = { Text("Plain", modifier = Modifier.testTag("plain")) })
                    RisoListItem(
                        title = { Text("Clickable", modifier = Modifier.testTag("clickable")) },
                        onClick = {},
                        enabled = false,
                    )
                }
            }
        }

        composeRule.onNodeWithText("Plain").assertHasNoClickAction()
        composeRule.onNodeWithText("Clickable").assertIsNotEnabled()
        val (plain, clickable) = listOf("plain", "clickable").map { tag ->
            composeRule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        }
        assertEquals(plain.left, clickable.left)
        assertEquals(plain.height, clickable.height)
    }
}
