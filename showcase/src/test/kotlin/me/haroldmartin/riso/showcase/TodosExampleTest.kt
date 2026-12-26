package me.haroldmartin.riso.showcase

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Uses the example the way a person would, from its place in the catalog.
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w480dp-h800dp")
class TodosExampleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ShowcaseActivity>()

    private val titleField get() = composeRule.onNode(hasSetTextAction())

    @Before
    fun openTheExample() {
        text("Example: Todos").performClick()
        position("1–", " of 20").assertIsDisplayed()
    }

    @Test
    fun aTodoIsAddedEditedAndDeletedWithUndo() {
        // An empty title is an error only after trying to save it.
        text("Add").performClick()
        titleField.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        text("Save").performClick()
        titleField.assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Error, "Enter a title to save this todo"),
        )
        titleField.performTextInput("Call the plumber")
        titleField.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        composeRule.onNode(hasText("Area", substring = true)).performClick()
        composeRule.onNode(hasText("Errands") and isSelectable()).performClick()
        text("Save").performClick()

        text("Call the plumber").assertIsDisplayed().assertTextContains("Errands")
        position("1–", " of 21").assertIsDisplayed()

        text("Call the plumber").performClick()
        titleField.performTextClearance()
        titleField.performTextInput("Call the electrician")
        text("Save").performClick()
        text("Call the electrician").assertIsDisplayed().performClick()
        text("Delete").performClick()

        text("Call the electrician").assertDoesNotExist()
        text("Todo deleted").assertIsDisplayed()
        text("Undo").performClick()
        text("Call the electrician").assertIsDisplayed()
        text("Todo deleted").assertDoesNotExist()
    }

    @Test
    fun aDueDateIsADraftUntilItsSet() {
        text("Add").performClick()
        titleField.performTextInput("Call the plumber")
        text("Due: no date").performClick()
        text("Clear").assertIsNotEnabled()
        composeRule.onNode(hasContentDescription(value = ", today", substring = true)).performClick()
        text("Clear").assertIsEnabled()
        text("Cancel").performClick()
        text("Due: no date").assertIsDisplayed().performClick()

        composeRule.onNode(hasContentDescription(value = ", today", substring = true)).performClick()
        text("Set").performClick()

        text("Due: no date").assertDoesNotExist()
        composeRule.onNode(hasText("Due: ", substring = true)).assertIsDisplayed()
    }

    @Test
    fun aDoneTodoLeavesTheOpenOnesAndUndoBringsItBack() {
        val dentist = row("Book the dentist")
        doneBox("Return library books").performClick()

        dentist.assertIsDisplayed()
        position("1–", " of 19").assertIsDisplayed()
        text("Marked as done").assertIsDisplayed()

        text("Undo").performClick()
        position("1–", " of 20").assertIsDisplayed()
        doneBox("Return library books").assertIsDisplayed()

        doneBox("Return library books").performClick()
        composeRule.onNodeWithContentDescription("Dismiss").performClick()
        text("Marked as done").assertDoesNotExist()
    }

    @Test
    fun filtersStartAtTheirFirstPageAndMayBeEmpty() {
        composeRule.onNodeWithContentDescription("Next page").performClick()
        position("1–", " of 20").assertDoesNotExist()

        text("Done").performClick()
        position("1–", " of 4").assertIsDisplayed()
        repeat(4) { doneBox("").performClick() }

        text("Nothing here").assertIsDisplayed()
        text("Undo").performClick()
        text("Nothing here").assertDoesNotExist()
        position("1–", " of 1").assertIsDisplayed()
    }

    @Test
    fun editingReturnsToTheSamePageEvenAfterRecreation() {
        composeRule.onNodeWithContentDescription("Next page").performClick()
        val place = shownPosition()
        assertFalse(place, place.startsWith("1–"))
        row("Return library books").performClick()
        composeRule.activityRule.scenario.recreate()
        text("Edit todo").assertIsDisplayed()

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        text("Todos").assertIsDisplayed()
        assertEquals(place, shownPosition())
        text("You're offline. Changes sync later.").assertIsDisplayed()
        text("Try again").performClick()
        text("You're offline. Changes sync later.").assertDoesNotExist()
    }

    private fun text(text: String): SemanticsNodeInteraction = composeRule.onNodeWithText(text)

    // The samples repeat, and a row measured for another page is still in the tree, so take the first on this page.
    private fun row(title: String): SemanticsNodeInteraction = composeRule.onAllNodes(hasText(title) and isPlaced).onFirst()

    private fun doneBox(title: String): SemanticsNodeInteraction = composeRule
        .onAllNodes(hasContentDescription(value = "Done: $title", substring = true) and isPlaced)
        .onFirst()

    private fun position(start: String, end: String): SemanticsNodeInteraction =
        composeRule.onNode(hasText(start, substring = true) and hasText(end, substring = true))

    private fun shownPosition(): String = position("–", " of 20").fetchSemanticsNode()
        .config[SemanticsProperties.Text]
        .joinToString(separator = "") { it.text }

    private companion object {
        val isPlaced = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }
    }
}
