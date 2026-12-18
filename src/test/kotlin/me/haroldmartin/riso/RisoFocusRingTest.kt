package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

private val FRAME_PADDING = 16.dp

// A borderless control's ring spans 0dp to 2dp inside its edge.
private val EDGE_RING = 1.dp

// An outlined control's ring spans 3dp to 5dp inside its edge, clear of even a strong 2dp outline.
private val INSET_RING = 4.dp

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoFocusRingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colors = mutableStateOf(RisoColors())

    @Test
    fun linkShowsRingAlongItsEdgeOnlyWhileFocused() {
        assertRingFollowsFocus(ringDepth = EDGE_RING) { focusModifier ->
            RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
        }
    }

    @Test
    fun strongButtonShowsRingInsideItsOwnOutline() {
        assertRingFollowsFocus(ringDepth = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier, emphasis = RisoButtonEmphasis.Strong) {
                Text("Save")
            }
        }
    }

    @Test
    fun tightCardDoesNotClipTheRing() {
        assertRingFollowsFocus(ringDepth = INSET_RING) { focusModifier ->
            RisoCard {
                RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
            }
        }
    }

    // A link paints no fill, so its ring can't know its backdrop and must keep the accent: here, black on the white
    // host, even though the theme's surface is black too.
    @Test
    fun transparentControlKeepsTheAccentOverAnUnknownBackdrop() {
        colors.value = RisoColors(surface = Color.Black, accent = Color.Black)
        assertRingFollowsFocus(ringDepth = EDGE_RING) { focusModifier ->
            RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
        }
    }

    // Inside a black card the link's ring sits on black that Riso painted, so it can't keep the black accent.
    @Test
    fun transparentControlStandsOutOnARisoSurface() {
        colors.value = RisoColors(surface = Color.Black, accent = Color.Black)
        val focus = showFocusable { focusModifier ->
            RisoCard {
                Box(modifier = Modifier.padding(FRAME_PADDING)) {
                    RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
                }
            }
        }
        focus.focusControl()

        val contrast = contrastRatio(ringPixel(EDGE_RING), Color.Black)
        assertTrue("ring on the black card has contrast $contrast", contrast >= MINIMUM_FOCUS_CONTRAST)

        composeRule.runOnIdle { focus.other.requestFocus() }
        composeRule.onNodeWithTag("control").assertIsNotFocused()

        assertEquals("card after focus moved on", Color.Black, ringPixel(EDGE_RING))
    }

    @Test
    fun accentInANonRgbColorSpaceStillDrawsTheRing() {
        colors.value = RisoColors(accent = Color.Black.convert(ColorSpaces.CieLab))
        assertRingFollowsFocus(ringDepth = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    @Test
    fun ringSurvivesAThemeChangeWhileFocused() {
        showFocusable { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }.focusControl()

        composeRule.runOnIdle { colors.value = RisoColors(accent = Color.Red) }

        composeRule.onNodeWithTag("control").assertIsFocused()
        assertEquals(Color.Red, ringPixel(INSET_RING))
    }

    @Test
    fun ringStandsOutOnADarkSwatch() {
        assertSwatchRingStandsOut(swatch = "Black", fill = RisoPaletteColor.Black.color, accent = RisoColors().accent)
    }

    @Test
    fun ringStandsOutOnASwatchMatchingTheAccent() {
        val red = RisoPaletteColor.Red.color
        assertSwatchRingStandsOut(swatch = "Red", fill = red, accent = red)
    }

    private fun assertSwatchRingStandsOut(swatch: String, fill: Color, accent: Color) {
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme(colors = RisoColors(accent = accent)) {
                RisoColorChooser(selection = null, onSelectionChange = {})
            }
        }
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription(swatch).requestFocus().assertIsFocused()

        val pixels = composeRule.onNodeWithContentDescription(swatch).captureToImage().toPixelMap()
        val ring = pixels[pixels.width / 2, with(composeRule.density) { INSET_RING.roundToPx() }]
        val contrast = contrastRatio(ring, fill)
        assertTrue("ring on $swatch has contrast $contrast", contrast >= MINIMUM_FOCUS_CONTRAST)
    }

    private fun assertRingFollowsFocus(ringDepth: Dp, control: @Composable (Modifier) -> Unit) {
        val focus = showFocusable(control)
        focus.focusControl()

        assertTrue("ring missing while focused", ringPixel(ringDepth).luminance() < DARK_LUMINANCE)

        composeRule.runOnIdle { focus.other.requestFocus() }
        composeRule.onNodeWithTag("control").assertIsNotFocused()

        assertFalse("ring still drawn after focus moved on", ringPixel(ringDepth).luminance() < DARK_LUMINANCE)
    }

    private fun showFocusable(control: @Composable (Modifier) -> Unit): Focus {
        val focus = Focus(control = FocusRequester(), other = FocusRequester())
        composeRule.setContent {
            focus.inputModeManager = LocalInputModeManager.current
            RisoTheme(colors = colors.value) {
                Row(
                    modifier = Modifier.background(Color.White).padding(FRAME_PADDING),
                    horizontalArrangement = Arrangement.spacedBy(FRAME_PADDING),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    control(Modifier.focusRequester(focus.control).testTag("control"))
                    RisoButton(onClick = {}, modifier = Modifier.focusRequester(focus.other)) { Text("Other") }
                }
            }
        }
        return focus
    }

    private fun Focus.focusControl() {
        composeRule.runOnIdle {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            control.requestFocus()
        }
        composeRule.onNodeWithTag("control").assertIsFocused()
    }

    // Samples the control's own pixels at the horizontal center, ringDepth below its top edge.
    private fun ringPixel(ringDepth: Dp): Color {
        val pixels = composeRule.onNodeWithTag("control").captureToImage().toPixelMap()
        val y = with(composeRule.density) { ringDepth.roundToPx() }
        return pixels[pixels.width / 2, y]
    }

    private class Focus(val control: FocusRequester, val other: FocusRequester) {
        lateinit var inputModeManager: InputModeManager
    }

    private companion object {
        const val DARK_LUMINANCE = 0.5f

        // WCAG's minimum contrast for a focus indicator against the colors next to it.
        const val MINIMUM_FOCUS_CONTRAST = 3f
    }
}
