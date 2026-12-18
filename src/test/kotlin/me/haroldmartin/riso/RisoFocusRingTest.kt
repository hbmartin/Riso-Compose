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
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

private val FRAME_PADDING = 16.dp

// The ring is a 2dp black band with a 1dp white band just inside it. These are the middles of the two bands, measured
// from the control's top edge: along a borderless control's edge, and inset 3dp, past an outlined control's outline.
private val EDGE_RING = listOf(1.dp, 2.5.dp)
private val INSET_RING = listOf(4.dp, 5.5.dp)

private fun displayP3(red: Float, green: Float, blue: Float) =
    Color(red = red, green = green, blue = blue, colorSpace = ColorSpaces.DisplayP3)

// Each test checks the ring the way WCAG measures a focus indicator: focus has to change the ring's pixels by at least
// 3:1, on whatever the control and its host paint, and moving focus on has to restore them.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoFocusRingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val colors = mutableStateOf(RisoColors())

    @Test
    fun linkShowsRingAlongItsEdgeOnlyWhileFocused() {
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
        }
    }

    @Test
    fun strongButtonShowsRingInsideItsOwnOutline() {
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier, emphasis = RisoButtonEmphasis.Strong) {
                Text("Save")
            }
        }
    }

    @Test
    fun tightCardDoesNotClipTheRing() {
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoCard {
                RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
            }
        }
    }

    @Test
    fun ringStandsOutOnABlackCard() {
        colors.value = RisoColors(surface = Color.Black, accent = Color.Black)
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoCard {
                Box(modifier = Modifier.padding(FRAME_PADDING)) {
                    RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
                }
            }
        }
    }

    // The host paints black inside a white card, which Riso can't know about.
    @Test
    fun ringStandsOutOnAHostBackgroundInsideACard() {
        colors.value = RisoColors(accent = Color.White)
        assertRingFollowsFocus(ring = EDGE_RING) { focusModifier ->
            RisoCard {
                Box(modifier = Modifier.background(Color.Black).padding(FRAME_PADDING)) {
                    RisoLink(text = "Help", onClick = {}, modifier = focusModifier)
                }
            }
        }
    }

    @Test
    fun ringStandsOutOnATranslucentLightButton() {
        colors.value = RisoColors(surface = Color.White.copy(alpha = 0.9f), accent = Color.White)
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    @Test
    fun ringStandsOutWithATranslucentAccent() {
        colors.value = RisoColors(surface = Color.Black.copy(alpha = 0.6f), accent = Color.Black.copy(alpha = 0.1f))
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // Wide-gamut colors that an sRGB window clips: the ring has to stand out on the fill as it's actually drawn.
    @Test
    fun ringStandsOutOnWideGamutColors() {
        colors.value = RisoColors(
            surface = displayP3(red = 0.47f, green = 0.02f, blue = 0.13f),
            accent = displayP3(red = 1f, green = 0.26f, blue = 0.2f),
        )
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    // Android blends a translucent fill in the window's color space, not in the colors' own.
    @Test
    fun ringStandsOutOnATranslucentFillOverALinearHost() {
        colors.value = RisoColors(surface = Color.Black.copy(alpha = 0.75f))
        assertRingFollowsFocus(ring = INSET_RING, host = Color.White.convert(ColorSpaces.LinearSrgb)) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    @Test
    fun accentInANonRgbColorSpaceStillDrawsTheRing() {
        colors.value = RisoColors(accent = Color.Black.convert(ColorSpaces.CieLab))
        assertRingFollowsFocus(ring = INSET_RING) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
    }

    @Test
    fun ringSurvivesAThemeChangeWhileFocused() {
        val focus = showFocusable(host = Color.White) { focusModifier ->
            RisoButton(onClick = {}, modifier = focusModifier) { Text("Save") }
        }
        val unfocused = composeRule.onNodeWithTag("control").ringPixels(INSET_RING)
        focus.focusControl()

        composeRule.runOnIdle { colors.value = RisoColors(accent = Color.Red) }

        composeRule.onNodeWithTag("control").assertIsFocused()
        assertStandsOut(unfocused = unfocused, focused = composeRule.onNodeWithTag("control").ringPixels(INSET_RING))
    }

    @Test
    fun ringStandsOutOnADarkSwatch() {
        assertSwatchRingStandsOut(swatch = "Black", accent = RisoColors().accent)
    }

    @Test
    fun ringStandsOutOnASwatchMatchingTheAccent() {
        assertSwatchRingStandsOut(swatch = "Red", accent = RisoPaletteColor.Red.color)
    }

    private fun assertSwatchRingStandsOut(swatch: String, accent: Color) {
        lateinit var inputModeManager: InputModeManager
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme(colors = RisoColors(accent = accent)) {
                RisoColorChooser(selection = null, onSelectionChange = {})
            }
        }
        val unfocused = composeRule.onNodeWithContentDescription(swatch).ringPixels(INSET_RING)
        composeRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithContentDescription(swatch).requestFocus().assertIsFocused()

        assertStandsOut(
            unfocused = unfocused,
            focused = composeRule.onNodeWithContentDescription(swatch).ringPixels(INSET_RING),
        )
    }

    private fun assertRingFollowsFocus(
        ring: List<Dp>,
        host: Color = Color.White,
        control: @Composable (Modifier) -> Unit,
    ) {
        val focus = showFocusable(host = host, control = control)
        val unfocused = composeRule.onNodeWithTag("control").ringPixels(ring)
        focus.focusControl()

        assertStandsOut(unfocused = unfocused, focused = composeRule.onNodeWithTag("control").ringPixels(ring))

        composeRule.runOnIdle { focus.other.requestFocus() }
        composeRule.onNodeWithTag("control").assertIsNotFocused()

        assertEquals("ring still drawn after focus moved on", unfocused, composeRule.onNodeWithTag("control").ringPixels(ring))
    }

    // At least one band of the ring has to differ from what was there before focus by WCAG's 3:1.
    private fun assertStandsOut(unfocused: List<Color>, focused: List<Color>) {
        val contrast = focused.zip(unfocused) { band, before -> contrastRatio(band, before) }.max()
        assertTrue(
            "focus changes the ring's pixels from $unfocused to $focused, at most $contrast:1",
            contrast >= MINIMUM_FOCUS_CONTRAST,
        )
    }

    private fun showFocusable(host: Color, control: @Composable (Modifier) -> Unit): Focus {
        val focus = Focus(control = FocusRequester(), other = FocusRequester())
        composeRule.setContent {
            focus.inputModeManager = LocalInputModeManager.current
            RisoTheme(colors = colors.value) {
                Row(
                    modifier = Modifier.background(host).padding(FRAME_PADDING),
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

    // Samples the node's pixels at the horizontal center, at each depth below its top edge.
    private fun SemanticsNodeInteraction.ringPixels(depths: List<Dp>): List<Color> {
        val pixels = captureToImage().toPixelMap()
        return depths.map { depth -> pixels[pixels.width / 2, with(composeRule.density) { depth.toPx().toInt() }] }
    }

    private class Focus(val control: FocusRequester, val other: FocusRequester) {
        lateinit var inputModeManager: InputModeManager
    }

    private companion object {
        // WCAG's minimum contrast for a focus indicator against the colors next to it.
        const val MINIMUM_FOCUS_CONTRAST = 3f
    }
}
