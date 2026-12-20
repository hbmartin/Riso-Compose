package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val OVERLAP = 20.dp

// Content a caller scrolls itself, in the places Riso hands scrolling over: a picker pane and an unscrolled scaffold pane.
@RunWith(AndroidJUnit4::class)
class RisoVerticalScrollTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = ScrollState(initial = 0)

    // Volume Down events that left the caller's scroll unconsumed.
    private val passedOn = mutableListOf<KeyEventType>()

    private lateinit var scope: CoroutineScope

    // The dialog has its own window, so the input mode comes from beside the content.
    private lateinit var input: InputModeManager

    private val step: Int
        get() = pageStep(viewport = state.viewportSize, overlap = with(composeRule.density) { OVERLAP.roundToPx() })

    // Before, the pane's own scroll kept Compose's Page Down and let volume keys through to the system.
    @Test
    fun pickerPanePagesOnPageAndVolumeKeys() {
        showInPicker()

        press(Key.PageDown)
        assertEquals(step, state.value)
        press(Key.VolumeDown)
        assertEquals(step * 2, state.value)
        press(Key.VolumeUp)
        assertEquals(step, state.value)
        press(Key.PageUp)
        assertEquals(0, state.value)
        assertTrue(passedOn.isEmpty())
    }

    // At the pane's end the key goes on: to the picker body, and from there to the system.
    @Test
    fun pickerPaneAtItsEndPassesVolumeKeysOn() {
        showInPicker()
        composeRule.runOnIdle { scope.launch { state.scrollTo(state.maxValue) } }
        composeRule.waitForIdle()

        press(Key.VolumeDown)
        assertEquals(state.maxValue, state.value)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passedOn)
    }

    @Test
    fun pickerBodyPagingDisabledDoesNotDisablePaneRisoVerticalScroll() {
        showInPicker(pickerPaging = RisoPaging.Disabled)

        press(Key.PageDown)
        assertEquals(step, state.value)
        press(Key.VolumeDown)
        assertEquals(step * 2, state.value)
    }

    @Test
    fun unscrolledScaffoldPanePagesAndOmitsPageButtons() {
        show {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    RisoScaffold(primaryPane = { PagedContent(scrollState = state) }, scrollPanes = false)
                }
            }
        }

        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Previous page").assertDoesNotExist()
        press(Key.PageDown)
        assertEquals(step, state.value)
        press(Key.PageDown)
        assertEquals(step * 2, state.value)
    }

    @Test
    fun nestedScrollDelegatesPageAndVolumeKeysToEnclosingScrollAndHostAtBothEnds() {
        val outer = ScrollState(initial = 0)
        val inner = ScrollState(initial = 0)
        val hostKeys = mutableListOf<Pair<Key, KeyEventType>>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            scope = rememberCoroutineScope()
            RisoTheme {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                hostKeys += event.key to event.type
                            }
                            false
                        }
                        .size(width = 300.dp, height = 300.dp),
                ) {
                    Column(
                        modifier = Modifier.risoVerticalScroll(state = outer, paging = RisoPaging(overlap = OVERLAP)),
                    ) {
                        Box(modifier = Modifier.size(width = 300.dp, height = 120.dp)) {
                            PagedContent(scrollState = inner)
                        }
                        Spacer(modifier = Modifier.height(2000.dp))
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("focus").requestFocus()
        composeRule.waitForIdle()
        val outerStep = pageStep(viewport = outer.viewportSize, overlap = with(composeRule.density) { OVERLAP.roundToPx() })
        assertTrue(outer.maxValue > outerStep * 2)

        // At top of both scrolls, VolumeUp reaches the host.
        press(Key.VolumeUp)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), hostKeys.filter { it.first == Key.VolumeUp }.map { it.second })

        // At bottom of inner scroll, PageDown and VolumeDown each advance the enclosing scroll by one enclosing page.
        composeRule.runOnIdle { scope.launch { inner.scrollTo(inner.maxValue) } }
        composeRule.waitForIdle()
        hostKeys.clear()
        press(Key.PageDown)
        assertEquals(outerStep, outer.value)
        press(Key.VolumeDown)
        assertEquals(outerStep * 2, outer.value)
        assertTrue(hostKeys.none { it.first == Key.VolumeDown })

        // At top of inner scroll while outer is scrolled down, PageUp and VolumeUp move the enclosing scroll back up.
        composeRule.runOnIdle { scope.launch { inner.scrollTo(0) } }
        composeRule.waitForIdle()
        press(Key.PageUp)
        assertEquals(outerStep, outer.value)
        press(Key.VolumeUp)
        assertEquals(0, outer.value)

        // When both inner and enclosing scrolls are at their bottom, VolumeDown reaches the host.
        composeRule.runOnIdle {
            scope.launch {
                inner.scrollTo(inner.maxValue)
                outer.scrollTo(outer.maxValue)
            }
        }
        composeRule.waitForIdle()
        hostKeys.clear()
        press(Key.VolumeDown)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), hostKeys.filter { it.first == Key.VolumeDown }.map { it.second })
    }

    @Test
    fun intermediateKeyHandlerSeesVolumeAndNonPagingKeysBeforeEnclosingScroll() {
        val outer = ScrollState(initial = 0)
        val inner = ScrollState(initial = 0)
        val consumeVolume = mutableStateOf(false)
        val intermediateKeys = mutableListOf<Pair<Key, KeyEventType>>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            scope = rememberCoroutineScope()
            RisoTheme {
                Box(modifier = Modifier.size(width = 300.dp, height = 300.dp)) {
                    Column(
                        modifier = Modifier.risoVerticalScroll(state = outer, paging = RisoPaging(overlap = OVERLAP)),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 300.dp, height = 120.dp)
                                .onKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                        intermediateKeys += event.key to event.type
                                    }
                                    consumeVolume.value && event.key == Key.VolumeDown
                                },
                        ) {
                            PagedContent(scrollState = inner)
                        }
                        Spacer(modifier = Modifier.height(2000.dp))
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("focus").requestFocus()
        composeRule.runOnIdle { scope.launch { inner.scrollTo(inner.maxValue) } }
        composeRule.waitForIdle()
        val outerStep = pageStep(viewport = outer.viewportSize, overlap = with(composeRule.density) { OVERLAP.roundToPx() })

        // VolumeDown bubbles through the intermediate handler instead of jumping straight to the enclosing scroll.
        press(Key.VolumeDown)
        assertEquals(
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp),
            intermediateKeys.filter { it.first == Key.VolumeDown }.map { it.second },
        )
        assertEquals(outerStep, outer.value)

        // When the intermediate handler consumes VolumeDown, the enclosing scroll does not move.
        intermediateKeys.clear()
        composeRule.runOnIdle { consumeVolume.value = true }
        composeRule.waitForIdle()
        press(Key.VolumeDown)
        assertEquals(outerStep, outer.value)
        assertEquals(
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp),
            intermediateKeys.filter { it.first == Key.VolumeDown }.map { it.second },
        )

        // Non-paging keys also bubble normally through the intermediate handler.
        intermediateKeys.clear()
        press(Key.A)
        assertEquals(
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp),
            intermediateKeys.filter { it.first == Key.A }.map { it.second },
        )
    }

    @Test
    fun defaultPagingUsesBodyLineOverlapAndDisabledOrEnabledFalseStopPaging() {
        val defaultState = ScrollState(initial = 0)
        val enabled = mutableStateOf(true)
        val paging = mutableStateOf(RisoPaging())
        val passed = mutableListOf<Pair<Key, KeyEventType>>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            scope = rememberCoroutineScope()
            RisoTheme {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                passed += event.key to event.type
                            }
                            false
                        }
                        .size(width = 300.dp, height = 300.dp),
                ) {
                    PagedContent(scrollState = defaultState, enabled = enabled.value, paging = paging.value)
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val focusNode = composeRule.onNodeWithTag("focus").requestFocus()
        composeRule.waitForIdle()

        val line = with(composeRule.density) { RisoThemeDefaults.typography.body.lineHeight.roundToPx() }
        val defaultStep = pageStep(viewport = defaultState.viewportSize, overlap = line)
        press(Key.PageDown)
        assertEquals(defaultStep, defaultState.value)

        // RisoPaging.Disabled lets volume keys pass through without moving.
        composeRule.runOnIdle { paging.value = RisoPaging.Disabled }
        composeRule.waitForIdle()
        passed.clear()
        press(Key.VolumeDown)
        assertEquals(defaultStep, defaultState.value)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passed.filter { it.first == Key.VolumeDown }.map { it.second })

        // Re-enable paging, press PageDown, then disable scrolling before releasing: release isn't swallowed and new keys don't scroll.
        composeRule.runOnIdle { paging.value = RisoPaging() }
        composeRule.waitForIdle()
        focusNode.performKeyInput { keyDown(Key.PageDown) }
        composeRule.waitForIdle()
        assertEquals(defaultStep * 2, defaultState.value)
        composeRule.runOnIdle { enabled.value = false }
        composeRule.waitForIdle()
        passed.clear()
        focusNode.performKeyInput { keyUp(Key.PageDown) }
        composeRule.waitForIdle()
        assertEquals(listOf(KeyEventType.KeyUp), passed.filter { it.first == Key.PageDown }.map { it.second })

        passed.clear()
        press(Key.PageDown)
        press(Key.VolumeDown)
        assertEquals(defaultStep * 2, defaultState.value)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passed.filter { it.first == Key.VolumeDown }.map { it.second })
    }

    private fun showInPicker(pickerPaging: RisoPaging = RisoPaging()) = show {
        RisoTheme {
            RisoPickerDialog(
                onDismissRequest = {},
                title = "Pattern",
                primaryPane = {
                    Box(
                        modifier = Modifier.onKeyEvent { event ->
                            if (event.key == Key.VolumeDown) passedOn += event.type
                            false
                        },
                    ) {
                        PagedContent(scrollState = state)
                    }
                },
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                dismiss = RisoPickerAction("Cancel", {}),
                paging = pickerPaging,
            )
        }
    }

    @Composable
    private fun PagedContent(
        scrollState: ScrollState,
        enabled: Boolean = true,
        paging: RisoPaging = RisoPaging(overlap = OVERLAP),
    ) {
        input = LocalInputModeManager.current
        scope = rememberCoroutineScope()
        Column(modifier = Modifier.risoVerticalScroll(state = scrollState, enabled = enabled, paging = paging)) {
            RisoButton(onClick = {}, modifier = Modifier.testTag("focus")) { Text("Glider") }
            Spacer(modifier = Modifier.height(2000.dp))
        }
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent(content)
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("focus").requestFocus()
        composeRule.waitForIdle()
        assertTrue("the content must overflow its viewport", state.maxValue > step * 2)
    }

    private fun press(key: Key) {
        composeRule.onNodeWithTag("focus").performKeyInput { pressKey(key) }
        composeRule.waitForIdle()
    }
}
