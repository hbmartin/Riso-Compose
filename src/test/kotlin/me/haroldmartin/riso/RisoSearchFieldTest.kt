package me.haroldmartin.riso

import android.content.res.Configuration
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class RisoSearchFieldTest {
    @get:Rule
    val composeRule = createComposeRule()

    // S01: Ordinary, Unicode, whitespace-only, and empty queries submit once per IME Search or hardware Enter,
    // without submitting on typing, paste/replacement, repeats, composition, or clear, and without swallowing
    // Back, volume, or paging keys.
    @Test
    fun submitsExactSnapshotsOnImeSearchAndHardwareEnterWithoutSpuriousSubmissions() {
        val state = TextFieldState()
        val submitted = mutableListOf<String>()
        var clears = 0
        val parentKeys = mutableListOf<Int>()
        lateinit var hostView: View

        composeRule.setContent {
            hostView = LocalView.current
            RisoTheme {
                Box(
                    modifier = Modifier.onKeyEvent { event ->
                        if (event.nativeKeyEvent.action == AndroidKeyEvent.ACTION_DOWN) {
                            parentKeys += event.nativeKeyEvent.keyCode
                        }
                        true
                    },
                ) {
                    RisoSearchField(
                        state = state,
                        label = "Search articles",
                        onSearch = { submitted += it },
                        onClear = {
                            clears++
                            state.clearText()
                        },
                        placeholder = "Title or topic",
                    )
                }
            }
        }

        val input = composeRule.onNode(hasSetTextAction())
        input.requestFocus().assertIsFocused()

        // Empty query via IME Search submits "" once.
        input.performImeAction()
        assertEquals(listOf(""), submitted)

        // Typing does not submit; hardware Enter submits exact text and preserves text & selection.
        input.performTextInput("e-ink")
        composeRule.runOnIdle { state.edit { selection = TextRange(1, 4) } }
        assertEquals(listOf(""), submitted)

        input.performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf("", "e-ink"), submitted)
        composeRule.runOnIdle {
            assertEquals("e-ink", state.text.toString())
            assertEquals(TextRange(1, 4), state.selection)
        }

        // Held Enter repeat events dispatched through the live view must submit once and consume repeat & release.
        composeRule.runOnUiThread {
            assertTrue(
                hostView.dispatchKeyEvent(
                    AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_ENTER, 0),
                ),
            )
            assertTrue(
                hostView.dispatchKeyEvent(
                    AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_ENTER, 1),
                ),
            )
            assertTrue(
                hostView.dispatchKeyEvent(
                    AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_ENTER, 0),
                ),
            )
        }
        composeRule.waitForIdle()
        assertEquals(listOf("", "e-ink", "e-ink"), submitted)

        // Replacement (paste) does not submit; NumPadEnter submits Unicode text once.
        input.performTextReplacement("مقالة 墨水 café")
        assertEquals(listOf("", "e-ink", "e-ink"), submitted)
        input.performKeyInput { pressKey(Key.NumPadEnter) }
        assertEquals(listOf("", "e-ink", "e-ink", "مقالة 墨水 café"), submitted)

        // Whitespace-only query is delivered untrimmed.
        input.performTextReplacement("   ")
        input.performImeAction()
        assertEquals(listOf("", "e-ink", "e-ink", "مقالة 墨水 café", "   "), submitted)

        // Back and Volume keys pass through unhandled to parent; PageUp/PageDown never trigger search or clear.
        parentKeys.clear()
        input.performKeyInput {
            pressKey(Key.Back)
            pressKey(Key.VolumeUp)
            pressKey(Key.VolumeDown)
            pressKey(Key.PageUp)
            pressKey(Key.PageDown)
        }
        assertEquals(
            listOf(
                AndroidKeyEvent.KEYCODE_BACK,
                AndroidKeyEvent.KEYCODE_VOLUME_UP,
                AndroidKeyEvent.KEYCODE_VOLUME_DOWN,
            ),
            parentKeys,
        )
        assertEquals(5, submitted.size)
        assertEquals(0, clears)
    }

    // BasicTextField would submit each of these presses by itself, so this goes through the live view.
    @Test
    fun modifiedComposingAndHeldEnterNeverSubmitThroughTheField() {
        val state = TextFieldState()
        val submitted = mutableListOf<String>()
        lateinit var hostView: View
        composeRule.setContent {
            hostView = LocalView.current
            RisoTheme {
                RisoSearchField(state = state, label = "Search", onSearch = { submitted += it }, onClear = {})
            }
        }
        composeRule.onNode(hasSetTextAction()).performTextInput("e-ink")
        fun send(action: Int, repeat: Int = 0, meta: Int = 0) = composeRule.runOnUiThread {
            hostView.dispatchKeyEvent(AndroidKeyEvent(0L, 0L, action, AndroidKeyEvent.KEYCODE_ENTER, repeat, meta))
        }

        for (
            meta in listOf(
                AndroidKeyEvent.META_SHIFT_ON,
                AndroidKeyEvent.META_CTRL_ON,
                AndroidKeyEvent.META_CTRL_ON or AndroidKeyEvent.META_SHIFT_ON,
                AndroidKeyEvent.META_ALT_ON,
                AndroidKeyEvent.META_META_ON,
            )
        ) {
            repeat(3) { count -> send(action = AndroidKeyEvent.ACTION_DOWN, repeat = count, meta = meta) }
            send(action = AndroidKeyEvent.ACTION_UP, meta = meta)
        }
        // A key that was already down when the field got the focus.
        send(action = AndroidKeyEvent.ACTION_DOWN, repeat = 4)
        send(action = AndroidKeyEvent.ACTION_UP)
        composeRule.runOnIdle { assertEquals(emptyList<String>(), submitted) }

        composeRule.runOnUiThread {
            val input = checkNotNull(hostView.onCreateInputConnection(EditorInfo()))
            input.setComposingText(" 墨", 1)
        }
        composeRule.runOnIdle { assertTrue("the keyboard must be composing", state.composition != null) }
        send(action = AndroidKeyEvent.ACTION_DOWN)
        send(action = AndroidKeyEvent.ACTION_UP)
        composeRule.runOnIdle { assertEquals(emptyList<String>(), submitted) }

        composeRule.runOnUiThread { checkNotNull(hostView.onCreateInputConnection(EditorInfo())).finishComposingText() }
        composeRule.waitForIdle()
        send(action = AndroidKeyEvent.ACTION_DOWN)
        send(action = AndroidKeyEvent.ACTION_UP)
        composeRule.runOnIdle { assertEquals(listOf("e-ink 墨"), submitted) }
    }

    @Test
    fun hardwareEnterKeyRepeatDoesNotDoubleSubmitAndComposingEnterIsConsumed() {
        val keys = SearchSubmitKeys()
        var submits = 0

        val down = KeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_ENTER, 0))
        val repeat = KeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_ENTER, 1))
        val up = KeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_ENTER, 0))

        // While IME composition is active, Enter never submits, and is consumed so that the text field doesn't either.
        assertTrue(keys.onKey(event = down, isEnabled = true, isComposing = true, onSubmit = { submits++ }))
        assertTrue(keys.onKey(event = up, isEnabled = true, isComposing = true, onSubmit = { submits++ }))
        assertEquals(0, submits)

        // Normal down + repeat + up submits exactly once and consumes all three events.
        assertTrue(keys.onKey(event = down, isEnabled = true, isComposing = false, onSubmit = { submits++ }))
        assertTrue(keys.onKey(event = repeat, isEnabled = true, isComposing = false, onSubmit = { submits++ }))
        assertTrue(keys.onKey(event = up, isEnabled = true, isComposing = false, onSubmit = { submits++ }))
        assertEquals(1, submits)

        // Disabling between down and up still consumes the matching release.
        assertTrue(keys.onKey(event = down, isEnabled = true, isComposing = false, onSubmit = { submits++ }))
        assertTrue(keys.onKey(event = up, isEnabled = false, isComposing = false, onSubmit = { submits++ }))
        assertEquals(2, submits)

        // Disabled press and Back/Volume/Page/Alt+Enter keys are never intercepted.
        assertFalse(keys.onKey(event = down, isEnabled = false, isComposing = false, onSubmit = { submits++ }))
        assertFalse(keys.onKey(event = up, isEnabled = false, isComposing = false, onSubmit = { submits++ }))
        listOf(
            AndroidKeyEvent.KEYCODE_BACK,
            AndroidKeyEvent.KEYCODE_VOLUME_UP,
            AndroidKeyEvent.KEYCODE_VOLUME_DOWN,
            AndroidKeyEvent.KEYCODE_PAGE_UP,
            AndroidKeyEvent.KEYCODE_PAGE_DOWN,
        ).forEach { code ->
            val keyDown = KeyEvent(AndroidKeyEvent(0L, 0L, AndroidKeyEvent.ACTION_DOWN, code, 0))
            assertFalse(keys.onKey(event = keyDown, isEnabled = true, isComposing = false, onSubmit = { submits++ }))
        }
        val altEnter = KeyEvent(
            AndroidKeyEvent(
                0L,
                0L,
                AndroidKeyEvent.ACTION_DOWN,
                AndroidKeyEvent.KEYCODE_ENTER,
                0,
                AndroidKeyEvent.META_ALT_ON,
            ),
        )
        assertFalse(keys.onKey(event = altEnter, isEnabled = true, isComposing = false, onSubmit = { submits++ }))
        assertEquals(2, submits)
    }

    // S02: Clear via touch, keyboard, and accessibility; empty state has no clear action; focus returns to input
    // when clearing removes focused button; replacing state switches immediately; disabled controls emit nothing.
    @Test
    fun clearsViaTouchKeyboardAndAccessibilityHandlesStateReplacementAndDisabled() {
        var activeState by mutableStateOf(TextFieldState())
        var enabled by mutableStateOf(true)
        val submitted = mutableListOf<String>()
        var clears = 0
        lateinit var inputMode: InputModeManager

        composeRule.setContent {
            inputMode = LocalInputModeManager.current
            RisoTheme {
                RisoSearchField(
                    state = activeState,
                    label = "Search notes",
                    onSearch = { submitted += it },
                    onClear = {
                        clears++
                        activeState.clearText()
                    },
                    enabled = enabled,
                )
            }
        }

        val input = composeRule.onNode(hasSetTextAction())
        val clear = composeRule.onNodeWithContentDescription("Clear search")

        // Empty state has no clear button in semantics tree.
        clear.assertDoesNotExist()

        // 1. Touch clear.
        input.performTextInput("alpha")
        clear.assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(1, clears)
        assertTrue(submitted.isEmpty())
        assertEquals("", activeState.text.toString())
        clear.assertDoesNotExist()

        // 2. Keyboard activation on focused clear button returns focus to input and never calls onSearch.
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        input.performTextInput("beta")
        clear.requestFocus().assertIsFocused()
        clear.performKeyInput { pressKey(Key.Enter) }
        assertEquals(2, clears)
        assertTrue(submitted.isEmpty())
        clear.assertDoesNotExist()
        input.assertIsFocused()

        // 3. Accessibility OnClick activation.
        input.performTextInput("gamma")
        clear.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(3, clears)
        assertTrue(submitted.isEmpty())
        clear.assertDoesNotExist()

        // 4. Replacing owner state switches displayed query and handlers immediately.
        val replacement = TextFieldState("delta")
        composeRule.runOnIdle { activeState = replacement }
        composeRule.onNodeWithText("delta").assertIsDisplayed()
        clear.assertIsDisplayed()
        input.requestFocus()
        input.performImeAction()
        assertEquals(listOf("delta"), submitted)

        // 5. Disabled state prevents editing and callbacks, while state-owner edits still render.
        composeRule.runOnIdle { enabled = false }
        composeRule.onNodeWithText("Search notes").assertIsNotEnabled()
        input.assertDoesNotExist()
        clear.assertIsNotEnabled()
        clear.performClick()
        assertEquals(3, clears)
        assertEquals("delta", replacement.text.toString())
        composeRule.runOnIdle { replacement.edit { append(" updated") } }
        composeRule.onNodeWithText("delta updated").assertIsDisplayed()
        assertEquals(listOf("delta"), submitted)
    }

    // S03: Save and restore nonempty query with selection; focus/unfocus and empty/nonempty transitions have zero
    // geometry jump on the input box and label.
    @Test
    fun restoresQueryAndSelectionAndKeepsStableGeometryAcrossEmptyNonemptyAndFocus() {
        val restorationTester = StateRestorationTester(composeRule)
        var submitted = 0
        var clears = 0
        lateinit var currentState: TextFieldState

        restorationTester.setContent {
            val state = rememberTextFieldState(initialText = "typography", initialSelection = TextRange(2, 6))
            currentState = state
            RisoTheme {
                Column(modifier = Modifier.width(320.dp)) {
                    RisoSearchField(
                        state = state,
                        label = "Search library",
                        onSearch = { submitted++ },
                        onClear = {
                            clears++
                            state.clearText()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("search"),
                    )
                }
            }
        }

        val input = composeRule.onNode(hasSetTextAction())
        val root = composeRule.onNodeWithTag("search")
        val populatedBounds = input.getUnclippedBoundsInRoot()
        val populatedRootBounds = root.getUnclippedBoundsInRoot()

        // Focus and unfocus: zero geometry jump, no spurious callbacks.
        input.requestFocus().assertIsFocused()
        assertEquals(populatedBounds, input.getUnclippedBoundsInRoot())
        assertEquals(populatedRootBounds, root.getUnclippedBoundsInRoot())

        // Save and restore preserves text and selection without firing callbacks.
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle {
            assertEquals("typography", currentState.text.toString())
            assertEquals(TextRange(2, 6), currentState.selection)
        }
        assertEquals(0, submitted)
        assertEquals(0, clears)

        // Clearing removes the clear button while keeping input bounds and root bounds identical.
        composeRule.onNodeWithContentDescription("Clear search").performClick()
        assertEquals(1, clears)
        assertEquals(populatedBounds, input.getUnclippedBoundsInRoot())
        assertEquals(populatedRootBounds, root.getUnclippedBoundsInRoot())
    }

    @Test
    fun narrowWidthStacksClearButtonBelowWithoutClippingAndMatchesRtlAndIntrinsics() {
        val state = TextFieldState("narrow query")
        var width by mutableStateOf(120.dp)
        var direction by mutableStateOf(LayoutDirection.Ltr)

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                RisoTheme {
                    Box(modifier = Modifier.width(width).height(IntrinsicSize.Min)) {
                        RisoSearchField(
                            state = state,
                            label = "Search",
                            onSearch = {},
                            onClear = { state.clearText() },
                            modifier = Modifier.fillMaxWidth().testTag("search"),
                        )
                    }
                }
            }
        }

        val input = composeRule.onNode(hasSetTextAction())
        val clear = composeRule.onNodeWithContentDescription("Clear search")

        // Narrow (120dp): clear button stacks below field and keeps full 48dp touch target.
        val narrowInput = input.getUnclippedBoundsInRoot()
        val narrowClear = clear.getUnclippedBoundsInRoot()
        assertTrue(
            "expected clear button ($narrowClear) below input ($narrowInput)",
            narrowClear.top >= narrowInput.bottom,
        )
        assertTrue(narrowClear.right - narrowClear.left >= 48.dp)
        assertTrue(narrowClear.bottom - narrowClear.top >= 48.dp)

        // Wide LTR (320dp): clear button sits to the right (end) of the input.
        composeRule.runOnIdle { width = 320.dp }
        val ltrInput = input.getUnclippedBoundsInRoot()
        val ltrClear = clear.getUnclippedBoundsInRoot()
        assertTrue("expected LTR clear ($ltrClear) right of input ($ltrInput)", ltrClear.left >= ltrInput.right)

        // Wide RTL (320dp): clear button sits to the left (end in RTL) of the input.
        composeRule.runOnIdle { direction = LayoutDirection.Rtl }
        val rtlInput = input.getUnclippedBoundsInRoot()
        val rtlClear = clear.getUnclippedBoundsInRoot()
        assertTrue("expected RTL clear ($rtlClear) left of input ($rtlInput)", rtlClear.right <= rtlInput.left)
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp")
    fun fontScale2KeepsSideBySideOnPhoneAndStacksWhenNarrow() {
        val state = TextFieldState("large")
        var boxWidth by mutableStateOf(288.dp)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density = baseDensity.density, fontScale = 2f)) {
                RisoTheme {
                    Box(modifier = Modifier.width(boxWidth)) {
                        RisoSearchField(
                            state = state,
                            label = "Search",
                            onSearch = {},
                            onClear = { state.clearText() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        val input = composeRule.onNode(hasSetTextAction())
        val clear = composeRule.onNodeWithContentDescription("Clear search")
        val wideInput = input.getUnclippedBoundsInRoot()
        val wideClear = clear.getUnclippedBoundsInRoot()
        assertTrue("expected side-by-side at 288dp with 2x font", wideClear.left >= wideInput.right)

        composeRule.runOnIdle { boxWidth = 150.dp }
        val narrowInput = input.getUnclippedBoundsInRoot()
        val narrowClear = clear.getUnclippedBoundsInRoot()
        assertTrue("expected stacked at 150dp with 2x font", narrowClear.top >= narrowInput.bottom)
    }

    @Test
    fun clearSearchLabelIsTranslatedInAllSixSupportedLocales() {
        var resolved: Map<String, String> = emptyMap()
        composeRule.setContent {
            val base = LocalContext.current
            val baseConfig = LocalConfiguration.current
            resolved = listOf(
                Locale.ENGLISH,
                Locale.GERMAN,
                Locale.forLanguageTag("es"),
                Locale.FRENCH,
                Locale.forLanguageTag("ru"),
                Locale.SIMPLIFIED_CHINESE,
            ).associate { locale ->
                val config = Configuration(baseConfig).apply { setLocale(locale) }
                locale.toLanguageTag() to base.createConfigurationContext(config).getString(R.string.riso_clear_search)
            }
        }
        composeRule.runOnIdle {
            assertEquals("Clear search", resolved["en"])
            assertEquals("Suche löschen", resolved["de"])
            assertEquals("Borrar búsqueda", resolved["es"])
            assertEquals("Effacer la recherche", resolved["fr"])
            assertEquals("Очистить поиск", resolved["ru"])
            assertEquals("清除搜索", resolved["zh-CN"])
        }
    }
}
