package me.haroldmartin.riso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val COUNT = 12

// Counts the black ticks by the color in the middle of each. Gray ones are the theme's disabled color.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xhdpi")
class RisoTickRingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun filledTicks(filled: Int, direction: LayoutDirection = LayoutDirection.Ltr): List<Int> {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    Box(modifier = Modifier.background(Color.White)) {
                        RisoTickRing(filled = filled, modifier = Modifier.size(200.dp).testTag("ring"), count = COUNT)
                    }
                }
            }
        }
        val pixels = composeRule.onNodeWithTag("ring").captureToImage().toPixelMap()
        return (0 until COUNT).filter { index -> pixels.tick(index).luminance() < 0.05f }
    }

    // The middle of a tick is 9dp, half of the longest tick, from the ring's edge.
    private fun PixelMap.tick(index: Int): Color {
        val angle = 2 * PI * index / COUNT - PI / 2
        val radius = with(composeRule.density) { (100.dp - 10.dp).toPx() }
        val point = Offset(x = cos(angle).toFloat(), y = sin(angle).toFloat()) * radius
        return this[(width / 2 + point.x).roundToInt(), (height / 2 + point.y).roundToInt()]
    }

    @Test
    fun ticksFillClockwiseFromTheTop() = assertEquals(listOf(0, 1, 2), filledTicks(filled = 3))

    @Test
    fun ticksFillClockwiseInRtlToo() =
        assertEquals(listOf(0, 1, 2), filledTicks(filled = 3, direction = LayoutDirection.Rtl))

    @Test
    fun aNegativeCountShowsAnEmptyRing() = assertEquals(emptyList<Int>(), filledTicks(filled = -1))

    @Test
    fun moreThanEveryTickShowsAFullRing() = assertEquals((0 until COUNT).toList(), filledTicks(filled = COUNT + 1))

    @Test
    fun theContentStandsInside() {
        composeRule.setContent {
            RisoTheme { RisoTickRing(filled = 1, modifier = Modifier.size(200.dp)) { Text("25 min") } }
        }

        composeRule.onNodeWithText("25 min").assertIsDisplayed()
    }

    @Test
    fun aRingWithoutTicksIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            composeRule.setContent { RisoTheme { RisoTickRing(filled = 0, count = 0) } }
        }
    }
}
