package me.haroldmartin.riso

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.withKeysDown
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val VIEWPORT = 300.dp
private val OVERLAP = 20.dp

// Pixels per second either side of the 400dp per second threshold at the test density.
private const val FAST = 2000f
private const val SLOW = 100f

@RunWith(AndroidJUnit4::class)
class RisoPagingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = ScrollState(initial = 0)

    // Key events that reached the host, because nothing inside consumed them.
    private val passedThrough = mutableListOf<Pair<Key, KeyEventType>>()

    private lateinit var scope: CoroutineScope

    private lateinit var fling: FlingBehavior

    private val step: Int
        get() = with(composeRule.density) { (VIEWPORT - OVERLAP).roundToPx() }

    @Test
    fun pageAndVolumeKeysMoveOnePageLessTheOverlap() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        press(Key.PageDown)
        assertEquals(step, state.value)
        press(Key.VolumeDown)
        assertEquals(step * 2, state.value)
        press(Key.PageUp)
        assertEquals(step, state.value)
        press(Key.VolumeUp)
        assertEquals(0, state.value)
        assertTrue(passedThrough.isEmpty())
    }

    @Test
    fun overlapDefaultsToOneBodyLine() {
        showPagedColumn(paging = RisoPaging())

        press(Key.PageDown)
        val line = with(composeRule.density) { RisoThemeDefaults.typography.body.lineHeight.roundToPx() }
        assertEquals(with(composeRule.density) { VIEWPORT.roundToPx() } - line, state.value)
    }

    @Test
    fun overlapHandlesEmAndUnspecifiedBodyLineHeights() {
        var emOverlap = -1
        var fallbackOverlap = -1
        composeRule.setContent {
            RisoTheme(typography = RisoTypography(body = TextStyle(fontSize = 16.sp, lineHeight = 1.5.em))) {
                emOverlap = RisoPaging().overlapPx()
            }
            RisoTheme(typography = RisoTypography(body = TextStyle(fontSize = 16.sp, lineHeight = TextUnit.Unspecified))) {
                fallbackOverlap = RisoPaging().overlapPx()
            }
        }
        with(composeRule.density) {
            assertEquals(24.sp.toPx().toInt(), emOverlap)
            assertEquals(16.sp.toPx().toInt(), fallbackOverlap)
        }
    }

    @Test
    fun volumeKeysPassThroughWhenTheContentCantMove() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        press(Key.VolumeUp)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passedEvents(Key.VolumeUp))
        assertEquals(0, state.value)
    }

    @Test
    fun ctrlPageKeysAndModifiedVolumeKeysPassThroughWithoutPaging() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))
        // Start mid-scroll so both forward and backward moves are possible if a shortcut is mishandled.
        composeRule.runOnIdle { scope.launch { state.scrollTo(step) } }
        composeRule.waitForIdle()

        val shortcuts = listOf(
            listOf(Key.CtrlLeft) to Key.PageDown,
            listOf(Key.CtrlLeft) to Key.PageUp,
            listOf(Key.CtrlRight) to Key.PageDown,
            listOf(Key.CtrlLeft) to Key.VolumeDown,
            listOf(Key.CtrlLeft) to Key.VolumeUp,
            listOf(Key.AltLeft) to Key.VolumeDown,
            listOf(Key.AltLeft) to Key.VolumeUp,
            listOf(Key.ShiftLeft) to Key.VolumeDown,
            listOf(Key.ShiftLeft) to Key.VolumeUp,
            listOf(Key.ShiftRight) to Key.VolumeDown,
            listOf(Key.MetaLeft) to Key.VolumeDown,
            listOf(Key.MetaLeft) to Key.VolumeUp,
            listOf(Key.CtrlLeft, Key.ShiftLeft) to Key.PageDown,
            listOf(Key.CtrlLeft, Key.AltLeft) to Key.PageDown,
            listOf(Key.CtrlLeft, Key.MetaLeft) to Key.PageUp,
        )
        shortcuts.forEach { (modifiers, key) ->
            passedThrough.clear()
            pressWith(modifiers = modifiers, key = key)
            assertEquals("moved on $modifiers+$key", step, state.value)
            assertEquals(
                "did not pass through $modifiers+$key",
                listOf(KeyEventType.KeyDown, KeyEventType.KeyUp),
                passedEvents(key),
            )
        }
    }

    // verticalScroll only leaves Page Up and Page Down alone with Ctrl; passing these on would scroll a raw viewport.
    @Test
    fun pageKeysWithShiftAltOrMetaStillMoveOnePage() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        pressWith(Key.ShiftLeft, key = Key.PageDown)
        assertEquals(step, state.value)
        pressWith(Key.AltLeft, key = Key.PageDown)
        assertEquals(step * 2, state.value)
        pressWith(Key.MetaLeft, key = Key.PageDown)
        assertEquals(step * 3, state.value)
        pressWith(Key.ShiftRight, key = Key.PageUp)
        assertEquals(step * 2, state.value)
        pressWith(Key.AltLeft, key = Key.PageUp)
        assertEquals(step, state.value)
        pressWith(Key.MetaLeft, key = Key.PageUp)
        assertEquals(0, state.value)
        assertTrue(passedEvents(Key.PageDown).isEmpty())
        assertTrue(passedEvents(Key.PageUp).isEmpty())
    }

    @Test
    fun pageKeysWithShiftAltOrMetaRespectSnapDisabled() {
        showPagedColumn(paging = RisoPaging(snap = false, overlap = OVERLAP))
        composeRule.runOnIdle { scope.launch { state.scrollTo(10) } }
        composeRule.waitForIdle()

        pressWith(Key.ShiftLeft, key = Key.PageDown)
        assertEquals(10 + step, state.value)
        pressWith(Key.AltLeft, key = Key.PageUp)
        assertEquals(10, state.value)
        assertTrue(passedEvents(Key.PageDown).isEmpty())
        assertTrue(passedEvents(Key.PageUp).isEmpty())
    }

    @Test
    fun keyRepeatBecomingShortcutDoesNotSwallowRelease() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))
        val handler = PageKeyHandler(state = state, scope = scope)
        val overlapPx = with(composeRule.density) { OVERLAP.roundToPx() }
        val pageDown = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_PAGE_DOWN))
        val ctrlPageDownRepeat = KeyEvent(
            AndroidKeyEvent(
                0L,
                0L,
                AndroidKeyEvent.ACTION_DOWN,
                AndroidKeyEvent.KEYCODE_PAGE_DOWN,
                1,
                AndroidKeyEvent.META_CTRL_ON,
            ),
        )
        val ctrlPageDownUp = KeyEvent(
            AndroidKeyEvent(
                0L,
                0L,
                AndroidKeyEvent.ACTION_UP,
                AndroidKeyEvent.KEYCODE_PAGE_DOWN,
                0,
                AndroidKeyEvent.META_CTRL_ON,
            ),
        )
        val volumeDown = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_VOLUME_DOWN))
        val shiftVolumeDownRepeat = KeyEvent(
            AndroidKeyEvent(
                0L,
                0L,
                AndroidKeyEvent.ACTION_DOWN,
                AndroidKeyEvent.KEYCODE_VOLUME_DOWN,
                1,
                AndroidKeyEvent.META_SHIFT_ON,
            ),
        )
        val shiftVolumeDownUp = KeyEvent(
            AndroidKeyEvent(
                0L,
                0L,
                AndroidKeyEvent.ACTION_UP,
                AndroidKeyEvent.KEYCODE_VOLUME_DOWN,
                0,
                AndroidKeyEvent.META_SHIFT_ON,
            ),
        )

        assertTrue(handler.onKey(pageDown, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(ctrlPageDownRepeat, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(ctrlPageDownUp, overlap = overlapPx, snap = true))

        assertTrue(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(shiftVolumeDownRepeat, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(shiftVolumeDownUp, overlap = overlapPx, snap = true))
    }

    @Test
    fun detachingPageButtonsDoesNotClearSharedKeyHandler() {
        val showButtons = mutableStateOf(true)
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                passedThrough += event.key to event.type
                            }
                            false
                        }
                        .size(width = 400.dp, height = VIEWPORT),
                ) {
                    RisoScaffold(
                        primaryPane = {
                            RisoButton(onClick = {}, modifier = Modifier.testTag("pane-focus")) { Text("First") }
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = showButtons.value,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val focusNode = composeRule.onNodeWithTag("pane-focus").requestFocus()
        focusNode.performKeyInput { keyDown(Key.PageDown) }
        composeRule.waitForIdle()

        // Toggling page buttons off detaches their PageKeysNode without clearing the pane's active key tracking.
        composeRule.runOnIdle { showButtons.value = false }
        composeRule.waitForIdle()

        focusNode.performKeyInput { keyUp(Key.PageDown) }
        composeRule.waitForIdle()
        assertTrue(passedEvents(Key.PageDown).isEmpty())
    }

    @Test
    fun losingFocusClearsOwnedMovingKeys() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                passedThrough += event.key to event.type
                            }
                            false
                        },
                ) {
                    Row {
                        Box(modifier = Modifier.size(width = 120.dp, height = VIEWPORT)) {
                            Column(
                                modifier = Modifier.pagedVerticalScroll(
                                    state = state,
                                    paging = RisoPaging(overlap = OVERLAP),
                                ),
                            ) {
                                RisoButton(onClick = {}, modifier = Modifier.testTag("inner")) { Text("Inner") }
                                Spacer(modifier = Modifier.height(2000.dp))
                            }
                        }
                        RisoButton(onClick = {}, modifier = Modifier.testTag("outside")) { Text("Outside") }
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val inner = composeRule.onNodeWithTag("inner").requestFocus()
        inner.performKeyInput { keyDown(Key.PageDown) }
        composeRule.waitForIdle()
        assertEquals(step, state.value)

        // Focus leaves the paged scroll and returns; the earlier key press was cleared on focus loss.
        composeRule.onNodeWithTag("outside").requestFocus()
        composeRule.waitForIdle()
        inner.requestFocus()
        composeRule.waitForIdle()

        passedThrough.clear()
        inner.performKeyInput { keyUp(Key.PageDown) }
        composeRule.waitForIdle()
        assertEquals(listOf(KeyEventType.KeyUp), passedEvents(Key.PageDown))
    }

    @Test
    fun focusedTextFieldHandlesShiftPageDownWithoutPagingContainer() {
        val textState = TextFieldState(initialText = "Line 1\nLine 2\nLine 3", initialSelection = TextRange(0))
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme {
                Box(modifier = Modifier.size(width = 200.dp, height = VIEWPORT)) {
                    Column(
                        modifier = Modifier.pagedVerticalScroll(
                            state = state,
                            paging = RisoPaging(overlap = OVERLAP),
                        ),
                    ) {
                        RisoTextField(state = textState, modifier = Modifier.testTag("field"))
                        Spacer(modifier = Modifier.height(2000.dp))
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val field = composeRule.onNodeWithTag("field").requestFocus()
        field.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.PageDown) } }
        composeRule.waitForIdle()

        assertEquals(0, state.value)
        assertFalse(textState.selection.collapsed)

        // Alt+PageDown is unmapped in BasicTextField, so it bubbles up and pages the enclosing container.
        field.performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.PageDown) } }
        composeRule.waitForIdle()
        assertEquals(step, state.value)
    }

    @Test
    fun keyRepeatHittingBoundaryDoesNotSwallowReleaseAndOverlappingKeysTrackIndependently() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))
        composeRule.runOnIdle { scope.launch { state.scrollTo(state.maxValue - 10) } }
        composeRule.waitForIdle()

        val handler = PageKeyHandler(state = state, scope = scope)
        val overlapPx = with(composeRule.density) { OVERLAP.roundToPx() }
        val volumeDown = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_VOLUME_DOWN))
        val volumeDownUp = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_VOLUME_DOWN))
        val volumeUp = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_VOLUME_UP))
        val volumeUpUp = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_VOLUME_UP))

        // First press moves to bottom and consumes KeyDown.
        assertTrue(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        composeRule.waitForIdle()
        assertEquals(state.maxValue, state.value)
        // Repeat at bottom cannot move, so both repeat KeyDown and eventual KeyUp pass through.
        assertFalse(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(volumeDownUp, overlap = overlapPx, snap = true))

        // Overlapping presses from mid-scroll each consume their own KeyUp.
        composeRule.runOnIdle { scope.launch { state.scrollTo(step) } }
        composeRule.waitForIdle()
        assertTrue(handler.onKey(volumeDown, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(volumeUp, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(volumeDownUp, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(volumeUpUp, overlap = overlapPx, snap = true))
        assertFalse(handler.onKey(volumeDownUp, overlap = overlapPx, snap = true))
    }

    @Test
    fun disabledPagingLeavesVolumeKeysAlone() {
        showPagedColumn(paging = RisoPaging.Disabled)

        press(Key.VolumeDown)
        assertEquals(0, state.value)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passedEvents(Key.VolumeDown))
    }

    // Robolectric doesn't deliver drags to scroll containers, so these call the fling behavior a drag ends with.
    @Test
    fun fastFlingSettlesOnTheNextPageInItsDirection() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        fling(from = 10, velocity = FAST)
        assertEquals(step, state.value)
        fling(from = step * 2 - 10, velocity = -FAST)
        assertEquals(step, state.value)
    }

    @Test
    fun slowReleaseSettlesOnTheNearestPage() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        fling(from = step / 3, velocity = SLOW)
        assertEquals(0, state.value)
        fling(from = step * 2 / 3, velocity = -SLOW)
        assertEquals(step, state.value)
    }

    @Test
    fun aFlingOnlyLeavesVelocityWhenBlockedAtABoundary() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        // Blocked at bottom or top: hands velocity to an enclosing scroll.
        assertEquals(FAST, fling(from = state.maxValue, velocity = FAST), 0f)
        assertEquals(-FAST, fling(from = 0, velocity = -FAST), 0f)
        // Moving away from a boundary or settling in place at an interior page: consumes velocity.
        assertEquals(0f, fling(from = state.maxValue, velocity = -FAST), 0f)
        assertEquals(0f, fling(from = state.maxValue, velocity = -SLOW), 0f)
        assertEquals(0f, fling(from = 10, velocity = FAST), 0f)
        assertEquals(0f, fling(from = step, velocity = SLOW), 0f)
        assertEquals(0f, fling(from = step, velocity = -SLOW), 0f)
    }

    @Test
    fun twoQueuedPageDownPressesMoveTwoPages() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))
        val dispatcher = StandardTestDispatcher()
        val testScope = TestScope(dispatcher)
        val handler = PageKeyHandler(state = state, scope = testScope)
        val overlapPx = with(composeRule.density) { OVERLAP.roundToPx() }
        val pageDown = KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_PAGE_DOWN))

        // Queue both presses before either launched scroll runs.
        assertTrue(handler.onKey(pageDown, overlap = overlapPx, snap = true))
        assertTrue(handler.onKey(pageDown, overlap = overlapPx, snap = true))
        assertEquals(0, state.value)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(step * 2, state.value)
    }

    @Test
    fun nestedOptionGroupDelegatesPageKeysToEnclosingScaffold() {
        lateinit var input: InputModeManager
        val options = (1..10).map { "Choice $it" }
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            RisoOptionGroup(
                                options = options.take(3),
                                selected = options.first(),
                                onSelectionChange = {},
                                optionLabel = { it },
                            )
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val choice = composeRule.onNode(isSelectable() and hasText("Choice 1"))
        val top = choice.fetchSemanticsNode().positionInRoot.y
        choice.requestFocus().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()

        val expected = with(composeRule.density) {
            VIEWPORT.roundToPx() - RisoThemeDefaults.typography.body.lineHeight.roundToPx()
        }
        val moved = top - choice.fetchSemanticsNode().positionInRoot.y
        assertEquals(expected.toFloat(), moved, 1f)
    }

    @Test
    fun boundedNestedOptionGroupAtBottomDelegatesPageKeysToEnclosingScaffold() {
        lateinit var input: InputModeManager
        val options = (1..12).map { "Choice $it" }
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            RisoOptionGroup(
                                options = options,
                                selected = options.first(),
                                onSelectionChange = {},
                                modifier = Modifier.size(width = 200.dp, height = 100.dp),
                                optionLabel = { it },
                            )
                            Text("Below", modifier = Modifier.testTag("below"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val choice = composeRule.onNode(isSelectable() and hasText("Choice 1"))
        val belowTop = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
        // Pressing PageDown pages the bounded option group to its bottom first, then delegates a full scaffold page.
        choice.requestFocus()
        repeat(6) {
            choice.performKeyInput { pressKey(Key.PageDown) }
            composeRule.waitForIdle()
        }

        val expected = with(composeRule.density) {
            VIEWPORT.roundToPx() - RisoThemeDefaults.typography.body.lineHeight.roundToPx()
        }
        val scaffoldMoved = belowTop - composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
        assertTrue("expected scaffold to advance by at least $expected px, moved $scaffoldMoved", scaffoldMoved >= expected - 1f)
        // Scaffold lands on a whole scaffold page step, not the nested group's 100dp height.
        assertEquals(0f, scaffoldMoved % expected, 1f)
    }

    @Test
    fun boundedNestedOptionGroupAtBottomDelegatesModifiedPageKeysByScaffoldPage() {
        lateinit var input: InputModeManager
        val options = (1..12).map { "Choice $it" }
        val hostShortcuts = mutableListOf<Pair<Key, KeyEventType>>()
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                hostShortcuts += event.key to event.type
                            }
                            event.key == Key.PageDown || event.key == Key.PageUp
                        }
                        .size(width = 400.dp, height = VIEWPORT),
                ) {
                    RisoScaffold(
                        primaryPane = {
                            RisoOptionGroup(
                                options = options,
                                selected = options.first(),
                                onSelectionChange = {},
                                modifier = Modifier.size(width = 200.dp, height = 100.dp),
                                optionLabel = { it },
                            )
                            Text("Below", modifier = Modifier.testTag("below"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val choice = composeRule.onNode(isSelectable() and hasText("Choice 1")).requestFocus()
        val expected = with(composeRule.density) {
            VIEWPORT.roundToPx() - RisoThemeDefaults.typography.body.lineHeight.roundToPx()
        }
        val initialBelowTop = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y

        // Page the nested option group to its bottom until the enclosing scaffold starts moving.
        var attempts = 0
        while (composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y == initialBelowTop &&
            attempts < 10
        ) {
            choice.performKeyInput { pressKey(Key.PageDown) }
            composeRule.waitForIdle()
            attempts++
        }
        assertEquals(
            expected.toFloat(),
            initialBelowTop - composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y,
            1f,
        )

        // At the nested group's bottom, Shift, Alt and Meta + PageDown each advance the scaffold by one full page.
        hostShortcuts.clear()
        listOf(Key.ShiftLeft, Key.AltLeft, Key.MetaLeft).forEach { modifier ->
            val before = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
            choice.performKeyInput { withKeyDown(modifier) { pressKey(Key.PageDown) } }
            composeRule.waitForIdle()
            val moved = before - composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
            assertEquals("unexpected scaffold step for $modifier+PageDown", expected.toFloat(), moved, 1f)
        }
        assertTrue(hostShortcuts.none { it.first == Key.PageDown })

        val beforeCtrl = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
        choice.performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.PageDown) }
            withKeyDown(Key.CtrlLeft) { pressKey(Key.PageUp) }
        }
        composeRule.waitForIdle()
        assertEquals(beforeCtrl, composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y, 0.5f)
        assertEquals(
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp),
            hostShortcuts.filter { it.first == Key.PageDown }.map { it.second },
        )
        assertEquals(
            listOf(KeyEventType.KeyDown, KeyEventType.KeyUp),
            hostShortcuts.filter { it.first == Key.PageUp }.map { it.second },
        )
    }

    @Test
    fun boundedNestedColorChooserAtBottomDelegatesModifiedPageKeysByScaffoldPage() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            RisoColorChooser(
                                selection = RisoColorChoice.Palette(RisoPaletteColor.Red),
                                onSelectionChange = {},
                                modifier = Modifier.size(width = 120.dp, height = 80.dp),
                            )
                            Text("Below", modifier = Modifier.testTag("below"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val swatch = composeRule.onNodeWithContentDescription("Red").requestFocus()
        val expected = with(composeRule.density) {
            VIEWPORT.roundToPx() - RisoThemeDefaults.typography.body.lineHeight.roundToPx()
        }
        val initialBelowTop = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y

        // Page the nested color chooser to its bottom until the enclosing scaffold starts moving.
        var attempts = 0
        while (composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y == initialBelowTop &&
            attempts < 10
        ) {
            swatch.performKeyInput { pressKey(Key.PageDown) }
            composeRule.waitForIdle()
            attempts++
        }
        assertEquals(
            expected.toFloat(),
            initialBelowTop - composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y,
            1f,
        )

        listOf(Key.ShiftLeft, Key.AltLeft, Key.MetaLeft).forEach { modifier ->
            val before = composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
            swatch.performKeyInput { withKeyDown(modifier) { pressKey(Key.PageDown) } }
            composeRule.waitForIdle()
            val moved = before - composeRule.onNodeWithTag("below").fetchSemanticsNode().positionInRoot.y
            assertEquals("unexpected scaffold step for $modifier+PageDown", expected.toFloat(), moved, 1f)
        }
    }

    @Test
    fun lastPageEndsWithTheContent() {
        showPagedColumn(paging = RisoPaging(overlap = OVERLAP))

        fling(from = state.maxValue - 10, velocity = FAST)
        assertEquals(state.maxValue, state.value)
    }

    @Test
    fun scaffoldShowsPageButtonsOnlyWhileAPaneOverflows() {
        val contentHeight = mutableStateOf(100.dp)
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            Spacer(modifier = Modifier.height(contentHeight.value))
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()

        composeRule.runOnIdle { contentHeight.value = 2000.dp }
        val previous = composeRule.onNodeWithContentDescription("Previous page").assertIsDisplayed()
        previous.assertIsNotEnabled()
        val top = composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        composeRule.onNodeWithContentDescription("Next page").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // The pane keeps a button height and a small gap below it, and pages by its height less one body line.
        val expected = with(composeRule.density) {
            val line = RisoThemeDefaults.typography.body.lineHeight.roundToPx()
            (VIEWPORT - RisoThemeDefaults.layout.minimumTouchTarget - RisoThemeDefaults.spacing.small).roundToPx() - line
        }
        val moved = top - composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        assertEquals(expected.toFloat(), moved, 1f)
        previous.assertIsEnabled()
    }

    @Test
    fun pageKeysWorkWhileAPageButtonHasFocusAndKeepFocusAtLastPage() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            // Two steps tall: first PageDown moves a full page, second hits the bottom.
                            Spacer(modifier = Modifier.height(VIEWPORT + 150.dp))
                        },
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val top = composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        val next = composeRule.onNodeWithContentDescription("Next page")
        val previous = composeRule.onNodeWithContentDescription("Previous page")

        next.requestFocus().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()

        val expected = with(composeRule.density) {
            val line = RisoThemeDefaults.typography.body.lineHeight.roundToPx()
            (VIEWPORT - RisoThemeDefaults.layout.minimumTouchTarget - RisoThemeDefaults.spacing.small).roundToPx() - line
        }
        val moved = top - composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y
        assertEquals(expected.toFloat(), moved, 1f)

        // Second PageDown hits the last page; disabling Next page transfers focus to Previous page.
        next.assertIsEnabled().performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()
        next.assertIsNotEnabled()
        previous.assertIsFocused()

        previous.performKeyInput { pressKey(Key.PageUp) }
        composeRule.waitForIdle()
        assertEquals(expected.toFloat(), top - composeRule.onNodeWithTag("top").fetchSemanticsNode().positionInRoot.y, 1f)
    }

    @Test
    fun paneTooShortForItsButtonsKeepsFullContentHeightInstead() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                // Buttons and their gap take 56dp, which would leave less than a touch target of content.
                Box(modifier = Modifier.size(width = 400.dp, height = 90.dp)) {
                    RisoScaffold(
                        primaryPane = {
                            // 70dp fills most of the 90dp pane; a 56dp reservation would clip it to 34dp.
                            Box(modifier = Modifier.size(width = 100.dp, height = 70.dp).testTag("top"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()
        composeRule.onNodeWithContentDescription("Previous page").assertIsNotDisplayed()
        val topBounds = composeRule.onNodeWithTag("top").fetchSemanticsNode().boundsInRoot
        assertEquals(with(composeRule.density) { 70.dp.toPx() }, topBounds.height, 1f)
    }

    @Test
    fun paneTooNarrowForItsButtonsLeavesThemOut() {
        composeRule.setContent {
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                // Two 48dp buttons and an 8dp gap need 104dp.
                Box(modifier = Modifier.size(width = 80.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = {
                            Text("Top", modifier = Modifier.testTag("top"))
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertIsNotDisplayed()
        composeRule.onNodeWithContentDescription("Previous page").assertIsNotDisplayed()
        composeRule.onNodeWithTag("top").assertIsDisplayed()
    }

    @Test
    fun scaffoldCanLeaveOutPageButtons() {
        composeRule.setContent {
            RisoTheme {
                Box(modifier = Modifier.size(width = 400.dp, height = VIEWPORT)) {
                    RisoScaffold(
                        primaryPane = { Spacer(modifier = Modifier.height(2000.dp)) },
                        pageButtons = false,
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Next page").assertDoesNotExist()
    }

    @Test
    fun scaffoldPageButtonsStillAppearAndMoveOnePageWithoutSnappingWhenPagingIsDisabled() {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            RisoTheme(layout = RisoLayoutTokens(screenPadding = 0.dp)) {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                passedThrough += event.key to event.type
                            }
                            false
                        }
                        .size(width = 400.dp, height = VIEWPORT),
                ) {
                    RisoScaffold(
                        primaryPane = {
                            RisoButton(onClick = {}, modifier = Modifier.testTag("top")) { Text("Top") }
                            Spacer(modifier = Modifier.height(2000.dp))
                        },
                        paging = RisoPaging.Disabled,
                    )
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val topNode = composeRule.onNodeWithTag("top").requestFocus()
        val initialTop = topNode.fetchSemanticsNode().positionInRoot.y

        // Volume keys pass through untouched when paging is disabled.
        topNode.performKeyInput { pressKey(Key.VolumeDown) }
        composeRule.waitForIdle()
        assertEquals(initialTop, topNode.fetchSemanticsNode().positionInRoot.y, 0.5f)
        assertEquals(listOf(KeyEventType.KeyDown, KeyEventType.KeyUp), passedEvents(Key.VolumeDown))

        // Compose's standard PageDown moves by a full viewport (off Riso's page grid).
        topNode.performKeyInput { pressKey(Key.PageDown) }
        composeRule.waitForIdle()
        val paneHeight = with(composeRule.density) {
            (VIEWPORT - RisoThemeDefaults.layout.minimumTouchTarget - RisoThemeDefaults.spacing.small).roundToPx()
        }
        val afterStandardPage = topNode.fetchSemanticsNode().positionInRoot.y
        assertEquals(paneHeight.toFloat(), initialTop - afterStandardPage, 1f)

        // Page buttons still appear and step by exactly one Riso page (paneHeight - bodyLine) without snapping.
        val pageStepPx = paneHeight - with(composeRule.density) { RisoThemeDefaults.typography.body.lineHeight.roundToPx() }
        composeRule.onNodeWithContentDescription("Next page").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val afterNextButton = topNode.fetchSemanticsNode().positionInRoot.y
        assertEquals(pageStepPx.toFloat(), afterStandardPage - afterNextButton, 1f)

        composeRule.onNodeWithContentDescription("Previous page").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(afterStandardPage, topNode.fetchSemanticsNode().positionInRoot.y, 1f)
    }

    private fun showPagedColumn(paging: RisoPaging, contentHeight: Dp = 2000.dp) {
        lateinit var input: InputModeManager
        composeRule.setContent {
            input = LocalInputModeManager.current
            scope = rememberCoroutineScope()
            fling = PageFlingBehavior(
                state = state,
                step = { step },
                velocityThreshold = with(LocalDensity.current) { 400.dp.toPx() },
            )
            RisoTheme {
                Box(
                    modifier = Modifier
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown || event.type == KeyEventType.KeyUp) {
                                passedThrough += event.key to event.type
                            }
                            false
                        }
                        .size(width = 200.dp, height = VIEWPORT)
                        .testTag("viewport"),
                ) {
                    Column(modifier = Modifier.pagedVerticalScroll(state = state, paging = paging)) {
                        RisoButton(onClick = {}, modifier = Modifier.testTag("focus")) { Text("First") }
                        Spacer(modifier = Modifier.height(contentHeight))
                    }
                }
            }
        }
        composeRule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        composeRule.onNodeWithTag("focus").requestFocus()
    }

    // Returns the velocity the fling leaves for an enclosing scroll.
    private fun fling(from: Int, velocity: Float): Float {
        var left = Float.NaN
        composeRule.runOnIdle {
            scope.launch {
                state.scrollTo(from)
                state.scroll { left = with(fling) { performFling(velocity) } }
            }
        }
        composeRule.waitForIdle()
        return left
    }

    private fun press(key: Key) {
        composeRule.onNodeWithTag("focus").performKeyInput { pressKey(key) }
        composeRule.waitForIdle()
    }

    private fun pressWith(modifier: Key, key: Key) {
        pressWith(modifiers = listOf(modifier), key = key)
    }

    private fun pressWith(modifiers: List<Key>, key: Key) {
        composeRule.onNodeWithTag("focus").performKeyInput { withKeysDown(modifiers) { pressKey(key) } }
        composeRule.waitForIdle()
    }

    private fun passedEvents(key: Key): List<KeyEventType> =
        passedThrough.filter { it.first == key }.map { it.second }
}
