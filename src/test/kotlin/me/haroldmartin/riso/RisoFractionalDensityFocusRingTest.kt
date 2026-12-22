package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Separate class so Robolectric's native HWUI renderer keeps a single density per test class.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "hdpi")
class RisoFractionalDensityFocusRingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickableCardRingClearsLargeRoundedCornersAtHdpi() = checkFilledCardRing(RoundedCornerShape(64.dp))

    @Test
    fun clickableCardRingClearsLargeCutCornersAtHdpi() = checkFilledCardRing(CutCornerShape(32.dp))

    private fun checkFilledCardRing(shape: CornerBasedShape) {
        lateinit var inputModeManager: InputModeManager
        val controlFocus = FocusRequester()
        val otherFocus = FocusRequester()
        composeRule.setContent {
            inputModeManager = LocalInputModeManager.current
            RisoTheme(shapes = RisoShapes(surface = shape)) {
                Row(
                    modifier = Modifier.background(Color.White).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RisoCard(
                        onClick = {},
                        modifier = Modifier.focusRequester(controlFocus).size(160.dp).testTag("control"),
                    ) {
                        Text("Details", modifier = Modifier.fillMaxSize().background(Color.Gray))
                    }
                    RisoButton(onClick = {}, modifier = Modifier.focusRequester(otherFocus)) { Text("Other") }
                }
            }
        }

        val control = composeRule.onNodeWithTag("control")
        val unfocused = control.captureToImage().toPixelMap()
        composeRule.runOnIdle {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            controlFocus.requestFocus()
        }
        control.assertIsFocused()
        val focused = control.captureToImage().toPixelMap()

        // Verify the focus ring actually rendered and left every pixel of the gray filling content untouched.
        val totalChanged = (0 until focused.width).sumOf { x ->
            (0 until focused.height).count { y -> focused[x, y] != unfocused[x, y] }
        }
        assertTrue("expected focus ring pixels to change at hdpi", totalChanged > 0)

        val id = control.fetchSemanticsNode().id
        val rootNode = composeRule.onNode(SemanticsMatcher("id $id") { node -> node.id == id }, useUnmergedTree = true)
            .fetchSemanticsNode()
        val origin = rootNode.boundsInRoot.topLeft
        val textBounds = rootNode.children
            .filter { child -> child.config.contains(SemanticsProperties.Text) }
            .single()
            .boundsInRoot
            .translate(-origin)
            .roundToIntRect()
        assertTrue("text bounds are empty: $textBounds", textBounds.width > 0 && textBounds.height > 0)
        val interiorChanged = (textBounds.left until textBounds.right).sumOf { x ->
            (textBounds.top until textBounds.bottom).count { y -> focused[x, y] != unfocused[x, y] }
        }
        assertEquals("pixels focus changed inside content at hdpi ($textBounds)", 0, interiorChanged)

        composeRule.runOnIdle { otherFocus.requestFocus() }
        control.assertIsNotFocused()
        assertTrue(unfocused.buffer.contentEquals(control.captureToImage().toPixelMap().buffer))
    }
}
