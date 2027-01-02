package me.haroldmartin.riso.showcase

import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import me.haroldmartin.riso.RisoTheme
import me.haroldmartin.riso.RisoThemeDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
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
class ShowcaseTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ShowcaseActivity>()

    @Test
    fun everyCatalogEntryOpensItsDetailPageAtLargeTextSize() {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.activityRule.scenario.recreate()
        assertEquals(2f, composeRule.density.fontScale, 0.01f)

        val expectedContent = mapOf(
            Demo.Todos to "You're offline",
            Demo.Collection to "Search articles",
            Demo.Tabs to "Morning reminder",
            Demo.IconLabel to "Play",
            Demo.RoundToggle to "Repeat on these days",
            Demo.HoldButton to "Completed holds",
            Demo.NumberEntry to "Enter a percentage",
            Demo.AutoSize to "Fit to width",
            Demo.WindowColors to "Window colors follow the palette",
            Demo.Button to "Choose an action",
            Demo.IconButton to "Unmarked",
            Demo.FloatingActionButton to "Notes added: 0",
            Demo.Link to "Show details",
            Demo.ActionRow to "Choose a row",
            Demo.ValueRow to "Week starts on",
            Demo.Checkbox to "Include notes",
            Demo.CheckboxRow to "Include page numbers",
            Demo.Switch to "Sync notes",
            Demo.SwitchRow to "Show annotations",
            Demo.RadioButton to "Portrait",
            Demo.RadioRow to "One column",
            Demo.RadioGroup to "Letter",
            Demo.ChoiceButton to "Standard margins",
            Demo.ToggleButton to "Repeats on",
            Demo.OptionGroup to "Print size",
            Demo.SegmentedControl to "Show todos",
            Demo.SelectField to "Choose a notebook",
            Demo.SearchPicker to "Time zone: Europe/Berlin",
            Demo.SecureTextField to "Password",
            Demo.PinField to "Enter 4 digits",
            Demo.DatePicker to "No date chosen",
            Demo.TimePicker to "Reminder at 09:30",
            Demo.MonthGrid to "Chosen: 2026-12-10",
            Demo.TextField to "Notebook title",
            Demo.SearchField to "No search submitted",
            Demo.ChipField to "Guests invited: 2",
            Demo.Stepper to "Copies",
            Demo.ColorChooser to "Choose a color",
            Demo.ColorPickerComparison to "Stock picker",
            Demo.ListItem to "Choose a row",
            Demo.SectionHeading to "Notebooks",
            Demo.PagedColumn to "Go to 4000",
            Demo.PageKeys to "Turn pages with the page buttons",
            Demo.PagedScroll to "Paragraph 1 of a chapter",
            Demo.PageButtons to "Note 1, in a column",
            Demo.TopBar to "Groceries",
            Demo.Banner to "You're offline",
            Demo.UndoBar to "Notes: 5",
            Demo.EmptyState to "Nothing due today",
            Demo.LoadingState to "Syncing…",
            Demo.Clickable to "Borderless row, tapped 0 times",
            Demo.FocusRing to "Focusable, but not clickable",
            Demo.Surface to "Strong outline",
            Demo.Card to "Tap to change this message",
            Demo.Disclosure to "Expanded",
            Demo.DisclosureRow to "Details",
            Demo.ExpandableSection to "Notes",
            Demo.Glyph to "Strong strokes",
            Demo.Scaffold to "Notes added: 0",
            Demo.AdaptivePaneLayout to "Layout mode",
            Demo.Dialog to "Open dialog",
            Demo.PickerDialog to "No paper size selected",
            Demo.ConfirmationDialog to "Article kept",
            Demo.VerticalScroll to "Choose a chapter",
            Demo.HideSystemBars to "Open with hidden system bars",
        )
        assertEquals(Demo.entries.toSet(), expectedContent.keys)

        Demo.entries.forEach { demo ->
            composeRule.onNodeWithText(demo.title).performScrollTo().performClick()
            val title = when (demo) {
                Demo.Tabs -> "Home"
                Demo.Todos -> "Todos"
                Demo.Collection -> "Articles"
                else -> demo.title
            }
            composeRule.onNode(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .assertIsDisplayed()
            val expected = expectedContent.getValue(demo)
            val sample = composeRule.onNode(
                hasText(expected, substring = true) or hasContentDescription(expected),
                useUnmergedTree = true,
            ).assertIsDisplayed()
            if (sample.fetchSemanticsNode().config.contains(SemanticsActions.GetTextLayoutResult)) {
                assertTextDoesNotOverflow(sample)
            }
            if (demo.isFullScreen) {
                composeRule.onNodeWithContentDescription("Back").performClick()
            } else {
                composeRule.onNodeWithText("Back to components").performClick()
            }
        }
    }

    @Test
    fun sharedBarsPreserveSettingsAndEditorStateAndKeepUndoAboveTabs() {
        fun tab(name: String) = composeRule.onNodeWithContentDescription(name)
        fun back() = composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithText("Example: Tabs").performScrollTo().performClick()
        tab("Home").assertIsSelected()
        composeRule.onNodeWithText("Remove").performClick()
        val undo = composeRule.onNodeWithText("Undo").assertIsDisplayed()
        assertTrue(undo.fetchSemanticsNode().boundsInRoot.bottom <= tab("Home").fetchSemanticsNode().boundsInRoot.top)
        undo.performClick()
        composeRule.onNodeWithText("Morning reminder").assertIsDisplayed()

        tab("Settings").performClick().assertIsSelected()
        composeRule.onNodeWithText("Turn pages with volume keys").performClick().assertIsOn()
        composeRule.onNodeWithText("Settings loaded").performClick()
        composeRule.onNodeWithText("Turn pages with volume keys").assertIsNotEnabled()
        tab("Notes").performClick().assertIsSelected()
        composeRule.onNodeWithText("Note 1").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("Edited")
        tab("Settings").performClick()
        composeRule.onNodeWithText("Turn pages with volume keys").assertIsOn().assertIsNotEnabled()
        tab("Notes").performClick()
        composeRule.onNodeWithText("Edited", substring = true).assertExists()
        back()
        composeRule.onNodeWithText("Note 2").assertIsDisplayed()
        back()
        tab("Home").assertIsSelected()
    }

    // Undo belongs to a field. Side by side the note's pane stays as it is while another note is chosen, so a note that
    // kept the field of the one before it could undo into that note's text.
    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun everyNoteHasAFieldOfItsOwn() {
        composeRule.onNodeWithText("Example: Tabs").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Notes").performClick()
        val field = composeRule.onNode(hasSetTextAction())
        val first = field.fetchSemanticsNode().id
        field.performTextInput("Edited")
        assertEquals(first, field.fetchSemanticsNode().id)

        composeRule.onNodeWithText("Note 2").performClick()

        field.assertTextContains("Note 2")
        assertNotEquals(first, field.fetchSemanticsNode().id)
    }

    // Side by side the list of notes is showing already, so Back has nothing to return to there.
    @Test
    @Config(qualifiers = "w1000dp-h800dp")
    fun oneBackLeavesTheNotesWhenTheListAndTheNoteAreSideBySide() {
        composeRule.onNodeWithText("Example: Tabs").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Notes").performClick().assertIsSelected()
        composeRule.onNodeWithText("Note 3").performClick()
        composeRule.onNode(hasSetTextAction()).assertTextContains("Note 3")
        composeRule.onNodeWithText("All notes").assertDoesNotExist()

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        composeRule.onNodeWithContentDescription("Home").assertIsSelected()
    }

    @Test
    fun cardChangesItsMessageAndAndroidBackRestoresCatalogPosition() {
        composeRule.activityRule.scenario.onActivity { activity ->
            assertFalse(activity.onBackPressedDispatcher.hasEnabledCallbacks())
        }

        val entry = composeRule.onNodeWithText("RisoCard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("RisoButton").assertIsNotDisplayed()
        val position = entry.fetchSemanticsNode().boundsInRoot
        entry.performClick()

        composeRule.onNodeWithText("Tap to change this message").performClick()
        composeRule.onNodeWithText("Message changed. Tap to reset.").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Tap to change this message").assertIsDisplayed()
        composeRule.onNodeWithText("Passive card").assertHasNoClickAction()
        composeRule.onNodeWithText("Disabled card").assertIsNotEnabled()

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        entry.assertIsDisplayed()
        composeRule.onNodeWithText("RisoButton").assertIsNotDisplayed()
        assertEquals(position, entry.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun keyboardBackRestoresFocusToOpenedCatalogEntry() {
        lateinit var input: InputModeManager
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                input = LocalInputModeManager.current
                RisoTheme(colors = RisoThemeDefaults.systemThemeColors()) {
                    Showcase()
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val entry = composeRule.onNodeWithText("RisoCard").performScrollTo().assertIsDisplayed()
        entry.requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        composeRule.onNodeWithText("Tap to change this message").assertIsDisplayed()

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        entry.assertIsDisplayed().assertIsFocused()
    }

    @Test
    fun pickerDemoAppliesAndCancelsSelection() {
        composeRule.onNodeWithText("RisoPickerDialog").performScrollTo().performClick()
        composeRule.onNodeWithText("No paper size selected").assertIsDisplayed()
        composeRule.onNodeWithText("Choose paper size").performClick()
        val apply = composeRule.onNodeWithText("Apply")
        apply.assertIsNotEnabled()
        composeRule.onNodeWithText("A4").performClick()
        apply.performClick()

        composeRule.onNodeWithText("Paper size").assertDoesNotExist()
        composeRule.onNodeWithText("Apply").assertDoesNotExist()
        composeRule.onNodeWithText("No paper size selected").assertDoesNotExist()
        composeRule.onNodeWithText("A4").assertIsDisplayed()

        composeRule.onNodeWithText("Choose paper size").performClick()
        composeRule.onNodeWithText("A5").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Paper size").assertDoesNotExist()
        composeRule.onNodeWithText("A4").assertIsDisplayed()
    }

    @Test
    fun dialogDemoOpensFitContentAndLongScrollingDialogs() {
        composeRule.onNodeWithText("RisoDialog").performScrollTo().performClick()
        composeRule.onNodeWithText("Open dialog").performClick()
        composeRule.onNodeWithText("Notebook details").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.onNodeWithText("Notebook details").assertDoesNotExist()

        composeRule.onNodeWithText("Fill height").performScrollTo().performClick()
        composeRule.onNodeWithText("Long content").performScrollTo().performClick()
        composeRule.onNodeWithText("Open dialog").performScrollTo().performClick()
        composeRule.onNodeWithText("Notebook details").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performScrollTo().performClick()
        composeRule.onNodeWithText("Notebook details").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1000dp-h700dp")
    fun wideScreenAlignsHeaderWithScaffoldAndAutoEntersTwoPane() {
        val headerLeft = composeRule.onNode(
            hasText("Riso Compose Showcase") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        ).fetchSemanticsNode().boundsInRoot.left
        val itemLeft = composeRule.onNodeWithText("RisoButton").fetchSemanticsNode().boundsInRoot.left
        assertEquals(itemLeft, headerLeft, 1f)

        composeRule.onNodeWithText("RisoAdaptivePaneLayout").performScrollTo().performClick()
        composeRule.onNodeWithText("Primary pane").assertIsDisplayed()
        composeRule.onNodeWithText("Secondary pane").assertIsDisplayed()
    }

    @Test
    fun twoPaneDemoDoesNotClipAtLargeTextSize() {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.activityRule.scenario.recreate()

        composeRule.onNodeWithText("RisoAdaptivePaneLayout").performScrollTo().performClick()
        composeRule.onNodeWithText("Two panes").performScrollTo().performClick()
        // Each pane scrolls on its own, so scrolling to its text doesn't move the page. Scrolling to the option group
        // below the preview does, and brings the preview above it into view.
        composeRule.onNodeWithText("Primary pane's share of two panes").performScrollTo()
        val primary = composeRule.onNodeWithText("Primary pane").performScrollTo().assertIsDisplayed()
        val secondary = composeRule.onNodeWithText("Secondary pane").performScrollTo().assertIsDisplayed()
        assertTextDoesNotOverflow(primary)
        assertTextDoesNotOverflow(secondary)
    }

    @Test
    fun textFieldDemoClearsRequiredTitleErrorWhenTyped() {
        composeRule.onNodeWithText("RisoTextField").performScrollTo().performClick()
        val requiredField = composeRule.onNode(
            hasSetTextAction() and hasText("Required title", substring = true),
        )
        requiredField.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        requiredField.performTextInput("Field notes")
        requiredField.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }

    @Test
    fun chipFieldDemoForgetsARefusedNameWhenItsGuestIsRemoved() {
        composeRule.onNodeWithText("RisoChipField").performScrollTo().performClick()
        val field = composeRule.onNode(hasSetTextAction())
        field.performTextInput("Ana")
        field.performImeAction()
        field.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))

        composeRule.onNodeWithContentDescription("Remove Ana").performScrollTo().performClick()

        field.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        composeRule.onNodeWithText("Guests invited: 1").assertExists()
    }

    @Test
    fun recreationPreservesSelectedDemoAndColorChoice() {
        composeRule.onNodeWithText("RisoColorChooser").performScrollTo().performClick()
        composeRule.onNode(hasContentDescription("Red") and isEnabled()).performClick()
        composeRule.onNodeWithText("Red").assertIsDisplayed()

        composeRule.activityRule.scenario.recreate()

        composeRule.onNode(hasText("RisoColorChooser") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assertIsDisplayed()
        composeRule.onNodeWithText("Red").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-night")
    fun darkModeUsesBlackBackground() {
        val pixels = composeRule.onRoot().captureToImage().toPixelMap()
        assertEquals(Color.Black, pixels[0, 0])
    }

    private fun assertTextDoesNotOverflow(node: SemanticsNodeInteraction) {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertTrue("expected text layout result", layouts.isNotEmpty())
        assertFalse("text overflowed vertically", layouts.first().didOverflowHeight)
    }
}
