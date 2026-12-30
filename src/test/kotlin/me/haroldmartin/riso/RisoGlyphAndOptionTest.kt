package me.haroldmartin.riso

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoGlyphAndOptionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun glyphDefaultsTo24dpAndCallerSizeWins() {
        composeRule.setContent {
            RisoTheme {
                RisoGlyph(glyph = RisoGlyphKind.ArrowUp, modifier = Modifier.testTag("default"))
                RisoGlyph(
                    glyph = RisoGlyphKind.Close,
                    modifier = Modifier.testTag("sized").size(28.dp),
                    strokeWidth = 4.dp,
                )
            }
        }

        composeRule.onNodeWithTag("default").assertWidthIsEqualTo(24.dp).assertHeightIsEqualTo(24.dp)
        composeRule.onNodeWithTag("sized").assertWidthIsEqualTo(28.dp).assertHeightIsEqualTo(28.dp)
    }

    @Test
    fun everyGlyphDraws() {
        composeRule.setContent {
            RisoTheme {
                RisoGlyphKind.entries.forEach { glyph ->
                    RisoGlyph(glyph = glyph, modifier = Modifier.testTag(glyph.name))
                }
            }
        }

        RisoGlyphKind.entries.forEach { glyph ->
            composeRule.onNodeWithTag(glyph.name).assertWidthIsEqualTo(24.dp)
        }
    }

    @Test
    fun disclosureUsesCallerSizeAndDescription() {
        composeRule.setContent {
            RisoTheme {
                RisoDisclosure(expanded = true, contentDescription = "Collapse")
            }
        }

        composeRule.onNodeWithContentDescription("Collapse").assertWidthIsEqualTo(16.dp)
    }

    @Test
    fun checkboxRowTogglesWithGlyphCheck() {
        val checked = mutableStateOf(false)
        composeRule.setContent {
            RisoTheme {
                RisoCheckboxRow(checked = checked.value, onCheckedChange = { checked.value = it }) {
                    Text("Wrap edges")
                }
            }
        }

        composeRule.onNodeWithText("Wrap edges").assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun pairOptionGroupSelectsByValue() {
        val selected = mutableStateOf(2)
        composeRule.setContent {
            RisoTheme {
                RisoOptionGroup(
                    options = listOf("One" to 1, "Two" to 2),
                    selected = selected.value,
                    onSelectionChange = { selected.value = it },
                    label = "Count",
                )
            }
        }

        // The label stays in the semantics tree for Explore-by-Touch and View Translation, grouped with the choices.
        composeRule.onNodeWithText("Count").assertExists()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
        composeRule.onNode(
            hasAnyChild(hasText("Count")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.IsTraversalGroup),
        ).assertExists()
        composeRule.onNode(isSelectable() and hasText("Two")).assertIsSelected()
        composeRule.onNode(isSelectable() and hasText("One")).performClick()
        composeRule.runOnIdle { assertEquals(1, selected.value) }
    }

    @Test
    fun pairOptionGroupShowsAllOptionsForUnknownSelection() {
        composeRule.setContent {
            RisoTheme {
                RisoOptionGroup(
                    options = listOf("One" to 1, "Two" to 2),
                    selected = 3,
                    onSelectionChange = {},
                    label = "Count",
                )
            }
        }

        composeRule.onNodeWithText("Count").assertExists()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertExists()
        composeRule.onAllNodesWithText("One").assertCountEquals(1)
        composeRule.onNode(isSelectable() and hasText("One")).assertIsNotSelected()
        composeRule.onNode(isSelectable() and hasText("Two")).assertIsNotSelected()
    }

    @Test
    fun blankOptionGroupLabelIsOmitted() {
        composeRule.setContent {
            RisoTheme {
                RisoOptionGroup(
                    options = listOf("One" to 1, "Two" to 2),
                    selected = 1,
                    onSelectionChange = {},
                    label = "   ",
                )
            }
        }

        composeRule.onNodeWithText("   ").assertDoesNotExist()
    }

    @Test
    fun optionGroupSelectsOnlyTheFirstOfEqualValues() {
        composeRule.setContent {
            RisoTheme {
                RisoOptionGroup(
                    options = listOf("Automatic" to 0, "System default" to 0, "Ten" to 10),
                    selected = 0,
                    onSelectionChange = {},
                )
            }
        }

        composeRule.onNode(isSelectable() and hasText("Automatic")).assertIsSelected()
        composeRule.onNode(isSelectable() and hasText("System default")).assertIsNotSelected()
    }

    @Test
    fun radioGroupSelectsOnlyTheFirstOfEqualOptions() {
        composeRule.setContent {
            RisoTheme {
                RisoRadioGroup(options = listOf("Same", "Same", "Other"), selected = "Same", onSelectionChange = {}) {
                    Text(it)
                }
            }
        }

        composeRule.onAllNodes(isSelectable() and hasText("Same")).assertCountEquals(2)
        composeRule.onAllNodes(isSelectable() and hasText("Same"))[0].assertIsSelected()
        composeRule.onAllNodes(isSelectable() and hasText("Same"))[1].assertIsNotSelected()
    }
}

