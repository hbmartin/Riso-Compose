package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun buttonHasMinimumTargetAndDisabledState() {
        composeRule.setContent {
            RisoTheme {
                RisoButton(onClick = {}, enabled = false) { Text("Disabled") }
            }
        }

        composeRule.onNodeWithText("Disabled")
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun switchRowChangesImmediately() {
        composeRule.setContent {
            val checked = remember { mutableStateOf(false) }
            RisoTheme {
                RisoSwitchRow(checked = checked.value, onCheckedChange = { checked.value = it }) {
                    Text("Calendar")
                }
            }
        }

        composeRule.onNodeWithText("Calendar").performClick().assertIsOn()
    }

    @Test
    fun stepperHonorsBounds() {
        val value = mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                RisoStepper(value = value.intValue, onValueChange = { value.intValue = it }, valueRange = 0..1)
            }
        }

        composeRule.onNodeWithContentDescription("Decrease").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Increase").performClick()
        composeRule.runOnIdle { assertEquals(1, value.intValue) }
        composeRule.onNodeWithContentDescription("Increase").assertIsNotEnabled()
    }

    @Test
    fun colorChooserExposesNamedSelectedChoices() {
        composeRule.setContent {
            val selection = remember { mutableStateOf<RisoColorChoice>(RisoColorChoice.Random) }
            RisoTheme {
                RisoColorChooser(
                    selection = selection.value,
                    onSelectionChange = { selection.value = it },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Random").assertIsSelected()
        composeRule.onNodeWithContentDescription("Red").performClick().assertIsSelected()
    }

    @Test
    fun forcedPaneModesRenderExpectedSlots() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    RisoAdaptivePaneLayout(
                        layoutMode = RisoLayoutMode.TwoPane,
                        primaryPane = { Text("Primary") },
                        secondaryPane = { Text("Secondary") },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Primary").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary").assertIsDisplayed()
    }

    @Test
    fun adaptivePaneRetainsStateWhenPaneLambdasChange() {
        val primaryVersion = mutableIntStateOf(0)
        val secondaryVersion = mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                val currentPrimaryVersion = primaryVersion.intValue
                val currentSecondaryVersion = secondaryVersion.intValue
                RisoAdaptivePaneLayout(
                    layoutMode = RisoLayoutMode.TwoPane,
                    primaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) {
                            Text("Primary ${clicks.intValue} v$currentPrimaryVersion")
                        }
                    },
                    secondaryPane = {
                        val clicks = remember { mutableIntStateOf(0) }
                        RisoButton(onClick = { clicks.intValue++ }) {
                            Text("Secondary ${clicks.intValue} v$currentSecondaryVersion")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("Primary 0 v0").performClick()
        composeRule.onNodeWithText("Secondary 0 v0").performClick()
        composeRule.runOnIdle {
            primaryVersion.intValue++
            secondaryVersion.intValue++
        }

        composeRule.onNodeWithText("Primary 1 v1").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary 1 v1").assertIsDisplayed()
    }

    @Test
    fun pickerDialogKeepsActionsOnScreen() {
        composeRule.setContent {
            RisoTheme {
                RisoPickerDialog(
                    onDismissRequest = {},
                    title = { Text("Choose item") },
                    primaryPane = { Box(modifier = Modifier.heightIn(max = 360.dp)) },
                    confirmButton = { RisoButton(onClick = {}) { Text("Done") } },
                    dismissButton = { RisoButton(onClick = {}) { Text("Cancel") } },
                )
            }
        }

        composeRule.onNodeWithText("Done").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun textFieldEditsStateAndAnnouncesError() {
        val state = TextFieldState("b3")
        composeRule.setContent {
            RisoTheme {
                RisoTextField(
                    state = state,
                    label = "Rule",
                    isError = true,
                    supportingText = "Invalid rule",
                )
            }
        }

        composeRule.onNodeWithText("b3").performTextReplacement("b36/s23")
        composeRule.runOnIdle { assertEquals("b36/s23", state.text.toString()) }
        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid rule")).assertExists()
    }
}
