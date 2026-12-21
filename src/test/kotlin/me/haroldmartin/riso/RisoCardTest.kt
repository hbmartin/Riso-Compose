package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RisoCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cardHandlesTouchAndKeysAndRetainsFocusWhenContentChanges() {
        lateinit var input: InputModeManager
        val count = mutableIntStateOf(0)
        val enabled = mutableStateOf(true)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Column {
                    RisoCard(
                        onClick = { count.intValue++ },
                        modifier = Modifier.testTag("clickable"),
                        enabled = enabled.value,
                    ) {
                        Text("Taps: " + count.intValue)
                    }
                    RisoCard(modifier = Modifier.testTag("passive")) { Text("Passive") }
                    RisoCard(onClick = {}, modifier = Modifier.testTag("tiny")) { Box(Modifier.size(1.dp)) }
                }
            }
        }

        composeRule.onNodeWithTag("passive").assertHasNoClickAction()
        composeRule.onNodeWithTag("tiny").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val card = composeRule.onNodeWithTag("clickable")
        card.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performTouchInput { click(Offset(1f, 1f)) }
        card.assertTextEquals("Taps: 1")

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        card.requestFocus().assertIsFocused().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.DirectionCenter)
        }
        card.assertTextEquals("Taps: 3").assertIsFocused()

        composeRule.runOnIdle { enabled.value = false }
        card.assertIsNotEnabled().performTouchInput { click() }
        card.assertTextEquals("Taps: 3")
    }

    @Test
    fun childAndCardTakeTheirOwnClicks() {
        var cardClicks = 0
        var childClicks = 0
        composeRule.setContent {
            RisoTheme {
                RisoCard(onClick = { cardClicks++ }, modifier = Modifier.width(240.dp).testTag("card")) {
                    RisoButton(
                        onClick = { childClicks++ },
                        modifier = Modifier.align(Alignment.CenterEnd).testTag("child"),
                    ) { Text("Child action") }
                }
            }
        }

        composeRule.onNodeWithTag("child").performTouchInput { click() }
        composeRule.runOnIdle {
            assertEquals(1, childClicks)
            assertEquals(0, cardClicks)
        }
        composeRule.onNodeWithTag("card").performTouchInput { click(Offset(1f, centerY)) }
        composeRule.runOnIdle {
            assertEquals(1, childClicks)
            assertEquals(1, cardClicks)
        }
    }
}
