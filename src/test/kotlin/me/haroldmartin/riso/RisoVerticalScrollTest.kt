package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    fun unscrolledScaffoldPanePages() {
        show {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = 300.dp)) {
                    RisoScaffold(primaryPane = { PagedContent() }, scrollPanes = false)
                }
            }
        }

        press(Key.PageDown)
        assertEquals(step, state.value)
        press(Key.PageDown)
        assertEquals(step * 2, state.value)
    }

    private fun showInPicker() = show {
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
                        PagedContent()
                    }
                },
                modifier = Modifier.size(width = 300.dp, height = 400.dp),
                dismiss = RisoPickerAction("Cancel", {}),
            )
        }
    }

    @Composable
    private fun PagedContent() {
        input = LocalInputModeManager.current
        scope = rememberCoroutineScope()
        Column(modifier = Modifier.risoVerticalScroll(state = state, paging = RisoPaging(overlap = OVERLAP))) {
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
