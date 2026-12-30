package me.haroldmartin.riso

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoAccessibilityFixesTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun iconButtonCarriesItsDescription() {
        composeRule.setContent {
            RisoTheme {
                RisoIconButton(onClick = {}, contentDescription = "Close") { RisoGlyph(glyph = RisoGlyphKind.Close) }
            }
        }
        composeRule.onNodeWithContentDescription("Close").assertHasClickAction()
    }

    @Test
    fun stepperNamesItsButtonsAndAnnouncesTheValue() {
        val value = mutableIntStateOf(2)
        composeRule.setContent {
            RisoTheme {
                RisoStepper(
                    value = value.intValue,
                    onValueChange = { value.intValue = it },
                    valueRange = 0..5,
                    label = "Copies",
                )
            }
        }
        composeRule.onNodeWithContentDescription("Decrease Copies")
            .assertHasClickAction()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
        composeRule.onNodeWithContentDescription("Increase Copies")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            .performClick()
        composeRule.onNode(hasText("3"), useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.runOnIdle { assertEquals(3, value.intValue) }
    }

    @Test
    fun stepperWithBlankLabelUsesUnnamedDescriptions() {
        composeRule.setContent {
            RisoTheme {
                RisoStepper(value = 2, onValueChange = {}, valueRange = 0..5, label = "   ")
            }
        }
        composeRule.onNodeWithText("   ").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Decrease").assertHasClickAction()
        composeRule.onNodeWithContentDescription("Increase").assertHasClickAction()
    }

    @Test
    fun pickerTitleIsAHeadingAndNamesTheDialog() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(onDismissRequest = {}, title = "Choose a color", primaryPane = { Text("Pane") })
            }
        }
        composeRule.onNodeWithText("Choose a color").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Choose a color")).assertExists()
    }

    @Test
    fun expandableSectionKeepsItsStateAcrossRecreation() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            RisoTheme {
                RisoExpandableSection(title = { Text("Details") }) { Text("Hidden body") }
            }
        }
        composeRule.onNodeWithText("Details").performClick()
        composeRule.onNodeWithText("Hidden body").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("Hidden body").assertIsDisplayed()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).assertExists()
    }
}
