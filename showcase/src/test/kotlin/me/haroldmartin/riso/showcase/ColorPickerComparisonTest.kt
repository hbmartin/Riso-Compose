package me.haroldmartin.riso.showcase

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp")
class ColorPickerComparisonTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ShowcaseActivity>()

    @Test
    fun trialInputsMatchTheProposal() {
        val expected = listOf(
            "Red ffff3b30 Red ffff0033",
            "Orange ffff9500 Red ffff9900",
            "Yellow ffffcc00 Yellow ffeebb00",
            "Green ff19c759 Green ff009900",
            "LightBlue ff51aaf2 Cyan ff88ccff",
            "Blue ff007aff Cyan ff0088dd",
            "Indigo ff5856d6 Purple ff6655ff",
            "Purple ffc077db Pink ffaa00ff",
            "Pink ffea426a Red ffff77cc",
            "Rose ffd9a69f Red ffffbbbb",
            "Brown ff9d8563 BlueGray ff995511",
            "Gray ff5b6770 BlueGray ff888888",
        )
        val actual = AccentTrialColor.entries.map { sample ->
            val todos = sample.todosLight.toArgb().toUInt().toString(radix = 16)
            val candidate = sample.candidate.toArgb().toUInt().toString(radix = 16)
            "${sample.name} $todos ${sample.stockMatch.name} $candidate"
        }
        assertEquals(expected, actual)
    }

    @Test
    fun bothPickerPreviewsKeepTheirOwnSelectionThroughRecreation() {
        openComparison()

        val cyan = composeRule.onNodeWithContentDescription("Cyan")
        val orange = composeRule.onNodeWithContentDescription("Orange")
        cyan.performScrollTo().performClick().assertIsSelected()
        orange.performScrollTo().performClick().assertIsSelected()
        composeRule.activityRule.scenario.recreate()

        cyan.assertIsSelected()
        orange.assertIsSelected()
        composeRule.onNodeWithText("Selected: Cyan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Selected: Orange").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun rowComparisonChangesFillAndSizeWhileRetainingSelectionAndTheTextOnlyFallback() {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.activityRule.scenario.recreate()
        openComparison()

        val sample = AccentTrialColor.Orange
        val orange = composeRule.onNode(hasText(sample.label) and hasClickAction())
        orange.performScrollTo().performClick().assertIsSelected()
        assertTrue(orange.pixelsOf(sample.todosLight) > 0)

        choose("Stock")
        assertTrue(orange.performScrollTo().pixelsOf(sample.stockMatch.color) > 0)
        choose("Candidate")
        val compactFill = orange.performScrollTo().pixelsOf(sample.candidate)
        assertTrue(compactFill > 0)
        choose("20 dp")
        assertTrue(orange.performScrollTo().pixelsOf(sample.candidate) > compactFill)

        choose("Hide marker fills")
        orange.performScrollTo().assertIsSelected()
        assertEquals(0, orange.pixelsOf(sample.candidate))
        composeRule.onNode(
            hasClickAction() and hasAnyDescendant(hasText(sample.label)),
            useUnmergedTree = true,
        ).onChildren().filter(hasClickAction()).assertCountEquals(0)
        composeRule.onNodeWithText("Editor destination: Orange").assertExists()

        choose("Inbox (no color)")
        composeRule.onNodeWithText("Inbox (no color)").assertIsSelected()
        composeRule.onNodeWithText("Editor destination: Inbox (no color)").assertExists()
    }

    private fun openComparison() = choose("Color picker comparison")

    private fun choose(label: String) = composeRule.onNodeWithText(label).performScrollTo().performClick()

    private fun SemanticsNodeInteraction.pixelsOf(color: Color): Int {
        val pixels = captureToImage().toPixelMap()
        return (0 until pixels.height).sumOf { y -> (0 until pixels.width).count { x -> pixels[x, y] == color } }
    }
}
