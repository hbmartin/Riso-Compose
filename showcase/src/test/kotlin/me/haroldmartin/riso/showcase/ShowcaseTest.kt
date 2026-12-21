package me.haroldmartin.riso.showcase

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h640dp")
class ShowcaseTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ShowcaseActivity>()

    @Test
    fun everyCatalogEntryOpensItsDetailPageAtLargeTextSize() {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.activityRule.scenario.recreate()
        assertEquals(2f, composeRule.density.fontScale, 0.01f)
        Demo.entries.forEach { demo ->
            composeRule.onNodeWithText(demo.title).performScrollTo().performClick()
            composeRule.onNode(hasText(demo.title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .assertIsDisplayed()
            composeRule.onNodeWithText("Back to components").performClick()
        }
    }

    @Test
    fun cardChangesItsMessageAndAndroidBackRestoresCatalogPosition() {
        val entry = composeRule.onNodeWithText("RisoCard").performScrollTo().assertIsDisplayed()
        val position = entry.fetchSemanticsNode().boundsInRoot
        entry.performClick()
        composeRule.onNodeWithText("Tap to change this message").performClick()
        composeRule.onNodeWithText("Message changed. Tap to reset.").assertIsDisplayed()
        composeRule.onNodeWithText("Disabled card").assertIsNotEnabled()

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        entry.assertIsDisplayed()
        assertEquals(position, entry.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun pickerDemoAppliesASelection() {
        composeRule.onNodeWithText("RisoPickerDialog").performScrollTo().performClick()
        composeRule.onNodeWithText("Choose paper size").performClick()
        val apply = composeRule.onNodeWithText("Apply")
        apply.assertIsNotEnabled()
        composeRule.onNodeWithText("A4").performClick()
        apply.performClick()
        composeRule.onNodeWithText("A4").assertIsDisplayed()
    }
}
