package me.haroldmartin.riso

import android.text.InputType
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class RisoChipFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val text = TextFieldState()
    private var guests by mutableStateOf(listOf("Ana", "Ben", "Cho"))
    private var suggestions by mutableStateOf(emptyList<String>())
    private var enabled by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var keyboard by mutableStateOf(KeyboardOptions.Default)
    private val added = mutableListOf<String>()
    private lateinit var input: InputModeManager
    private lateinit var hostView: View

    // The app this field is for: it takes a name once, without the spaces around it.
    private fun setField() {
        composeRule.setContent {
            input = LocalInputModeManager.current
            hostView = LocalView.current
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoChipField(
                        entries = guests,
                        onAdd = { name ->
                            added += name
                            if (name.trim() in guests) {
                                error = "Already invited"
                            } else {
                                guests = guests + name.trim()
                                error = null
                                text.clearText()
                            }
                        },
                        onRemove = { guests = guests - it },
                        state = text,
                        label = "Guests",
                        modifier = Modifier.testTag("chips"),
                        enabled = enabled,
                        suggestions = suggestions,
                        onSuggestionClick = { guest ->
                            guests = guests + guest
                            suggestions = suggestions - guest
                        },
                        isError = error != null,
                        supportingText = error,
                        keyboardOptions = keyboard,
                    ) { it }
                }
            }
        }
    }

    private fun field(): SemanticsNodeInteraction = composeRule.onNode(hasSetTextAction())

    private fun chip(guest: String): SemanticsNodeInteraction =
        composeRule.onNodeWithContentDescription("Remove $guest")

    private fun suggestion(guest: String): SemanticsNodeInteraction =
        composeRule.onNodeWithContentDescription("Add $guest")

    // The description names the entry, so the text would only say the name a second time.
    private fun SemanticsNodeInteraction.assertSaysItsNameOnce(name: String): SemanticsNodeInteraction {
        composeRule.onAllNodesWithText(name, useUnmergedTree = true).assertCountEquals(0)
        return assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
    }

    private fun useKeyboard() = composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }

    private fun sendEnter(action: Int, repeat: Int = 0, meta: Int = 0) = composeRule.runOnUiThread {
        hostView.dispatchKeyEvent(AndroidKeyEvent(0L, 0L, action, AndroidKeyEvent.KEYCODE_ENTER, repeat, meta))
    }

    @Test
    fun enterAndTheKeyboardsActionAddTheTextOnce() {
        setField()

        field().performTextInput(" Dee ")
        field().performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle {
            assertEquals(listOf(" Dee "), added)
            assertEquals(listOf("Ana", "Ben", "Cho", "Dee"), guests)
            assertEquals("", text.text.toString())
        }
        chip("Dee").assertExists()
        field().assertIsFocused()

        field().performTextInput("Eli")
        field().performImeAction()

        composeRule.runOnIdle { assertEquals(listOf(" Dee ", "Eli"), added) }
        // The keyboard stays for the next entry.
        field().assertIsFocused()
    }

    @Test
    fun blankTextModifiedEnterAndAHeldKeyAddNothing() {
        setField()

        field().performKeyInput { pressKey(Key.Enter) }
        field().performTextInput("   ")
        field().performKeyInput { pressKey(Key.Enter) }
        field().performImeAction()
        composeRule.runOnIdle {
            assertEquals(emptyList<String>(), added)
            assertEquals("   ", text.text.toString())
        }

        composeRule.runOnIdle { text.clearText() }
        field().performTextInput("Dee")
        for (meta in listOf(AndroidKeyEvent.META_SHIFT_ON, AndroidKeyEvent.META_CTRL_ON)) {
            sendEnter(action = AndroidKeyEvent.ACTION_DOWN, meta = meta)
            sendEnter(action = AndroidKeyEvent.ACTION_UP, meta = meta)
        }
        composeRule.runOnIdle { assertEquals(emptyList<String>(), added) }

        // A held key adds the entry once, however often it repeats.
        repeat(4) { count -> sendEnter(action = AndroidKeyEvent.ACTION_DOWN, repeat = count) }
        sendEnter(action = AndroidKeyEvent.ACTION_UP)
        composeRule.runOnIdle {
            assertEquals(listOf("Dee"), added)
            assertEquals("Dee", guests.last())
            assertEquals("", text.text.toString())
        }
    }

    @Test
    fun textTheAppRefusesStaysWithItsError() {
        setField()

        field().performTextInput("Ben")
        field().performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle {
            assertEquals(listOf("Ana", "Ben", "Cho"), guests)
            assertEquals("Ben", text.text.toString())
        }
        assertEquals("Already invited", field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
    }

    @Test
    fun backspaceInAnEmptyFieldRemovesNoEntry() {
        setField()

        field().requestFocus()
        repeat(3) { field().performKeyInput { pressKey(Key.Backspace) } }

        composeRule.runOnIdle { assertEquals(listOf("Ana", "Ben", "Cho"), guests) }
        field().assertIsFocused()
    }

    @Test
    fun aChipIsAButtonThatRemovesItsEntry() {
        setField()

        val config = chip("Ben").fetchSemanticsNode().config
        assertEquals(Role.Button, config.getOrNull(SemanticsProperties.Role))
        chip("Ben").assertSaysItsNameOnce("Ben").performClick()

        composeRule.runOnIdle { assertEquals(listOf("Ana", "Cho"), guests) }
        chip("Ben").assertDoesNotExist()
        // A click by touch gives nothing focus, so no keyboard opens over the form.
        field().assertIsNotFocused()
    }

    @Test
    fun focusGoesFromARemovedChipToTheOneAfterItAndFromTheLastToTheField() {
        setField()
        useKeyboard()

        chip("Ben").requestFocus().assertIsFocused()
        chip("Ben").performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle { assertEquals(listOf("Ana", "Cho"), guests) }
        chip("Cho").assertIsFocused()

        chip("Cho").performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle { assertEquals(listOf("Ana"), guests) }
        field().assertIsFocused()

        // The same for the only chip, which takes the row of chips with it.
        chip("Ana").requestFocus()
        chip("Ana").performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle { assertEquals(emptyList<String>(), guests) }
        field().assertIsFocused()
    }

    // A suggestion leaves when it becomes an entry, and the one after it takes its place as a chip does.
    @Test
    fun focusGoesFromAnAddedSuggestionToTheOneAfterItAndFromTheLastToTheField() {
        suggestions = listOf("Dee", "Eli")
        setField()
        useKeyboard()

        suggestion("Dee").requestFocus().assertIsFocused()
        suggestion("Dee").performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle { assertEquals(listOf("Ana", "Ben", "Cho", "Dee"), guests) }
        suggestion("Eli").assertIsFocused()

        suggestion("Eli").performKeyInput { pressKey(Key.Enter) }

        composeRule.runOnIdle { assertEquals(emptyList<String>(), suggestions) }
        field().assertIsFocused()
    }

    @Test
    fun theKeyboardsActionIsDoneUnlessTheCallerChoosesOneAndEitherAddsTheText() {
        setField()
        assertEquals(ImeAction.Done, field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.ImeAction))

        composeRule.runOnIdle { keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send) }
        assertEquals(ImeAction.Send, field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.ImeAction))
        field().performTextInput("dee@example.com")
        field().performImeAction()

        composeRule.runOnIdle { assertEquals(listOf("dee@example.com"), added) }
    }

    @Test
    fun theKeyboardIsTheKindTheCallerAsksFor() {
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Email)
        setField()
        field().requestFocus()

        val editor = composeRule.runOnIdle { EditorInfo().also { hostView.onCreateInputConnection(it) } }

        assertEquals(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, editor.inputType and InputType.TYPE_MASK_VARIATION)
        assertEquals(EditorInfo.IME_ACTION_DONE, editor.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    @Test
    fun aSuggestionIsAButtonThatAddsItsEntry() {
        suggestions = listOf("Dee", "Eli")
        setField()

        suggestion("Dee").assertSaysItsNameOnce("Dee").performClick()

        composeRule.runOnIdle { assertEquals(listOf("Ana", "Ben", "Cho", "Dee"), guests) }
        suggestion("Dee").assertDoesNotExist()
        suggestion("Eli").assertExists()
        chip("Dee").assertExists()
        composeRule.runOnIdle { assertEquals(emptyList<String>(), added) }
    }

    @Test
    fun chipsStandAboveTheFieldAndSuggestionsBelowIt() {
        suggestions = listOf("Dee")
        setField()

        val chips = listOf("Ana", "Ben", "Cho").map { chip(it).getUnclippedBoundsInRoot() }
        val field = field().getUnclippedBoundsInRoot()
        val below = suggestion("Dee").getUnclippedBoundsInRoot()
        chips.zipWithNext().forEach { (first, second) -> assertTrue("$first, $second", first.right < second.left) }
        chips.forEach { chip ->
            assertTrue("$chip is above $field", chip.bottom <= field.top)
            assertTrue("$chip is a touch target", chip.bottom - chip.top >= 48.dp && chip.width >= 48.dp)
        }
        assertTrue("$below is below $field", below.top >= field.bottom)
        assertEquals(0.dp, chips.first().left)
    }

    @Test
    fun manyChipsWrapInsideTheField() {
        guests = List(12) { "Guest number $it" }
        setField()

        val bounds = guests.map { chip(it).getUnclippedBoundsInRoot() }
        assertTrue(bounds.all { it.left >= 0.dp && it.right <= 320.dp })
        assertTrue("no second row", bounds.last().top > bounds.first().top)
    }

    @Test
    fun aDisabledFieldTakesNoClicksAndNoText() {
        suggestions = listOf("Dee")
        enabled = false
        setField()

        chip("Ana").assertIsNotEnabled().performClick()
        suggestion("Dee").assertIsNotEnabled().performClick()
        // A disabled field has no action that sets its text, so it is found by the text it holds.
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)).assertIsNotEnabled()

        composeRule.runOnIdle { assertEquals(listOf("Ana", "Ben", "Cho"), guests) }
    }

    // The field has no dialog and no history of its own. Escape and Back go on to the screen, and undo is the
    // text's: it brings back what was typed, never an entry.
    @Test
    fun escapeAndBackGoOnToTheScreenAndUndoBringsBackOnlyText() {
        val parentKeys = mutableListOf<Int>()
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier.onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) parentKeys += event.nativeKeyEvent.keyCode
                        false
                    },
                ) {
                    RisoChipField(
                        entries = guests,
                        onAdd = { name ->
                            guests = guests + name
                            text.clearText()
                        },
                        onRemove = { guests = guests - it },
                        state = text,
                        label = "Guests",
                    ) { it }
                }
            }
        }

        field().performTextInput("Dee")
        field().performKeyInput {
            pressKey(Key.Escape)
            pressKey(Key.Back)
        }
        composeRule.runOnIdle {
            assertEquals(listOf(AndroidKeyEvent.KEYCODE_ESCAPE, AndroidKeyEvent.KEYCODE_BACK), parentKeys)
            assertEquals("Dee", text.text.toString())
            assertEquals(listOf("Ana", "Ben", "Cho"), guests)
        }

        field().performKeyInput { pressKey(Key.Enter) }
        composeRule.runOnIdle {
            assertEquals(listOf("Ana", "Ben", "Cho", "Dee"), guests)
            assertEquals("", text.text.toString())
            assertTrue(text.undoState.canUndo)
            text.undoState.undo()
        }
        composeRule.runOnIdle {
            assertEquals("Dee", text.text.toString())
            assertEquals(listOf("Ana", "Ben", "Cho", "Dee"), guests)
        }
        // Enter never reached the screen: the field took it.
        assertEquals(2, parentKeys.size)
    }

    @Test
    @Config(qualifiers = "de")
    fun theButtonsAreNamedInTheDevicesLanguage() {
        suggestions = listOf("Dee")
        setField()

        composeRule.onNodeWithContentDescription("Ana entfernen").assertExists()
        composeRule.onNodeWithContentDescription("Dee hinzufügen").assertExists()
    }

    // A wrapped chip keeps 8dp above and below its text, clear of the 6dp focus ring inside the outline.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aWrappedChipKeepsItsTextClearOfTheFocusRing() {
        val longName = "Alexandria Bartholomew Chrysanthemum"
        guests = listOf(longName)
        composeRule.setContent {
            input = LocalInputModeManager.current
            hostView = LocalView.current
            RisoTheme {
                Column(modifier = Modifier.width(180.dp)) {
                    RisoChipField(
                        entries = guests,
                        onAdd = {},
                        onRemove = {},
                        state = text,
                        label = "Guests",
                    ) { it }
                }
            }
        }
        val unfocused = chip(longName).captureToImage().toPixelMap()
        val ringReach = with(composeRule.density) {
            (RisoThemeDefaults.borders.outlineRingInset(RisoThemeDefaults.borders.strong) +
                RisoThemeDefaults.borders.ringDepth()).roundToPx()
        }
        val topClear = (2 until ringReach).all { y ->
            (ringReach until unfocused.width - ringReach).none { x -> unfocused[x, y].luminance() < 0.5f }
        }
        val bottomClear = (unfocused.height - ringReach until unfocused.height - 2).all { y ->
            (ringReach until unfocused.width - ringReach).none { x -> unfocused[x, y].luminance() < 0.5f }
        }
        assertTrue("wrapped chip text entered the top focus ring band", topClear)
        assertTrue("wrapped chip text entered the bottom focus ring band", bottomClear)

        useKeyboard()
        chip(longName).requestFocus().assertIsFocused()
        val focused = chip(longName).captureToImage().toPixelMap()
        val middle = focused.width / 2
        assertTrue("top focus ring band should draw inside the outline", focused[middle, 3].luminance() < 0.5f)
        assertTrue(
            "bottom focus ring band should draw inside the outline",
            focused[middle, focused.height - 4].luminance() < 0.5f,
        )
    }
}
