package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

private val FRAME_PADDING = 16.dp

// The ring's stroke spans 1dp to 3dp outside the control, so a pixel 2dp outside lies on it.
private val RING_OFFSET = 2.dp

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoFocusRingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun linkShowsRingOnlyWhileFocused() {
        assertRingFollowsFocus { focusModifier ->
            RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
        }
    }

    @Test
    fun strongButtonShowsRingOutsideItsOwnOutline() {
        assertRingFollowsFocus { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier, emphasis = RisoButtonEmphasis.Strong) {
                Text("Save")
            }
        }
    }

    private fun assertRingFollowsFocus(control: @Composable (Modifier) -> Unit) {
        lateinit var inputModeManager: InputModeManager
        val controlFocus = FocusRequester()
        val otherFocus = FocusRequester()
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme {
                Row(
                    modifier = Modifier.testTag("frame").background(Color.White).padding(FRAME_PADDING),
                    horizontalArrangement = Arrangement.spacedBy(FRAME_PADDING),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    control(Modifier.focusRequester(controlFocus).testTag("control"))
                    RisoButton(onClick = {}, modifier = Modifier.focusRequester(otherFocus)) { Text("Other") }
                }
            }
        }
        composeRule.runOnIdle {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            controlFocus.requestFocus()
        }
        composeRule.onNodeWithTag("control").assertIsFocused()

        assertTrue("ring missing while focused", ringPixelIsDark())

        composeRule.runOnIdle { otherFocus.requestFocus() }
        composeRule.onNodeWithTag("control").assertIsNotFocused()

        assertFalse("ring still drawn after focus moved on", ringPixelIsDark())
    }

    private fun ringPixelIsDark(): Boolean {
        val pixels = composeRule.onNodeWithTag("frame").captureToImage().toPixelMap()
        val x = with(composeRule.density) { (FRAME_PADDING - RING_OFFSET).roundToPx() }
        return pixels[x, pixels.height / 2].luminance() < DARK_LUMINANCE
    }

    private companion object {
        const val DARK_LUMINANCE = 0.5f
    }
}
