package me.haroldmartin.riso

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.round
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RisoSegmentedControlTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var options by mutableStateOf(listOf("All", "Open", "Done"))
    private var selected by mutableStateOf("All")
    private var width by mutableStateOf(361.dp)
    private var fontScale by mutableStateOf(1f)
    private var layoutDirection by mutableStateOf(LayoutDirection.Ltr)
    private var isEnabled by mutableStateOf(true)
    private lateinit var input: InputModeManager

    @Test
    fun segmentsShareTheWidthEquallyAndOverlapByTheirOutline() {
        showControl()

        val bounds = options.map(::bounds)

        assertEquals(listOf(0.dp, 120.dp, 240.dp), bounds.map { it.left })
        assertEquals(listOf(121.dp, 241.dp, 361.dp), bounds.map { it.right })
        assertEquals(1, bounds.map { it.top to it.bottom }.distinct().size)
        options.forEach { composeRule.onNodeWithText(it).assertHeightIsAtLeast(48.dp) }
    }

    @Test
    fun theFirstOptionIsAtTheEndOfARightToLeftRow() {
        layoutDirection = LayoutDirection.Rtl
        showControl()

        assertEquals(listOf(240.dp, 120.dp, 0.dp), options.map { bounds(it).left })
    }

    @Test
    fun choosingReportsTheOptionAndMovesNothing() {
        showControl()
        val before = options.map(::bounds)
        composeRule.onNodeWithText("All").assertIsSelected()

        composeRule.onNodeWithText("Done").performClick()

        composeRule.onNodeWithText("Done").assertIsSelected()
        composeRule.onNodeWithText("All").assertIsNotSelected()
        assertEquals(before, options.map(::bounds))
        val role = composeRule.onNodeWithText("Done").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role)
        assertEquals(Role.RadioButton, role)
        composeRule.onNodeWithText("Show").assertIsDisplayed()
        isEnabled = false
        options.forEach { composeRule.onNodeWithText(it).assertIsNotEnabled() }
    }

    @Test
    fun segmentsStackWhenALabelNeedsMoreThanItsShare() {
        options = listOf("All", "Waiting for someone else", "Done")
        showControl()

        val bounds = options.map(::bounds)
        assertEquals(listOf(0.dp to 361.dp), bounds.map { it.left to it.right }.distinct())
        bounds.zipWithNext().forEach { (upper, lower) -> assertEquals(1.dp, upper.bottom - lower.top) }

        width = 700.dp
        composeRule.waitForIdle()
        assertEquals(3, options.map { bounds(it).left }.distinct().size)
        fontScale = 2f
        composeRule.waitForIdle()
        assertEquals(1, options.map { bounds(it).left }.distinct().size)
    }

    // The check and the bold label take more room, so the fit can't depend on which option has them.
    @Test
    fun theArrangementNeverDependsOnTheSelection() {
        options = listOf("Everything", "Unfinished")
        showControl()
        for (size in 180..330 step 6) {
            width = size.dp
            val arrangements = options.map { option ->
                selected = option
                composeRule.waitForIdle()
                options.map(::bounds)
            }
            assertEquals("at $size", 1, arrangements.distinct().size)
        }
    }

    @Test
    fun aParentCanSizeItByItsContent() {
        composeRule.setContent {
            RisoTheme {
                RisoSegmentedControl(
                    options = options,
                    selected = selected,
                    onSelectionChange = {},
                    modifier = Modifier.wrapContentWidth().width(IntrinsicSize.Max).height(IntrinsicSize.Min)
                        .testTag("control"),
                ) { it }
            }
        }

        val control = composeRule.onNodeWithTag("control").getUnclippedBoundsInRoot()
        val bounds = options.map(::bounds)
        assertEquals("side by side", 1, bounds.map { it.top }.distinct().size)
        assertEquals(control.right, bounds.last().right)
        assertEquals(control.bottom, bounds.last().bottom)
        assertTrue("$control", control.right < 320.dp)
    }

    @Test
    fun eachSegmentTakesKeyboardFocus() {
        showControl()
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }

        options.forEach { composeRule.onNodeWithText(it).requestFocus().assertIsFocused() }
    }

    @Test
    fun anUnknownSelectionAndNoOptionsAreFine() {
        selected = "Archived"
        showControl()
        options.forEach { composeRule.onNodeWithText(it).assertIsNotSelected() }

        options = emptyList()
        composeRule.onNodeWithText("Show").assertIsDisplayed()
    }

    @Test
    fun boundedHeightKeepsSegmentsInsideControlBounds() {
        composeRule.setContent {
            RisoTheme {
                RisoSegmentedControl(
                    options = options,
                    selected = selected,
                    onSelectionChange = {},
                    modifier = Modifier.width(361.dp).height(32.dp).testTag("control"),
                ) { it }
            }
        }

        val control = composeRule.onNodeWithTag("control").getUnclippedBoundsInRoot()
        options.forEach { option ->
            val segment = bounds(option)
            assertTrue("$option bottom ${segment.bottom} > ${control.bottom}", segment.bottom <= control.bottom)
        }
    }

    private fun showControl() {
        composeRule.setContent {
            input = LocalInputModeManager.current
            val density = Density(density = LocalDensity.current.density, fontScale = fontScale)
            CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides layoutDirection) {
                RisoTheme {
                    RisoSegmentedControl(
                        options = options,
                        selected = selected,
                        onSelectionChange = { selected = it },
                        modifier = Modifier.wrapContentWidth(align = AbsoluteAlignment.Left, unbounded = true)
                            .requiredWidth(width),
                        enabled = isEnabled,
                        label = "Show",
                    ) { it }
                }
            }
        }
    }

    private fun bounds(option: String): DpRect {
        val bounds = composeRule.onNodeWithText(option).getUnclippedBoundsInRoot()
        return DpRect(rounded(bounds.left), rounded(bounds.top), rounded(bounds.right), rounded(bounds.bottom))
    }

    private fun rounded(value: Dp): Dp = round(value.value).dp
}
