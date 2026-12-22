package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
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
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isNotFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cardHandlesTouchAndKeysAndRetainsFocusWhenContentChanges() {
        lateinit var input: InputModeManager
        val count = mutableIntStateOf(0)
        val enabled = mutableStateOf(true)
        var cardContentColor = Color.Unspecified
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                CompositionLocalProvider(LocalContentColor provides Color.Red) {
                    Column {
                        RisoCard(
                            onClick = { count.intValue++ },
                            modifier = Modifier.testTag("clickable"),
                            enabled = enabled.value,
                        ) {
                            cardContentColor = LocalContentColor.current
                            Text("Taps: " + count.intValue)
                        }
                        RisoCard(modifier = Modifier.testTag("passive")) { Text("Passive") }
                        RisoCard(onClick = {}, modifier = Modifier.testTag("tiny")) { Box(Modifier.size(1.dp)) }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("passive").assertHasNoClickAction().assert(isNotFocusable())
        composeRule.onNodeWithTag("tiny").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeRule.runOnIdle { assertEquals(RisoThemeDefaults.colors.content, cardContentColor) }

        val card = composeRule.onNodeWithTag("clickable")
        card.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performTouchInput { click(Offset(1f, 1f)) }
        card.assertTextEquals("Taps: 1")

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        card.requestFocus().assertIsFocused().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.DirectionCenter)
            pressKey(Key.Spacebar)
        }
        card.assertTextEquals("Taps: 4").assertIsFocused()

        composeRule.runOnIdle { enabled.value = false }
        card.assertIsNotEnabled().assert(isNotFocusable())
        card.performTouchInput { click() }
        card.performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Spacebar)
        }
        card.assertTextEquals("Taps: 4")
        composeRule.runOnIdle { assertEquals(RisoThemeDefaults.colors.disabled, cardContentColor) }
    }

    @Test
    fun childAndCardTakeTheirOwnClicksAndFocus() {
        lateinit var input: InputModeManager
        var cardClicks = 0
        var childClicks = 0
        val cardEnabled = mutableStateOf(true)
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                RisoCard(
                    onClick = { cardClicks++ },
                    modifier = Modifier.width(320.dp).testTag("card"),
                    enabled = cardEnabled.value,
                ) {
                    Text("Card label", modifier = Modifier.align(Alignment.CenterStart))
                    RisoButton(
                        onClick = { childClicks++ },
                        modifier = Modifier.align(Alignment.CenterEnd).testTag("child"),
                    ) { Text("Child action") }
                }
            }
        }

        val card = composeRule.onNodeWithTag("card")
        val child = composeRule.onNodeWithTag("child")

        child.performTouchInput { click() }
        composeRule.runOnIdle {
            assertEquals(1, childClicks)
            assertEquals(0, cardClicks)
        }
        card.performTouchInput { click(Offset(1f, centerY)) }
        composeRule.runOnIdle {
            assertEquals(1, childClicks)
            assertEquals(1, cardClicks)
        }

        child.performSemanticsAction(SemanticsActions.OnClick)
        card.performSemanticsAction(SemanticsActions.OnClick)
        composeRule.runOnIdle {
            assertEquals(2, childClicks)
            assertEquals(2, cardClicks)
        }

        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        child.requestFocus().assertIsFocused()
        card.assertIsNotFocused()
        child.performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle {
            assertEquals(3, childClicks)
            assertEquals(2, cardClicks)
        }

        composeRule.runOnIdle { cardEnabled.value = false }
        card.assertIsNotEnabled()
        child.performClick()
        composeRule.runOnIdle {
            assertEquals(4, childClicks)
            assertEquals(2, cardClicks)
        }
    }

    @Test
    fun passiveSurfacesDrawAHairlineOutline() {
        composeRule.setContent {
            RisoTheme {
                Column {
                    RisoSurface(modifier = Modifier.testTag("surface"), borderWidth = Dp.Hairline) {
                        Box(Modifier.size(48.dp))
                    }
                    RisoCard(modifier = Modifier.testTag("card"), borderWidth = Dp.Hairline) {
                        Box(Modifier.size(48.dp))
                    }
                }
            }
        }

        listOf("surface", "card").forEach { tag ->
            val pixels = composeRule.onNodeWithTag(tag).captureToImage().toPixelMap()
            assertEquals("$tag outline", RisoThemeDefaults.colors.outline, pixels[pixels.width / 2, 0])
            assertEquals("$tag fill", RisoThemeDefaults.colors.surface, pixels[pixels.width / 2, 2])
        }
    }

    @Test
    fun customContentPaddingAndBorderEdgeCasesWorkCleanly() {
        val disabledColor = Color(0xFF708090)
        composeRule.setContent {
            RisoTheme(
                colors = RisoColors(disabled = disabledColor),
                layout = RisoLayoutTokens(minimumTouchTarget = 64.dp),
            ) {
                Column {
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.height(48.dp).testTag("compact"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text("Compact label", modifier = Modifier.testTag("compactLabel"))
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.widthIn(min = 24.dp).testTag("minTarget"),
                    ) {
                        Box(Modifier.size(1.dp))
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("unspecifiedBorder"),
                        borderWidth = Dp.Unspecified,
                    ) {
                        Text("Unspecified border")
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("noBorder"),
                        borderWidth = 0.dp,
                    ) {
                        Text("No border")
                    }
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.testTag("disabledOutline"),
                        enabled = false,
                        borderWidth = 4.dp,
                    ) {
                        Text("Disabled")
                    }
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("compactLabel", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("compact clickable card clipped body text", layouts.single().didOverflowHeight)

        composeRule.onNodeWithTag("minTarget").assertWidthIsAtLeast(64.dp).assertHeightIsAtLeast(64.dp)
        composeRule.onNodeWithTag("unspecifiedBorder").assertWidthIsAtLeast(64.dp)

        val noBorderPixels = composeRule.onNodeWithTag("noBorder").captureToImage().toPixelMap()
        assertEquals(Color.White, noBorderPixels[noBorderPixels.width / 2, 0])

        val disabledPixels = composeRule.onNodeWithTag("disabledOutline").captureToImage().toPixelMap()
        assertEquals(disabledColor, disabledPixels[disabledPixels.width / 2, 1])
    }
}
