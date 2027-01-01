package me.haroldmartin.riso

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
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
                        modifier = Modifier.risoVerticalScroll(state = outer, paging = RisoPaging(overlap = OVERLAP, volumeKeys = true)),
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
                        modifier = Modifier.risoVerticalScroll(state = outer, paging = RisoPaging(overlap = OVERLAP, volumeKeys = true)),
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

        // Re-enable paging, press PageDown, then disable scrolling before releasing: release stays with the original pager and new keys don't scroll.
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
        assertTrue(passed.none { it.first == Key.PageDown })

        passed.clear()
        press(Key.PageDown)
        press(Key.VolumeDown)
        assertEquals(defaultStep * 2, defaultState.value)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passed.filter { it.first == Key.VolumeDown }.map { it.second })
    }

    @Test
    fun onReleaseSwipeKeepsOffsetStillMidDragTurnsOnReleaseCancelsOnReturnAndHandlesEdgeTurnaround() {
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .testTag("scroll")
                        .risoVerticalScroll(state = state, paging = RisoPaging(overlap = OVERLAP)),
                ) {
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        val scroll = composeRule.onNodeWithTag("scroll")

        // Mid-drag: ScrollState does not move at all (zero mid-drag e-ink redraws).
        scroll.performTouchInput {
            down(Offset(center.x, 240f))
            moveTo(Offset(center.x, 80f), delayMillis = 50)
        }
        composeRule.waitForIdle()
        assertEquals(0, state.value)

        // Returning to start cancels the swipe.
        scroll.performTouchInput {
            moveTo(Offset(center.x, 240f), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, state.value)

        // Releasing after an upward swipe turns one page forward.
        scroll.performTouchInput {
            down(Offset(center.x, 240f))
            moveTo(Offset(center.x, 120f), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(step, state.value)

        // Releasing after a downward swipe turns one page back.
        scroll.performTouchInput {
            down(Offset(center.x, 120f))
            moveTo(Offset(center.x, 240f), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, state.value)

        // Pulling into the blocked top edge and turning around in the same gesture still turns forward on release.
        scroll.performTouchInput {
            down(Offset(center.x, 80f))
            repeat(3) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            repeat(3) { moveBy(Offset(0f, -20f), delayMillis = 50) }
            up()
        }
        composeRule.waitForIdle()
        assertEquals(step, state.value)
    }

    @Test
    fun onReleaseSwipeYieldsToHorizontalChildAndKeepsButtonClicksWorking() {
        val horizontal = ScrollState(initial = 0)
        var clicks = 0
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .testTag("scroll")
                        .risoVerticalScroll(state = state, paging = RisoPaging(overlap = OVERLAP)),
                ) {
                    RisoButton(onClick = { clicks++ }, modifier = Modifier.testTag("button")) { Text("Tap") }
                    Row(
                        modifier = Modifier
                            .testTag("row")
                            .fillMaxWidth()
                            .height(80.dp)
                            .horizontalScroll(horizontal),
                    ) {
                        Spacer(modifier = Modifier.width(1200.dp).height(80.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }

        // Tapping the button clicks it without turning the page.
        composeRule.onNodeWithTag("button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(0, state.value)

        // Swiping horizontally inside the row scrolls horizontally without turning the page.
        composeRule.onNodeWithTag("row").performTouchInput {
            down(Offset(250f, centerY))
            moveTo(Offset(50f, centerY), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        assertTrue("horizontal child should scroll", horizontal.value > 0)
        assertEquals(0, state.value)

        // Swiping vertically starting on the button cancels the click and turns one page.
        composeRule.onNodeWithTag("button").performTouchInput {
            down(center)
            moveBy(Offset(0f, -120f), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(step, state.value)
    }

    @Test
    fun nestedOnReleaseScrollsPassBlockedEdgeSwipesToOuterContainer() {
        val outer = ScrollState(initial = 0)
        val inner = ScrollState(initial = 0)
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .testTag("outer")
                        .risoVerticalScroll(state = outer, paging = RisoPaging(overlap = OVERLAP)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .testTag("inner")
                            .risoVerticalScroll(state = inner, paging = RisoPaging(overlap = 0.dp)),
                    ) {
                        Spacer(modifier = Modifier.height(240.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }
        val innerNode = composeRule.onNodeWithTag("inner")

        // First swipe up pages the inner container to its end; outer stays at 0.
        innerNode.performTouchInput {
            down(Offset(center.x, 140f))
            moveTo(Offset(center.x, 20f), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(inner.maxValue, inner.value)
        assertEquals(0, outer.value)

        // Second swipe up is blocked in inner, so outer turns one page on release.
        innerNode.performTouchInput {
            down(Offset(center.x, 140f))
            moveTo(Offset(center.x, 20f), delayMillis = 50)
            up()
        }
        composeRule.waitForIdle()
        val outerStep = pageStep(viewport = outer.viewportSize, overlap = with(composeRule.density) { OVERLAP.roundToPx() })
        assertEquals(outerStep, outer.value)
    }

    @Test
    fun followFingerFollowsMidDragAndPassThroughLeavesSwipesToOuterContainer() {
        val outer = ScrollState(initial = 0)
        val inner = ScrollState(initial = 0)
        composeRule.setContent {
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .testTag("outer")
                        .risoVerticalScroll(
                            state = outer,
                            paging = RisoPaging(overlap = OVERLAP, swipeMode = RisoPageSwipeMode.FollowFinger),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .testTag("inner")
                            .risoVerticalScroll(
                                state = inner,
                                paging = RisoPaging(overlap = 0.dp, swipeMode = RisoPageSwipeMode.PassThrough),
                            ),
                    ) {
                        Spacer(modifier = Modifier.height(800.dp))
                    }
                    Spacer(modifier = Modifier.height(2000.dp))
                }
            }
        }

        // Swiping on PassThrough inner leaves the gesture to FollowFinger outer, which moves mid-drag and snaps on release.
        composeRule.onNodeWithTag("inner").performTouchInput {
            down(Offset(center.x, 140f))
            moveTo(Offset(center.x, 40f), delayMillis = 100)
        }
        composeRule.waitForIdle()
        assertEquals(0, inner.value)
        assertTrue("FollowFinger outer should move mid-drag", outer.value > 0)

        composeRule.onNodeWithTag("inner").performTouchInput {
            moveTo(Offset(center.x, -40f), delayMillis = 100)
            advanceEventTime(500)
            up()
        }
        composeRule.waitForIdle()
        val outerStep = pageStep(viewport = outer.viewportSize, overlap = with(composeRule.density) { OVERLAP.roundToPx() })
        assertEquals(outerStep, outer.value)
    }

    @Test
    fun onReleaseSupportsMouseWheelSemanticsAndFocusBringIntoView() {
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Column(
                    modifier = Modifier
                        .size(width = 300.dp, height = 300.dp)
                        .testTag("scroll")
                        .risoVerticalScroll(state = state, paging = RisoPaging(overlap = OVERLAP)),
                ) {
                    RisoButton(onClick = {}, modifier = Modifier.testTag("top")) { Text("Top") }
                    Spacer(modifier = Modifier.height(900.dp))
                    RisoButton(onClick = {}, modifier = Modifier.testTag("bottom")) { Text("Bottom") }
                    Spacer(modifier = Modifier.height(900.dp))
                }
            }
        }
        val scroll = composeRule.onNodeWithTag("scroll")

        scroll.performSemanticsAction(SemanticsActions.PageDown)
        composeRule.waitForIdle()
        assertEquals(step, state.value)

        scroll.performSemanticsAction(SemanticsActions.PageUp)
        composeRule.waitForIdle()
        assertEquals(0, state.value)

        scroll.performMouseInput {
            moveTo(center)
            scroll(delta = 1f)
        }
        composeRule.waitForIdle()
        assertEquals(step, state.value)

        // Focus moving to an off-screen child still brings it into view via ContentInViewNode.
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("bottom").requestFocus()
        composeRule.waitForIdle()
        assertTrue("focusing an off-screen control should scroll it into view", state.value > step)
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
        paging: RisoPaging = RisoPaging(overlap = OVERLAP, volumeKeys = true),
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
