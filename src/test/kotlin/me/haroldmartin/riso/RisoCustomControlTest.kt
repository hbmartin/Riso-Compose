package me.haroldmartin.riso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

// The modifiers an app builds its own controls from. RisoFocusRingTest covers how the ring looks.
@RunWith(AndroidJUnit4::class)
class RisoCustomControlTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val control: SemanticsNodeInteraction get() = composeRule.onNodeWithTag("control")

    @Test
    fun clickableAnnouncesItsRoleAndWhatAClickDoes() {
        composeRule.setContent {
            RisoTheme {
                Text(
                    text = "Groceries",
                    modifier = Modifier
                        .testTag("control")
                        .risoClickable(role = Role.Button, onClickLabel = "Open the list", onClick = {}),
                )
            }
        }

        val semantics = control.fetchSemanticsNode().config
        assertEquals(Role.Button, semantics.getOrNull(SemanticsProperties.Role))
        assertEquals("Open the list", semantics.getOrNull(SemanticsActions.OnClick)?.label)
    }

    @Test
    fun clickableRespondsToTouchAndKeysOnlyWhileEnabled() {
        var clicks by mutableIntStateOf(0)
        var isEnabled by mutableStateOf(true)
        lateinit var inputMode: InputModeManager
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                Box(
                    modifier = Modifier
                        .testTag("control")
                        .size(48.dp)
                        .risoClickable(enabled = isEnabled, onClick = { clicks++ }),
                )
            }
        }

        control.performClick()
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        control.requestFocus()
        control.performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle { assertEquals(2, clicks) }

        isEnabled = false
        control.assertIsNotEnabled()
        control.performClick()
        composeRule.runOnIdle { assertEquals(2, clicks) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun oneModifierOnTwoControlsMarksOnlyTheFocusedOne() {
        lateinit var inputMode: InputModeManager
        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                val clickable = Modifier.risoClickable(onClick = {}).size(48.dp)
                Column {
                    Box(modifier = Modifier.testTag("control").then(clickable))
                    Box(modifier = Modifier.testTag("other").then(clickable))
                }
            }
        }
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val other = composeRule.onNodeWithTag("other")

        control.requestFocus()
        assertEquals(true to false, control.hasRing() to other.hasRing())
        other.requestFocus()
        assertEquals(false to true, control.hasRing() to other.hasRing())
    }

    private fun SemanticsNodeInteraction.hasRing(): Boolean =
        captureToImage().toPixelMap().let { pixels -> pixels[0, pixels.height / 2] == Color.Black }

    @Test
    fun clickableBeforeAClipKeepsTheCornersTouchable() {
        var clicks by mutableIntStateOf(0)
        composeRule.setContent {
            RisoTheme {
                Box(
                    modifier = Modifier
                        .testTag("control")
                        .size(48.dp)
                        .risoClickable(outline = CircleShape, onClick = { clicks++ })
                        .clip(CircleShape),
                )
            }
        }

        control.performTouchInput { click(Offset(x = 1f, y = 1f)) }

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun ringPaddingAddsTheRingsDepthOnEverySide() {
        composeRule.setContent {
            RisoTheme(borders = RisoBorders(standard = 2.dp, strong = 4.dp)) {
                Box(modifier = Modifier.testTag("control").risoFocusRingPadding()) {
                    Box(modifier = Modifier.size(40.dp))
                }
            }
        }

        val bounds = control.getBoundsInRoot()
        assertEquals(52f, bounds.width.value, 0.5f)
        assertEquals(52f, bounds.height.value, 0.5f)
    }
}
