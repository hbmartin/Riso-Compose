package me.haroldmartin.riso

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// A point inside a control's square bounds but outside a circular shape drawn in them.
private val CORNER = 2.dp

// Round controls draw a circle, but their whole square touch target must still respond.
@RunWith(AndroidJUnit4::class)
class RisoTouchTargetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val roundControls = RisoShapes(control = CircleShape)

    @Test
    fun roundIconButtonAcceptsTapsInItsCorners() {
        var clicks = 0
        composeRule.setContent {
            RisoTheme(shapes = roundControls) {
                RisoIconButton(onClick = { clicks++ }, contentDescription = null, modifier = Modifier.testTag("button")) {
                    RisoGlyph(glyph = RisoGlyphKind.Check)
                }
            }
        }

        composeRule.onNodeWithTag("button")
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
            .tapCorner()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun roundSwatchAcceptsTapsInItsCorners() {
        val selection = mutableStateOf<RisoColorChoice?>(null)
        composeRule.setContent {
            RisoTheme(shapes = roundControls) {
                RisoColorChooser(selection = selection.value, onSelectionChange = { selection.value = it })
            }
        }

        composeRule.onNodeWithContentDescription("Red").tapCorner().assertIsSelected()
    }

    @Test
    fun roundClickableCardAcceptsTapsInItsCorners() {
        var clicks = 0
        composeRule.setContent {
            RisoTheme(shapes = RisoShapes(surface = CircleShape)) {
                RisoCard(onClick = { clicks++ }, modifier = Modifier.testTag("card")) {
                    RisoGlyph(glyph = RisoGlyphKind.Check)
                }
            }
        }

        composeRule.onNodeWithTag("card").tapCorner()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    private fun SemanticsNodeInteraction.tapCorner(): SemanticsNodeInteraction =
        performTouchInput { click(Offset(x = CORNER.toPx(), y = CORNER.toPx())) }
}
